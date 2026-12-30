package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import net.minecraft.client.input.MouseButtonEvent;
import com.momosoftworks.coldsweat.client.gui.config.ConfigScreen;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.core.Registry;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * A searchable grid of every element in a registry
 */
public class ElementPickerScreen<E> extends Screen
{
    private static final int SLOT_SIZE = 18;
    private static final int MAX_COLUMNS = 16;
    private static final int GRID_TOP = 58;
    private static final int SCROLLBAR_WIDTH = 6;

    private final Screen parentScreen;
    private final Registry<E> registry;
    private final List<E> elements;
    private final ConfigElementRenderer<E> renderer;
    private final Consumer<E> onPicked;

    private List<E> results;
    private String search = "";
    private int scrollRow = 0;
    private boolean draggingScrollbar = false;

    public ElementPickerScreen(Screen parentScreen, Component title, Registry<E> registry, List<E> elements, ConfigElementRenderer<E> renderer, Consumer<E> onPicked)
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
        EditBox searchBox = new EditBox(font, this.width / 2 - 75, 32, 150, 18, Component.translatable("cold_sweat.config.editor.search"));
        searchBox.setHint(Component.translatable("cold_sweat.config.editor.search").withStyle(ChatFormatting.DARK_GRAY));
        searchBox.setValue(search);
        searchBox.setResponder(this::search);
        this.addRenderableWidget(searchBox);
        this.setInitialFocus(searchBox);

        this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> this.onClose())
            .pos((this.width - ConfigScreen.BOTTOM_BUTTON_WIDTH) / 2, this.height - ConfigScreen.BOTTOM_BUTTON_Y_OFFSET)
            .size(ConfigScreen.BOTTOM_BUTTON_WIDTH, 20)
            .build());
        this.setScroll(scrollRow);
    }

    private void search(String text)
    {
        this.search = text;
        String query = text.toLowerCase(Locale.ROOT).trim();
        this.results = elements.stream().filter(element -> renderer.getName(element).getString().toLowerCase(Locale.ROOT).contains(query)
                                                        || registry.getKey(element).toString().contains(query)).toList();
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
        int column = Mth.floor((mouseX - this.getGridX()) / SLOT_SIZE);
        int row = Mth.floor((mouseY - GRID_TOP) / SLOT_SIZE);
        if (column < 0 || column >= this.getColumns() || row < 0 || row >= this.getVisibleRows()) return null;
        int index = (row + scrollRow) * this.getColumns() + column;
        return index < results.size() ? results.get(index) : null;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics)
    {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        super.extractRenderState(graphics);
        graphics.centeredText(font, this.title, this.width / 2, ConfigScreen.TITLE_Y, ClientOnlyHelper.legacyTextColor(0xFFFFFF));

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

        if (hovered != null)
        {   graphics.setTooltipForNextFrame(font, List.of(renderer.getName(hovered), Component.literal(registry.getKey(hovered).toString()).withStyle(ChatFormatting.DARK_GRAY)),
                                   Optional.empty(), mouseX, mouseY);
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
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick)
    {
        if (event.button() == 0)
        {
            E element = this.getElementAt(event.x(), event.y());
            if (element != null)
            {   onPicked.accept(element);
                this.onClose();
                return true;
            }
            if (this.getMaxScroll() > 0 && event.x() >= this.getScrollbarX() && event.x() < this.getScrollbarX() + SCROLLBAR_WIDTH
            && event.y() >= GRID_TOP && event.y() < GRID_TOP + this.getVisibleRows() * SLOT_SIZE)
            {   this.draggingScrollbar = true;
                this.dragScrollbar(event.y());
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY)
    {
        if (draggingScrollbar)
        {   this.dragScrollbar(event.y());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event)
    {   this.draggingScrollbar = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY)
    {   this.setScroll(scrollRow - (int) Math.signum(deltaY));
        return true;
    }

    @Override
    public void onClose()
    {   this.minecraft.gui.setScreen(parentScreen);
    }
}
