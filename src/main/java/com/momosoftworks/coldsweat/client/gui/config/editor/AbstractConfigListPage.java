package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import com.momosoftworks.coldsweat.client.gui.config.AbstractConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.ConfigGuiElement;
import com.momosoftworks.coldsweat.client.gui.config.ConfigPanel;
import com.momosoftworks.coldsweat.client.gui.config.ConfigScreen;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigEntry.State;
import com.momosoftworks.coldsweat.core.network.message.EditConfigEntryMessage;
import com.momosoftworks.coldsweat.core.network.message.EditConfigEntryMessage.Action;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData.Source;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Util;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Lists the entries of a {@link RegistryHolder}, which can be edited, added, or removed
 */
public abstract class AbstractConfigListPage<T extends ConfigData, E> extends AbstractConfigPage
{
    private static final int ROW_HEIGHT = 28;
    private static final int ROW_TEXT_X = 27;
    private static final int TOOLTIP_WIDTH = 300;
    private static final int PAGE_NAME_Y = PAGE_HEADER_Y + 6;
    private static final int HEADER_Y = PAGE_HEADER_Y + 28;
    private static final int ADD_BUTTON_WIDTH = 80;
    // How far the mouse has to move to start dragging a row
    private static final int DRAG_THRESHOLD = 4;
    // Distance from the top and bottom where dragging a row scrolls the list
    private static final int DRAG_SCROLL_MARGIN = 16;

    private final RegistryHolder<T> registry;
    protected final ConfigElementRenderer<E> renderer;
    private final List<Row<T, E>> rows = new ArrayList<>();
    // Whether the server hasn't responded to an edit yet
    private boolean waiting = false;
    @Nullable
    private String error = null;
    private String search = "";
    // If present, only this entry and those that override it are shown
    @Nullable
    private ConfigEntry<T> filter = null;
    private Component header;
    private ImageButton clearFilterButton;
    private ImageButton resetOrderButton;
    @Nullable
    private RowWidget pressedRow = null;
    private double pressedY = 0;
    private boolean draggingRow = false;
    private double dragScroll = 0;
    private long lastDragTime = 0;

    public AbstractConfigListPage(Screen parentScreen, Component title, RegistryHolder<T> registry, ConfigElementRenderer<E> renderer)
    {
        super(parentScreen, title);
        this.registry = registry;
        this.renderer = renderer;
        this.header = title;
    }

    /**
     * @return The entry's most important properties, which wrap onto multiple lines if they are too long
     */
    protected abstract ConfigSummary getSummary(T data);

    /**
     * @return Details that don't fit in the summary
     */
    protected List<Component> getTooltip(T data)
    {   return List.of();
    }

    /**
     * @param loaded The entry as it is used in the game
     * @return The entries that are used instead of this one for some of its items or blocks
     */
    protected List<EntryOverride<T, E>> getOverrides(T loaded)
    {   return List.of();
    }

    /**
     * Converts a temperature to the given units. Only converted temperatures are rounded.
     * @param absolute See {@link Temperature#convert}
     */
    protected static String formatTemp(double temp, Temperature.Units from, Temperature.Units to, boolean absolute)
    {   return AbstractConfigEditorPage.formatNumber(from == to ? temp : Math.round(Temperature.convert(temp, from, to, absolute) * 100) / 100.0);
    }

    // Draws text that is cut off if it is too long
    private void drawText(GuiGraphicsExtractor graphics, Component text, int x, int y, int maxWidth, int color)
    {
        if (font.width(text) <= maxWidth)
        {   graphics.text(font, text, x, y, ClientOnlyHelper.legacyTextColor(color));
            return;
        }
        if (maxWidth >= font.width("..."))
        {   FormattedText line = FormattedText.composite(font.substrByWidth(text, maxWidth - font.width("...")), FormattedText.of("..."));
            graphics.text(font, Language.getInstance().getVisualOrder(line), x, y, ClientOnlyHelper.legacyTextColor(color));
        }
    }

    /**
     * @param entry The entry to edit, or null to create a new one
     */
    protected abstract Screen createEditor(@Nullable ConfigEntry<T> entry);

    public RegistryHolder<T> getRegistry()
    {   return registry;
    }

    @Nullable
    @Override
    public Component leftSectionTitle()
    {   return null;
    }

    @Nullable
    @Override
    public Component rightSectionTitle()
    {   return null;
    }

    // The search box takes the place of the titles
    @Override
    protected int getSectionTop()
    {   return HEADER_Y + 38;
    }

    @Override
    protected void init()
    {
        super.init();
        this.addRenderableOnly((graphics, mouseX, mouseY, partialTick) -> this.drawText(graphics, header, this.getColumnX(Side.LEFT), PAGE_NAME_Y, this.getHeaderWidth(), 0xFFFFFF));
        if (this.minecraft.player == null)
        {   this.addMessage("no_world", Component.translatable("cold_sweat.config.entries.no_world"));
            return;
        }
        this.addHeader();
        this.updateRows();
    }

    // Stays in place while the entries are scrolled
    private void addHeader()
    {
        int left = this.getColumnX(Side.LEFT);
        int width = this.getColumnWidth();
        EditBox searchBox = new EditBox(font, left + 1, HEADER_Y + 1, width - ADD_BUTTON_WIDTH - 27, 18, Component.translatable("cold_sweat.config.editor.search"));
        searchBox.setHint(Component.translatable("cold_sweat.config.editor.search").withStyle(ChatFormatting.DARK_GRAY));
        searchBox.setValue(search);
        searchBox.setResponder(text ->
        {   search = text;
            filter = null;
            this.updateEntries();
            this.setScroll(Side.LEFT, 0);
        });
        this.addRenderableWidget(searchBox);

        this.clearFilterButton = this.addRenderableWidget(new ImageButton(left + width - 20, PAGE_HEADER_Y, 20, 20, DELETE_SPRITES, button -> this.setFilter(null)));
        clearFilterButton.setTooltip(Tooltip.create(Component.translatable("cold_sweat.config.entries.overrides.clear")));

        this.resetOrderButton = this.addRenderableWidget(new ImageButton(left + width - ADD_BUTTON_WIDTH - 22, HEADER_Y, 20, 20, DIRECTION_RESET_SPRITES, button -> this.resetOrder()));
        resetOrderButton.setTooltip(Tooltip.create(Component.translatable("cold_sweat.config.entries.order.reset")));

        Button addButton = new Button.Builder(Component.translatable("cold_sweat.config.entries.add"), button ->
        {   if (!waiting) this.minecraft.setScreen(this.createEditor(null));
        }).pos(left + width - ADD_BUTTON_WIDTH, HEADER_Y).size(ADD_BUTTON_WIDTH, 20).build();
        addButton.active = hasPermission(true);
        if (!addButton.active)
        {   addButton.setTooltip(Tooltip.create(Component.translatable("cold_sweat.config.require_op")));
        }
        this.addRenderableWidget(addButton);
    }

    // The filter's title takes the place of the page buttons
    @Override
    protected boolean showPageButtons()
    {   return filter == null && super.showPageButtons();
    }

    // Leaves room for the page buttons, or the button that clears the filter
    private int getHeaderWidth()
    {   return this.getColumnWidth() - (this.showPageButtons() ? 68 : 24);
    }

    /**
     * Only shows the given entry and those that override it, or shows all entries if null
     */
    private void setFilter(@Nullable ConfigEntry<T> entry)
    {
        this.search = "";
        this.filter = entry;
        this.rebuildWidgets();
        this.setScroll(Side.LEFT, 0);
    }

    private void updateEntries()
    {
        this.pressedRow = null;
        this.draggingRow = false;
        List.copyOf(this.getElements(Side.LEFT)).forEach(element -> this.removeElement(element.id()));

        if (error != null)
        {   this.addMessage("error", Component.translatable("cold_sweat.config.entries.error", error).withStyle(ChatFormatting.RED));
        }
        if (rows.isEmpty())
        {   this.addMessage("empty", Component.translatable("cold_sweat.config.entries.empty"));
        }
        String query = search.toLowerCase(Locale.ROOT).trim();
        List<Row<T, E>> results = rows.stream().filter(row -> row.searchText().contains(query)).toList();
        Row<T, E> filterRow = rows.stream().filter(row -> row.entry() == filter).findFirst().orElse(null);
        if (filterRow != null)
        {   // The entry that is used comes first
            results = rows.stream().filter(row -> row == filterRow || filterRow.overrides().stream().anyMatch(override -> override.by() == row.entry().loaded().orElse(null))).toList();
        }
        this.header = filterRow != null ? Component.translatable("cold_sweat.config.entries.overrides.title", filterRow.name()) : title;
        clearFilterButton.visible = filterRow != null;
        resetOrderButton.active = registry.isReordered() && hasPermission(true);
        if (results.isEmpty() && !rows.isEmpty())
        {   this.addMessage("no_results", Component.translatable("cold_sweat.config.entries.no_results"));
        }
        results.forEach(this::addRow);
    }

    private void addMessage(String id, Component message)
    {
        List<FormattedCharSequence> lines = font.split(message, this.getColumnWidth());
        this.addElement(id, Side.LEFT, lines.size() * 10 + 8, (graphics, x, y, width, height, mouseX, mouseY, partialTick) ->
        {
            for (int i = 0; i < lines.size(); i++)
            {   graphics.centeredText(font, lines.get(i), x + width / 2, y + 4 + i * 10, ClientOnlyHelper.legacyTextColor(0xFFFFFF));
            }
        });
    }

    private void addRow(Row<T, E> row)
    {
        ConfigEntry<T> entry = row.entry();
        List<AbstractWidget> buttons = new ArrayList<>();
        if (hasPermission(true))
        {
            boolean isDatapack = entry.data().source() == Source.DATAPACK;
            if (entry.canEdit())
            {
                buttons.add(this.createButton(DELETE_SPRITES, isDatapack ? "disable" : "delete", () -> this.remove(row)));
                if (isDatapack && entry.state() == State.EDITED)
                {   buttons.add(this.createButton(DIRECTION_RESET_SPRITES, "reset", () -> this.sendEdit(new EditConfigEntryMessage(Action.RESET, entry))));
                }
                buttons.add(this.createButton(EDIT_SPRITES, "edit", () -> this.minecraft.setScreen(this.createEditor(entry))));
            }
            else if (isDatapack && entry.state() == State.DISABLED)
            {   buttons.add(this.createButton(ENABLE_SPRITES, "enable", () -> this.sendEdit(new EditConfigEntryMessage(Action.ENABLE, entry))));
            }
        }
        int rowWidth = this.getColumnWidth() - 22 * buttons.size() - 3;
        ConfigSummary.Wrapped summary = row.summary().wrap(font, rowWidth - ROW_TEXT_X - 4);
        int height = ROW_HEIGHT + (summary.lines() - 1) * ConfigSummary.LINE_HEIGHT;
        buttons.forEach(button -> button.setY((height - 2 - button.getHeight()) / 2));
        RowWidget rowWidget = new RowWidget(row, summary, height - 2);
        // The row's background is drawn behind the buttons
        List<AbstractWidget> widgets = new ArrayList<>(List.of(rowWidget));
        widgets.addAll(buttons);
        this.addElement("entry", Side.LEFT, height, true, widgets).onResize(width ->
        {
            for (int i = 0; i < buttons.size(); i++)
            {   buttons.get(i).setX(width - 22 * (i + 1) - 1);
            }
            rowWidget.setWidth(width - 22 * buttons.size() - 3);
            rowWidget.panelWidth = width;
        });
    }

    private ImageButton createButton(WidgetSprites sprites, String name, Runnable onPress)
    {
        Component label = Component.translatable("cold_sweat.config.entries." + name);
        ImageButton button = new ImageButton(0, 3, 20, 20, sprites, btn ->
        {   if (!waiting) onPress.run();
        }, label);
        button.setTooltip(Tooltip.create(label));
        return button;
    }

    private void remove(Row<T, E> row)
    {
        Runnable remove = () ->
        {   if (row.entry() == filter) this.setFilter(null);
            this.sendEdit(new EditConfigEntryMessage(Action.REMOVE, row.entry()));
        };
        if (row.entry().data().source() == Source.DATAPACK)
        {   remove.run();
            return;
        }
        this.minecraft.setScreen(new ConfirmScreen(confirmed ->
        {   this.minecraft.setScreen(this);
            if (confirmed) remove.run();
        }, Component.translatable("cold_sweat.config.entries.delete.confirm"), Component.translatable("cold_sweat.config.entries.delete.warning", row.name())));
    }

    private void resetOrder()
    {
        if (waiting) return;
        this.minecraft.setScreen(new ConfirmScreen(confirmed ->
        {   this.minecraft.setScreen(this);
            if (confirmed) this.sendEdit(EditConfigEntryMessage.resetOrder(registry));
        }, Component.translatable("cold_sweat.config.entries.order.reset.confirm"), Component.translatable("cold_sweat.config.entries.order.reset.warning")));
    }

    // Rows can only be moved while all of them are shown
    private boolean canReorder()
    {   return !waiting && filter == null && search.isBlank() && rows.size() > 1 && hasPermission(true);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks)
    {
        if (draggingRow) this.dragRow(mouseY);
        super.extractRenderState(graphics, mouseX, mouseY, partialTicks);
    }

    // Moves the pressed row toward the mouse
    private void dragRow(int mouseY)
    {
        long time = Util.getMillis();
        int top = this.getViewTop();
        int bottom = this.getViewBottom();
        // Scroll faster as the mouse gets closer to the edge
        int overflow = Math.min(0, mouseY - top - DRAG_SCROLL_MARGIN) + Math.max(0, mouseY - bottom + DRAG_SCROLL_MARGIN);
        this.dragScroll = overflow == 0 ? 0 : dragScroll + CSMath.clamp(overflow, -DRAG_SCROLL_MARGIN * 2, DRAG_SCROLL_MARGIN * 2) * (time - lastDragTime) / 100.0;
        this.setScroll(Side.LEFT, this.getScroll(Side.LEFT) + (int) dragScroll);
        this.dragScroll -= (int) dragScroll;
        this.lastDragTime = time;

        List<ConfigGuiElement> elements = this.getElements(Side.LEFT);
        int index = 0;
        int rowTop = this.getContentTop(Side.LEFT) - this.getScroll(Side.LEFT);
        while (!elements.get(index).widgets().contains(pressedRow))
        {   rowTop += elements.get(index++).height();
        }
        int height = elements.get(index).height();
        int y = CSMath.clamp(mouseY, top, bottom - 1);
        // Rows have different heights, so they only swap if the mouse would still be over the one being dragged
        while (index + 1 < elements.size() && y >= rowTop + Math.max(height, elements.get(index + 1).height()))
        {   rowTop += elements.get(index + 1).height();
            this.moveElement(Side.LEFT, index, ++index);
        }
        while (index > 0 && isRow(elements.get(index - 1)) && y < rowTop - Math.max(0, elements.get(index - 1).height() - height))
        {   rowTop -= elements.get(index - 1).height();
            this.moveElement(Side.LEFT, index, --index);
        }
    }

    // Messages can be displayed above the rows
    private static boolean isRow(ConfigGuiElement element)
    {   return element.id().equals("entry");
    }

    private void dropRow(Row<T, E> row)
    {
        List<Row<T, E>> order = this.getElements(Side.LEFT).stream().filter(AbstractConfigListPage::isRow).map(element -> ((RowWidget) element.widgets().get(0)).row).toList();
        if (order.equals(rows)) return;
        this.rows.clear();
        this.rows.addAll(order);
        int next = order.indexOf(row) + 1;
        this.sendEdit(EditConfigEntryMessage.move(row.entry(), next < order.size() ? order.get(next).entry() : null));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY)
    {
        if (pressedRow == null || event.button() != 0) return super.mouseDragged(event, dragX, dragY);
        if (!draggingRow && Math.abs(event.y() - pressedY) >= DRAG_THRESHOLD && this.canReorder())
        {   this.draggingRow = true;
            this.dragScroll = 0;
            this.lastDragTime = Util.getMillis();
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event)
    {
        RowWidget pressed = pressedRow;
        if (pressed != null && event.button() == 0)
        {
            boolean dragged = draggingRow;
            this.pressedRow = null;
            this.draggingRow = false;
            this.setFocused(null);
            if (dragged) this.dropRow(pressed.row);
            // Rows are clicked once the mouse is released, in case they are dragged
            else if (pressed.active && pressed.isMouseOver(event.x(), event.y()) && this.isInView(event.y()))
            {   pressed.playDownSound(this.minecraft.getSoundManager());
                pressed.onPress(event);
            }
        }
        return super.mouseReleased(event);
    }

    /**
     * Sends a change to the server, which responds with the new entries
     */
    public void sendEdit(EditConfigEntryMessage message)
    {
        // Reloading the configs would discard unsaved settings from other tabs
        ConfigScreen.saveConfig();
        ClientPacketDistributor.sendToServer(message);
        this.waiting = true;
        this.error = null;
    }

    /**
     * @param editResponse Whether this is the response to an edit
     * @param error The reason that an edit failed, if it did
     */
    public void onEntriesReceived(boolean editResponse, @Nullable String error)
    {
        // Settings are synced before the edit is applied, so the entries are outdated until the response
        if (waiting && !editResponse) return;
        this.waiting = false;
        this.error = error;
        if (this.minecraft.player != null) this.updateRows();
    }

    private void updateRows()
    {
        ConfigEntry<T> filter = this.filter != null ? this.findCurrent(this.filter) : null;
        this.rows.clear();
        registry.entries().forEach(entry -> rows.add(this.createRow(entry)));
        // Show all entries once nothing overrides this one
        this.filter = rows.stream().filter(row -> row.entry() == filter && !row.overrides().isEmpty()).map(Row::entry).findFirst().orElse(null);
        this.updateEntries();
    }

    // Finds the entry after configs are reloaded. TOML entries' IDs change if an earlier one is removed, so unchanged entries are preferred
    @Nullable
    private ConfigEntry<T> findCurrent(ConfigEntry<T> entry)
    {
        int hash = entry.hash(RegistryHelper.getRegistryAccess());
        Predicate<ConfigEntry<T>> sameId = other -> other.data().sourceId().equals(entry.data().sourceId());
        List<ConfigEntry<T>> sameSource = registry.entries().stream().filter(other -> other.data().source() == entry.data().source()).toList();
        List<ConfigEntry<T>> unchanged = sameSource.stream().filter(other -> other.hash(RegistryHelper.getRegistryAccess()) == hash).toList();
        return unchanged.stream().filter(sameId).findFirst()
                        .or(() -> unchanged.stream().findFirst())
                        .or(() -> sameSource.stream().filter(sameId).findFirst()).orElse(null);
    }

    private Row<T, E> createRow(ConfigEntry<T> entry)
    {
        T data = entry.data();
        Registry<E> elementRegistry = registry.elementRegistry();
        List<Component> names = new ArrayList<>();
        registry.<E>getElements(data).forEach(element -> names.add(renderer.getName(element, elementRegistry)),
                                              element -> names.add(Component.literal("!").append(renderer.getName(element, elementRegistry))));
        NegatableList<ResourceKey<E>> missing = registry.<E>getIds(data).missing();
        List<Component> missingNames = new ArrayList<>();
        missing.forEach(key -> missingNames.add(renderer.getMissingName(key)),
                        key -> missingNames.add(Component.literal("!").withStyle(ChatFormatting.GOLD).append(renderer.getMissingName(key))));

        List<Component> tooltip = new ArrayList<>();
        for (List<Component> list : List.of(names, missingNames))
        {
            tooltip.addAll(list.subList(0, Math.min(list.size(), 8)));
            if (list.size() > 8)
            {   tooltip.add(Component.literal("..."));
            }
        }
        names.addAll(missingNames);
        Component name = names.isEmpty() ? Component.translatable("cold_sweat.config.editor.unknown")
                       : names.size() == 1 ? names.get(0)
                       : Component.translatable("cold_sweat.config.entries.more", names.get(0), names.size() - 1);

        tooltip.addAll(this.getTooltip(data));
        List<EntryOverride<T, E>> overrides = entry.loaded().map(this::getOverrides).orElse(List.of());
        Map<E, OverrideType> overridden = new LinkedHashMap<>();
        overrides.forEach(override -> overridden.merge(override.element(), override.type(), (a, b) -> a.compareTo(b) < 0 ? a : b));
        for (OverrideType type : OverrideType.values())
        {   this.addOverrideWarning(tooltip, overridden, type);
        }
        if (!overrides.isEmpty())
        {   tooltip.add(Component.translatable("cold_sweat.config.entries.overrides.show").withStyle(ChatFormatting.GRAY));
        }
        tooltip.add((switch (entry.data().source())
        {   case TOML -> Component.translatable("cold_sweat.config.entries.source.toml");
            case JSON -> Component.translatable("cold_sweat.config.entries.source.json", entry.data().sourceId());
            case DATAPACK -> Component.translatable("cold_sweat.config.entries.source.datapack", entry.data().sourceId());
            case CODE -> Component.translatable("cold_sweat.config.entries.source.code");
        }).withStyle(ChatFormatting.GRAY));
        if (entry.state() == State.LOCKED)
        {   tooltip.add(Component.translatable("cold_sweat.config.entries.source.locked").withStyle(ChatFormatting.RED));
        }
        if (!hasPermission(true))
        {   tooltip.add(Component.translatable("cold_sweat.config.require_op").withStyle(ChatFormatting.RED));
        }
        List<E> icons = RegistryHelper.mapRegistryTagList(elementRegistry, registry.getElements(data)).stream().filter(Objects::nonNull).toList();
        // Includes the items or blocks in each tag
        String searchText = Stream.concat(names.stream().map(Component::getString),
                                          icons.stream().map(icon -> renderer.getName(icon).getString() + "\n" + elementRegistry.getKey(icon)))
                                  .collect(Collectors.joining("\n")).toLowerCase(Locale.ROOT);
        return new Row<>(entry, name, this.getSummary(data), icons, missing.requirements(), overrides, searchText, tooltip.stream().reduce((a, b) -> a.copy().append(CommonComponents.NEW_LINE).append(b)).orElseThrow());
    }

    private void addOverrideWarning(List<Component> tooltip, Map<E, OverrideType> overridden, OverrideType type)
    {
        List<String> names = overridden.keySet().stream().filter(element -> overridden.get(element) == type)
                                       .map(element -> renderer.getName(Either.right(element), registry.elementRegistry()).getString()).toList();
        if (names.isEmpty()) return;
        Component name = Component.literal(String.join(", ", names.subList(0, Math.min(names.size(), 3))));
        if (names.size() > 3)
        {   name = Component.translatable("cold_sweat.config.entries.more", name, names.size() - 3);
        }
        String key = type.name().toLowerCase(Locale.ROOT) + (names.size() == 1 ? ".single" : ".multiple");
        tooltip.add(Component.translatable("cold_sweat.config.entries.overridden." + key, name).withStyle(ChatFormatting.YELLOW));
    }

    private record Row<T extends ConfigData, E>(ConfigEntry<T> entry, Component name, ConfigSummary summary, List<E> icons, List<ResourceKey<E>> missingIcons, List<EntryOverride<T, E>> overrides, String searchText, Component tooltip) {}

    /**
     * @param element The item or block that is affected
     * @param by The entry that is used instead
     */
    public record EntryOverride<T extends ConfigData, E>(E element, T by, OverrideType type) {}

    // Ordered from most to least important
    public enum OverrideType
    {
        FULL,
        // Only some of the entry's values are overridden
        PARTIAL,
        // Depends on other conditions, like NBT
        CONDITIONAL
    }

    // Entries can be dragged, and those that are overridden can be clicked
    private class RowWidget extends AbstractButton
    {
        private final Row<T, E> row;
        private final ConfigSummary.Wrapped summary;
        private int panelWidth = 0;

        RowWidget(Row<T, E> row, ConfigSummary.Wrapped summary, int height)
        {
            super(0, 0, 0, height, row.name);
            this.row = row;
            this.summary = summary;
            this.active = !row.overrides.isEmpty();
        }

        @Override
        public void onPress(InputWithModifiers input)
        {   setFilter(row.entry);
        }

        // Inactive widgets aren't clicked, but any row can be dragged
        @Override
        public boolean isMouseOver(double mouseX, double mouseY)
        {
            return this.visible && (this.active || canReorder())
                && mouseX >= this.getX() && mouseX < this.getX() + this.width && mouseY >= this.getY() && mouseY < this.getY() + this.height;
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick)
        {
            if (event.button() != 0 || !this.isMouseOver(event.x(), event.y())) return false;
            pressedRow = this;
            pressedY = event.y();
            return true;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick)
        {
            // Skip rows that are scrolled out of view
            if (this.getY() + this.height < getViewTop() || this.getY() > getViewBottom()) return;
            State state = row.entry.state();
            boolean disabled = state == State.DISABLED || state == State.LOCKED;

            boolean highlighted = draggingRow ? this == pressedRow : this.active && this.isHoveredOrFocused();
            ConfigPanel.render(graphics, highlighted ? ConfigPanel.Background.HOVERED_PANEL : ConfigPanel.Background.PANEL, this.getX(), this.getY(), panelWidth, this.height, disabled ? 0.5f : 1f);
            int iconY = this.getY() + (this.height - 16) / 2;
            renderer.render(graphics, row.icons, row.missingIcons, this.getX() + 5, iconY);
            if (disabled)
            {   graphics.nextStratum();
                graphics.fill(this.getX() + 5, iconY, this.getX() + 21, iconY + 16, 0xA0202020);
            }
            if (!row.overrides.isEmpty())
            {   graphics.nextStratum();
                graphics.text(font, "!", this.getX() + 21 - font.width("!"), iconY + 9, ClientOnlyHelper.legacyTextColor(0xFFFF55));
            }

            MutableComponent name = row.name.copy();
            if (disabled)
            {   name = Component.empty().append(name.withStyle(ChatFormatting.STRIKETHROUGH)).append(" ").append(Component.translatable("cold_sweat.config.entries.state.disabled"));
            }
            else if (state == State.EDITED)
            {   name.append(" ").append(Component.translatable("cold_sweat.config.entries.state.edited").withStyle(ChatFormatting.YELLOW));
            }
            drawText(graphics, name, this.getX() + ROW_TEXT_X, this.getY() + 4, this.width - ROW_TEXT_X - 4, disabled ? 0x808080 : 0xFFFFFF);
            summary.render(graphics, font, this.getX() + ROW_TEXT_X, this.getY() + 14, disabled);

            // Widget tooltips are too narrow for long IDs
            if (this.isHovered() && !draggingRow)
            {   Component tooltip = !canReorder() ? row.tooltip
                                  : row.tooltip.copy().append(CommonComponents.NEW_LINE).append(Component.translatable("cold_sweat.config.entries.order.drag").withStyle(ChatFormatting.GRAY));
                graphics.setTooltipForNextFrame(font.split(tooltip, Math.min(TOOLTIP_WIDTH, AbstractConfigListPage.this.width - 20)), mouseX, mouseY);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narration)
        {   this.defaultButtonNarrationText(narration);
        }
    }
}
