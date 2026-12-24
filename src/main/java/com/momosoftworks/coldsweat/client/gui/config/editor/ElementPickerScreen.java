package com.momosoftworks.coldsweat.client.gui.config.editor;

import java.util.stream.Collectors;
import java.util.Arrays;
import net.minecraftforge.registries.IForgeRegistryEntry;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.util.text.StringTextComponent;
import com.momosoftworks.coldsweat.client.gui.config.ConfigTextBox;
import com.mojang.blaze3d.matrix.MatrixStack;
import com.momosoftworks.coldsweat.client.gui.config.ConfigScreen;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.util.text.TextFormatting;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.gui.widget.button.Button;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.DialogTexts;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.registries.IForgeRegistry;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * A searchable grid of every element in a registry
 */
public class ElementPickerScreen<E extends IForgeRegistryEntry<E>> extends Screen
{
    private static final int SLOT_SIZE = 18;
    private static final int MAX_COLUMNS = 16;
    private static final int GRID_TOP = 58;
    private static final int SCROLLBAR_WIDTH = 6;

    private final Screen parentScreen;
    private final IForgeRegistry<E> registry;
    private final List<E> elements;
    private final ConfigElementRenderer<E> renderer;
    private final Consumer<E> onPicked;

    private List<E> results;
    private String search = "";
    private int scrollRow = 0;
    private boolean draggingScrollbar = false;

    public ElementPickerScreen(Screen parentScreen, ITextComponent title, IForgeRegistry<E> registry, List<E> elements, ConfigElementRenderer<E> renderer, Consumer<E> onPicked)
    {
        super(title);
        this.parentScreen = parentScreen;
        this.registry = registry;
        this.elements = elements;
        this.renderer = renderer;
        this.onPicked = onPicked;
        this.results = elements;
    }

    @Override
    protected void init()
    {
        ConfigTextBox searchBox = new ConfigTextBox(font, this.width / 2 - 75, 32, 150, 18, new TranslationTextComponent("cold_sweat.config.editor.search"));
        searchBox.setHint(new TranslationTextComponent("cold_sweat.config.editor.search").withStyle(TextFormatting.DARK_GRAY));
        searchBox.setValue(search);
        searchBox.setResponder(this::search);
        this.addButton(searchBox);
        this.setInitialFocus(searchBox);

        this.addButton(new Button((this.width - ConfigScreen.BOTTOM_BUTTON_WIDTH) / 2, this.height - ConfigScreen.BOTTOM_BUTTON_Y_OFFSET, ConfigScreen.BOTTOM_BUTTON_WIDTH, 20, DialogTexts.GUI_CANCEL, button -> this.onClose()));
        this.setScroll(scrollRow);
    }

    private void search(String text)
    {
        this.search = text;
        String query = text.toLowerCase(Locale.ROOT).trim();
        this.results = elements.stream().filter(element -> renderer.getName(element).getString().toLowerCase(Locale.ROOT).contains(query)
                                                        || registry.getKey(element).toString().contains(query)).collect(Collectors.toList());
        this.setScroll(0);
    }

    private int getColumns()
    {   return Math.max(1, Math.min(MAX_COLUMNS, (this.width - 40) / SLOT_SIZE));
    }
    private int getVisibleRows()
    {   return Math.max(1, (this.height - ConfigScreen.BOTTOM_BUTTON_Y_OFFSET - 8 - GRID_TOP) / SLOT_SIZE);
    }
    private int getGridX()
    {   return (this.width - this.getColumns() * SLOT_SIZE) / 2;
    }
    private int getScrollbarX()
    {   return this.getGridX() + this.getColumns() * SLOT_SIZE + 4;
    }
    private int getMaxScroll()
    {   return Math.max(0, CSMath.ceil((double) results.size() / this.getColumns()) - this.getVisibleRows());
    }
    private void setScroll(int row)
    {   this.scrollRow = CSMath.clamp(row, 0, this.getMaxScroll());
    }

    @Nullable
    private E getElementAt(double mouseX, double mouseY)
    {
        int column = MathHelper.floor((mouseX - this.getGridX()) / SLOT_SIZE);
        int row = MathHelper.floor((mouseY - GRID_TOP) / SLOT_SIZE);
        if (column < 0 || column >= this.getColumns() || row < 0 || row >= this.getVisibleRows()) return null;
        int index = (row + scrollRow) * this.getColumns() + column;
        return index < results.size() ? results.get(index) : null;
    }

    @Override
    public void render(MatrixStack poseStack, int mouseX, int mouseY, float partialTick)
    {
        GuiGraphics graphics = new GuiGraphics(poseStack);
        this.renderBackground(poseStack);
        graphics.drawCenteredString(font, this.title, this.width / 2, ConfigScreen.TITLE_Y, 0xFFFFFF);

        int columns = this.getColumns();
        int rows = this.getVisibleRows();
        int gridX = this.getGridX();
        graphics.fill(gridX - 2, GRID_TOP - 2, gridX + columns * SLOT_SIZE + 2, GRID_TOP + rows * SLOT_SIZE + 2, 0x80000000);

        E hovered = this.getElementAt(mouseX, mouseY);
        int firstIndex = scrollRow * columns;
        for (int i = 0; i < columns * rows && firstIndex + i < results.size(); i++)
        {
            E element = results.get(firstIndex + i);
            int x = gridX + i % columns * SLOT_SIZE;
            int y = GRID_TOP + i / columns * SLOT_SIZE;
            if (element == hovered)
            {   graphics.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, 0x80FFFFFF);
            }
            renderer.render(graphics, element, x + 1, y + 1);
        }

        // Scrollbar
        if (this.getMaxScroll() > 0)
        {
            int height = rows * SLOT_SIZE;
            int barHeight = this.getScrollbarHeight();
            int barX = this.getScrollbarX();
            int barY = GRID_TOP + (height - barHeight) * scrollRow / this.getMaxScroll();
            graphics.fill(barX, GRID_TOP, barX + SCROLLBAR_WIDTH, GRID_TOP + height, 0x80000000);
            graphics.fill(barX, barY, barX + SCROLLBAR_WIDTH, barY + barHeight, draggingScrollbar ? 0xFFFFFFFF : 0xFFA0A0A0);
        }

        super.render(poseStack, mouseX, mouseY, partialTick);

        if (hovered != null)
        {   graphics.renderTooltip(font, Arrays.asList(renderer.getName(hovered), new StringTextComponent(registry.getKey(hovered).toString()).withStyle(TextFormatting.DARK_GRAY)),
                                   mouseX, mouseY);
        }
    }

    private int getScrollbarHeight()
    {   int rows = this.getVisibleRows();
        return Math.max(12, rows * SLOT_SIZE * rows / (rows + this.getMaxScroll()));
    }

    private void dragScrollbar(double mouseY)
    {
        double halfBar = this.getScrollbarHeight() / 2.0;
        this.setScroll((int) Math.round(CSMath.blend(0, this.getMaxScroll(), mouseY, GRID_TOP + halfBar, GRID_TOP + this.getVisibleRows() * SLOT_SIZE - halfBar)));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        if (button == 0)
        {
            E element = this.getElementAt(mouseX, mouseY);
            if (element != null)
            {   onPicked.accept(element);
                this.onClose();
                return true;
            }
            if (this.getMaxScroll() > 0 && mouseX >= this.getScrollbarX() && mouseX < this.getScrollbarX() + SCROLLBAR_WIDTH
            && mouseY >= GRID_TOP && mouseY < GRID_TOP + this.getVisibleRows() * SLOT_SIZE)
            {   this.draggingScrollbar = true;
                this.dragScrollbar(mouseY);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY)
    {
        if (draggingScrollbar)
        {   this.dragScrollbar(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button)
    {   this.draggingScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta)
    {   this.setScroll(scrollRow - (int) Math.signum(delta));
        return true;
    }

    @Override
    public void onClose()
    {   this.minecraft.setScreen(parentScreen);
    }
}
