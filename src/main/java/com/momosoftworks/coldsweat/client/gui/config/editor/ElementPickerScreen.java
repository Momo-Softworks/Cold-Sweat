package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.momosoftworks.coldsweat.client.gui.config.ConfigPanel;
import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import net.minecraft.client.input.MouseButtonEvent;
import com.momosoftworks.coldsweat.client.gui.config.ConfigScreen;
import com.momosoftworks.coldsweat.client.gui.config.ConfigScrollbar;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * A searchable grid or list of every element in a registry
 */
public class ElementPickerScreen<E> extends Screen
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

    public ElementPickerScreen(Screen parentScreen, Component title, Registry<E> registry, List<E> elements, ConfigElementRenderer<E> renderer, Consumer<E> onPicked)
    {
        super(title);
        this.parentScreen = parentScreen;
        this.registry = registry;
        this.elements = renderer.showsNames() ? elements.stream().sorted(Comparator.comparing(element -> renderer.getName(element).getString(), String.CASE_INSENSITIVE_ORDER)).toList()
                                              : elements;
        this.renderer = renderer;
        this.onPicked = onPicked;
        this.results = this.elements;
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
        int column = Mth.floor((mouseX - this.getGridX()) / this.getSlotWidth());
        int row = Mth.floor((mouseY - GRID_TOP) / this.getSlotHeight());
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
            {   graphics.text(font, this.getShortName(element), x + 24, y + (slotHeight - font.lineHeight) / 2 + 1, ClientOnlyHelper.legacyTextColor(0xFFFFFF));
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

        if (hovered != null)
        {
            List<Component> tooltip = new ArrayList<>();
            Component name = renderer.getName(hovered);
            // Names in the list don't need to be repeated unless they are cut off
            if (!renderer.showsNames() || !this.getShortName(hovered).equals(name.getString()))
            {   tooltip.add(name);
            }
            tooltip.add(Component.literal(registry.getKey(hovered).toString()).withStyle(ChatFormatting.GRAY));
            graphics.setTooltipForNextFrame(font, tooltip, Optional.empty(), mouseX, mouseY);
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
            if (this.getMaxScroll() > 0 && event.x() >= this.getScrollbarX() && event.x() < this.getScrollbarX() + ConfigScrollbar.WIDTH
            && event.y() >= GRID_TOP && event.y() < GRID_TOP + this.getVisibleRows() * this.getSlotHeight())
            {   this.draggingScrollbar = true;
                this.scrollbarGrabOffset = ConfigScrollbar.getGrabOffset(event.y(), this.getScrollbarY(), this.getScrollbarHeight());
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
