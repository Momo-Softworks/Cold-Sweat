package com.momosoftworks.coldsweat.client.gui.config.editor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.stream.Collectors;
import net.minecraftforge.registries.IForgeRegistryEntry;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.util.text.StringTextComponent;
import com.momosoftworks.coldsweat.client.gui.config.ConfigTextBox;
import com.mojang.blaze3d.matrix.MatrixStack;
import com.momosoftworks.coldsweat.client.gui.config.ConfigScreen;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.util.text.TextFormatting;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import com.momosoftworks.coldsweat.client.gui.config.ConfigPanel;
import com.momosoftworks.coldsweat.client.gui.config.ConfigScrollbar;
import net.minecraft.client.gui.widget.button.Button;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.DialogTexts;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.registry.Registry;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * A searchable grid or list of every element in a registry
 */
public class ElementPickerScreen<E extends IForgeRegistryEntry<E>> extends Screen
{
    private static final int SLOT_SIZE = 20;
    private static final int MAX_COLUMNS = 16;
    private static final int LIST_COLUMNS = 2;
    private static final int LIST_ROW_HEIGHT = 22;
    private static final int MAX_LIST_COLUMN_WIDTH = 180;
    private static final int GRID_TOP = 60;
    private static final int PADDING = 4;

    private final Screen parentScreen;
    private final Registry<E> registry;
    private final List<E> elements;
    private final ConfigElementRenderer<E> renderer;
    private final Consumer<E> onPicked;

    private List<E> results;
    private String search = "";
    private int scrollRow = 0;
    private boolean draggingScrollbar = false;
    private double scrollbarGrabOffset = 0;

    public ElementPickerScreen(Screen parentScreen, ITextComponent title, Registry<E> registry, List<E> elements, ConfigElementRenderer<E> renderer, Consumer<E> onPicked)
    {
        super(title);
        this.parentScreen = parentScreen;
        this.registry = registry;
        this.elements = renderer.showsNames() ? elements.stream().sorted(Comparator.comparing(element -> renderer.getName(element).getString(), String.CASE_INSENSITIVE_ORDER)).collect(Collectors.toList())
                                              : elements;
        this.renderer = renderer;
        this.onPicked = onPicked;
        this.results = this.elements;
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

    private int getSlotWidth()
    {   return renderer.showsNames() ? Math.min(MAX_LIST_COLUMN_WIDTH, (this.width - 40) / LIST_COLUMNS) : SLOT_SIZE;
    }
    private int getSlotHeight()
    {   return renderer.showsNames() ? LIST_ROW_HEIGHT : SLOT_SIZE;
    }
    private int getColumns()
    {   return renderer.showsNames() ? LIST_COLUMNS : Math.max(1, Math.min(MAX_COLUMNS, (this.width - 40) / SLOT_SIZE));
    }
    private int getVisibleRows()
    {   return Math.max(1, (this.height - ConfigScreen.BOTTOM_BUTTON_Y_OFFSET - 8 - GRID_TOP) / this.getSlotHeight());
    }
    private int getGridX()
    {   return (this.width - this.getColumns() * this.getSlotWidth()) / 2;
    }
    private int getScrollbarX()
    {   return this.getGridX() + this.getColumns() * this.getSlotWidth() + PADDING + 3;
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
        int column = MathHelper.floor((mouseX - this.getGridX()) / this.getSlotWidth());
        int row = MathHelper.floor((mouseY - GRID_TOP) / this.getSlotHeight());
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
        int slotWidth = this.getSlotWidth();
        int slotHeight = this.getSlotHeight();
        ConfigPanel.render(graphics, gridX - PADDING, GRID_TOP - PADDING, columns * slotWidth + PADDING * 2, rows * slotHeight + PADDING * 2);

        E hovered = this.getElementAt(mouseX, mouseY);
        int firstIndex = scrollRow * columns;
        for (int i = 0; i < columns * rows && firstIndex + i < results.size(); i++)
        {
            E element = results.get(firstIndex + i);
            int x = gridX + i % columns * slotWidth;
            int y = GRID_TOP + i / columns * slotHeight;
            ConfigPanel.render(graphics, element == hovered ? ConfigPanel.Background.HOVERED_ENTRY : ConfigPanel.Background.ENTRY, x + 1, y + 1, slotWidth - 2, slotHeight - 2);
            int iconOffset = (slotHeight - 16) / 2;
            renderer.render(graphics, element, x + iconOffset, y + iconOffset);
            if (renderer.showsNames())
            {   graphics.drawString(font, this.getShortName(element), x + 24, y + (slotHeight - font.lineHeight) / 2 + 1, 0xFFFFFF);
            }
        }

        // Scrollbar
        if (this.getMaxScroll() > 0)
        {
            int height = rows * slotHeight;
            int barHeight = this.getScrollbarHeight();
            int barX = this.getScrollbarX();
            int barY = (int) this.getScrollbarY();
            boolean highlighted = draggingScrollbar || ConfigScrollbar.isMouseOverHandle(mouseX, mouseY, barX, barY, barHeight);
            ConfigScrollbar.render(graphics, barX, GRID_TOP, height, barY, barHeight, highlighted);
        }

        super.render(poseStack, mouseX, mouseY, partialTick);

        if (hovered != null)
        {
            List<ITextComponent> tooltip = new ArrayList<>();
            ITextComponent name = renderer.getName(hovered);
            // Names in the list don't need to be repeated unless they are cut off
            if (!renderer.showsNames() || !this.getShortName(hovered).equals(name.getString()))
            {   tooltip.add(name);
            }
            tooltip.add(new StringTextComponent(registry.getKey(hovered).toString()).withStyle(TextFormatting.GRAY));
            graphics.renderTooltip(font, tooltip, mouseX, mouseY);
        }
    }

    // Cuts off names that don't fit in their column
    private String getShortName(E element)
    {
        String name = renderer.getName(element).getString();
        int width = this.getSlotWidth() - 28;
        return font.width(name) <= width ? name : font.plainSubstrByWidth(name, width - font.width("...")) + "...";
    }

    private double getScrollbarY()
    {
        int trackHeight = this.getVisibleRows() * this.getSlotHeight() - this.getScrollbarHeight();
        return GRID_TOP + (double) trackHeight * scrollRow / this.getMaxScroll();
    }

    private int getScrollbarHeight()
    {   int rows = this.getVisibleRows();
        return ConfigScrollbar.getHandleHeight(12, rows * this.getSlotHeight(), (rows + this.getMaxScroll()) * this.getSlotHeight());
    }

    private void dragScrollbar(double mouseY)
    {
        int maxBarY = GRID_TOP + this.getVisibleRows() * this.getSlotHeight() - this.getScrollbarHeight();
        this.setScroll((int) Math.round(CSMath.blend(0, this.getMaxScroll(), mouseY - scrollbarGrabOffset, GRID_TOP, maxBarY)));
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
            if (this.getMaxScroll() > 0 && mouseX >= this.getScrollbarX() && mouseX < this.getScrollbarX() + ConfigScrollbar.WIDTH
            && mouseY >= GRID_TOP && mouseY < GRID_TOP + this.getVisibleRows() * this.getSlotHeight())
            {   this.draggingScrollbar = true;
                this.scrollbarGrabOffset = ConfigScrollbar.getGrabOffset(mouseY, this.getScrollbarY(), this.getScrollbarHeight());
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
