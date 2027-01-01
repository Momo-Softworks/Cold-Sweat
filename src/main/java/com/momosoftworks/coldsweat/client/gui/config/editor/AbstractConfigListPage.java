package com.momosoftworks.coldsweat.client.gui.config.editor;

import java.util.Arrays;
import net.minecraftforge.registries.IForgeRegistryEntry;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.util.text.StringTextComponent;
import com.momosoftworks.coldsweat.client.gui.config.ConfigTextBox;
import com.mojang.blaze3d.matrix.MatrixStack;
import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.gui.config.AbstractConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.ConfigPanel;
import com.momosoftworks.coldsweat.client.gui.config.ConfigScreen;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigEntry.State;
import com.momosoftworks.coldsweat.core.network.ColdSweatPacketHandler;
import com.momosoftworks.coldsweat.core.network.message.EditConfigEntryMessage;
import com.momosoftworks.coldsweat.core.network.message.EditConfigEntryMessage.Action;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData.Source;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.util.text.TextFormatting;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import com.momosoftworks.coldsweat.client.gui.config.ConfigGuiElement;
import com.momosoftworks.coldsweat.client.gui.util.ImageButton;
import net.minecraft.client.gui.widget.button.Button;
import net.minecraft.client.gui.widget.Widget;
import com.momosoftworks.coldsweat.client.gui.util.WidgetTooltip;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.button.AbstractButton;
import net.minecraft.util.text.LanguageMap;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.ITextProperties;
import net.minecraft.util.text.IFormattableTextComponent;
import net.minecraft.util.IReorderingProcessor;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.Util;
import net.minecraft.util.registry.Registry;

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
public abstract class AbstractConfigListPage<T extends ConfigData, E extends IForgeRegistryEntry<E>> extends AbstractConfigPage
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
    private ITextComponent header;
    private ImageButton clearFilterButton;
    private ImageButton resetOrderButton;
    @Nullable
    private RowWidget pressedRow = null;
    private double pressedY = 0;
    private boolean draggingRow = false;
    private double dragScroll = 0;
    private long lastDragTime = 0;

    public AbstractConfigListPage(Screen parentScreen, ITextComponent title, RegistryHolder<T> registry, ConfigElementRenderer<E> renderer)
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
    protected List<ITextComponent> getTooltip(T data)
    {   return Arrays.asList();
    }

    /**
     * @param loaded The entry as it is used in the game
     * @return The entries that are used instead of this one for some of its items or blocks
     */
    protected List<EntryOverride<T, E>> getOverrides(T loaded)
    {   return Arrays.asList();
    }

    /**
     * Converts a temperature to the given units. Only converted temperatures are rounded.
     * @param absolute See {@link Temperature#convert}
     */
    protected static String formatTemp(double temp, Temperature.Units from, Temperature.Units to, boolean absolute)
    {   return AbstractConfigEditorPage.formatNumber(from == to ? temp : Math.round(Temperature.convert(temp, from, to, absolute) * 100) / 100.0);
    }

    // Draws text that is cut off if it is too long
    private void drawText(GuiGraphics graphics, ITextComponent text, int x, int y, int maxWidth, int color)
    {
        if (font.width(text) <= maxWidth)
        {   graphics.drawString(font, text, x, y, color);
            return;
        }
        if (maxWidth >= font.width("..."))
        {   ITextProperties line = ITextProperties.composite(font.substrByWidth(text, maxWidth - font.width("...")), ITextProperties.of("..."));
            graphics.drawString(font, LanguageMap.getInstance().getVisualOrder(line), x, y, color);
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
    public ITextComponent leftSectionTitle()
    {   return null;
    }

    @Nullable
    @Override
    public ITextComponent rightSectionTitle()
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
        this.addRenderableOnly((poseStack, mouseX, mouseY, partialTick) -> this.drawText(new GuiGraphics(poseStack), header, this.getColumnX(Side.LEFT), PAGE_NAME_Y, this.getHeaderWidth(), 0xFFFFFF));
        if (this.minecraft.player == null)
        {   this.addMessage("no_world", new TranslationTextComponent("cold_sweat.config.entries.no_world"));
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
        ConfigTextBox searchBox = new ConfigTextBox(font, left + 1, HEADER_Y + 1, width - ADD_BUTTON_WIDTH - 27, 18, new TranslationTextComponent("cold_sweat.config.editor.search"));
        searchBox.setHint(new TranslationTextComponent("cold_sweat.config.editor.search").withStyle(TextFormatting.DARK_GRAY));
        searchBox.setValue(search);
        searchBox.setResponder(text ->
        {   search = text;
            filter = null;
            this.updateEntries();
            this.setScroll(Side.LEFT, 0);
        });
        this.addButton(searchBox);

        this.clearFilterButton = this.addButton(new ImageButton(left + width - 20, PAGE_HEADER_Y, 20, 20, 168, 0, 20, TEXTURE, button -> this.setFilter(null)));
        WidgetTooltip.set(clearFilterButton, new TranslationTextComponent("cold_sweat.config.entries.overrides.clear"));

        this.resetOrderButton = this.addButton(new ImageButton(left + width - ADD_BUTTON_WIDTH - 22, HEADER_Y, 20, 20, 48, 0, 20, TEXTURE, button -> this.resetOrder()));
        WidgetTooltip.set(resetOrderButton, new TranslationTextComponent("cold_sweat.config.entries.order.reset"));

        Button addButton = new Button(left + width - ADD_BUTTON_WIDTH, HEADER_Y, ADD_BUTTON_WIDTH, 20, new TranslationTextComponent("cold_sweat.config.entries.add"), button ->
        {   if (!waiting) this.minecraft.setScreen(this.createEditor(null));
        });
        addButton.active = hasPermission(true);
        if (!addButton.active)
        {   WidgetTooltip.set(addButton, new TranslationTextComponent("cold_sweat.config.require_op"));
        }
        this.addButton(addButton);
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
        this.init(this.minecraft, this.width, this.height);
        this.setScroll(Side.LEFT, 0);
    }

    private void updateEntries()
    {
        this.pressedRow = null;
        this.draggingRow = false;
        new ArrayList<>(this.getElements(Side.LEFT)).forEach(element -> this.removeElement(element.id()));

        if (error != null)
        {   this.addMessage("error", new TranslationTextComponent("cold_sweat.config.entries.error", error).withStyle(TextFormatting.RED));
        }
        if (rows.isEmpty())
        {   this.addMessage("empty", new TranslationTextComponent("cold_sweat.config.entries.empty"));
        }
        String query = search.toLowerCase(Locale.ROOT).trim();
        List<Row<T, E>> results = rows.stream().filter(row -> row.searchText().contains(query)).collect(Collectors.toList());
        Row<T, E> filterRow = rows.stream().filter(row -> row.entry() == filter).findFirst().orElse(null);
        if (filterRow != null)
        {   // The entry that is used comes first
            results = rows.stream().filter(row -> row == filterRow || filterRow.overrides().stream().anyMatch(override -> override.by() == row.entry().loaded().orElse(null))).collect(Collectors.toList());
        }
        this.header = filterRow != null ? new TranslationTextComponent("cold_sweat.config.entries.overrides.title", filterRow.name()) : title;
        clearFilterButton.visible = filterRow != null;
        resetOrderButton.active = registry.isReordered() && hasPermission(true);
        if (results.isEmpty() && !rows.isEmpty())
        {   this.addMessage("no_results", new TranslationTextComponent("cold_sweat.config.entries.no_results"));
        }
        results.forEach(this::addRow);
    }

    private void addMessage(String id, ITextComponent message)
    {
        List<IReorderingProcessor> lines = font.split(message, this.getColumnWidth());
        this.addElement(id, Side.LEFT, lines.size() * 10 + 8, (graphics, x, y, width, height, mouseX, mouseY, partialTick) ->
        {
            for (int i = 0; i < lines.size(); i++)
            {   graphics.drawCenteredString(font, lines.get(i), x + width / 2, y + 4 + i * 10, 0xFFFFFF);
            }
        });
    }

    private void addRow(Row<T, E> row)
    {
        ConfigEntry<T> entry = row.entry();
        List<Widget> buttons = new ArrayList<>();
        if (hasPermission(true))
        {
            boolean isDatapack = entry.data().source() == Source.DATAPACK;
            if (entry.canEdit())
            {
                buttons.add(this.createButton(168, isDatapack ? "disable" : "delete", () -> this.remove(row)));
                if (isDatapack && entry.state() == State.EDITED)
                {   buttons.add(this.createButton(48, "reset", () -> this.sendEdit(new EditConfigEntryMessage(Action.RESET, entry))));
                }
                buttons.add(this.createButton(148, "edit", () -> this.minecraft.setScreen(this.createEditor(entry))));
            }
            else if (isDatapack && entry.state() == State.DISABLED)
            {   buttons.add(this.createButton(188, "enable", () -> this.sendEdit(new EditConfigEntryMessage(Action.ENABLE, entry))));
            }
        }
        int rowWidth = this.getColumnWidth() - 22 * buttons.size() - 3;
        ConfigSummary.Wrapped summary = row.summary().wrap(font, rowWidth - ROW_TEXT_X - 4);
        int height = ROW_HEIGHT + (summary.lines() - 1) * ConfigSummary.LINE_HEIGHT;
        buttons.forEach(button -> button.y = (height - 2 - button.getHeight()) / 2);
        RowWidget rowWidget = new RowWidget(row, summary, height - 2);
        // The row's background is drawn behind the buttons
        List<Widget> widgets = new ArrayList<>(Arrays.asList(rowWidget));
        widgets.addAll(buttons);
        this.addElement("entry", Side.LEFT, height, true, widgets).onResize(width ->
        {
            for (int i = 0; i < buttons.size(); i++)
            {   buttons.get(i).x = width - 22 * (i + 1) - 1;
            }
            rowWidget.setWidth(width - 22 * buttons.size() - 3);
            rowWidget.panelWidth = width;
        });
    }

    private ImageButton createButton(int textureX, String name, Runnable onPress)
    {
        ITextComponent label = new TranslationTextComponent("cold_sweat.config.entries." + name);
        ImageButton button = new ImageButton(0, 3, 20, 20, textureX, 0, 20, TEXTURE, 256, 256, btn ->
        {   if (!waiting) onPress.run();
        }, label);
        WidgetTooltip.set(button, label);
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
        }, new TranslationTextComponent("cold_sweat.config.entries.delete.confirm"), new TranslationTextComponent("cold_sweat.config.entries.delete.warning", row.name())));
    }

    private void resetOrder()
    {
        if (waiting) return;
        this.minecraft.setScreen(new ConfirmScreen(confirmed ->
        {   this.minecraft.setScreen(this);
            if (confirmed) this.sendEdit(EditConfigEntryMessage.resetOrder(registry));
        }, new TranslationTextComponent("cold_sweat.config.entries.order.reset.confirm"), new TranslationTextComponent("cold_sweat.config.entries.order.reset.warning")));
    }

    // Rows can only be moved while all of them are shown
    private boolean canReorder()
    {   return !waiting && filter == null && search.trim().isEmpty() && rows.size() > 1 && hasPermission(true);
    }

    @Override
    public void render(MatrixStack poseStack, int mouseX, int mouseY, float partialTicks)
    {
        GuiGraphics graphics = new GuiGraphics(poseStack);
        if (draggingRow) this.dragRow(mouseY);
        super.render(poseStack, mouseX, mouseY, partialTicks);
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
        List<Row<T, E>> order = this.getElements(Side.LEFT).stream().filter(AbstractConfigListPage::isRow).map(element -> ((RowWidget) element.widgets().get(0)).row).collect(Collectors.toList());
        if (order.equals(rows)) return;
        this.rows.clear();
        this.rows.addAll(order);
        int next = order.indexOf(row) + 1;
        this.sendEdit(EditConfigEntryMessage.move(row.entry(), next < order.size() ? order.get(next).entry() : null));
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY)
    {
        if (pressedRow == null || button != 0) return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        if (!draggingRow && Math.abs(mouseY - pressedY) >= DRAG_THRESHOLD && this.canReorder())
        {   this.draggingRow = true;
            this.dragScroll = 0;
            this.lastDragTime = Util.getMillis();
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button)
    {
        RowWidget pressed = pressedRow;
        if (pressed != null && button == 0)
        {
            boolean dragged = draggingRow;
            this.pressedRow = null;
            this.draggingRow = false;
            this.setFocused(null);
            if (dragged) this.dropRow(pressed.row);
            // Rows are clicked once the mouse is released, in case they are dragged
            else if (pressed.isMouseOver(mouseX, mouseY) && this.isInView(mouseY))
            {   pressed.playDownSound(this.minecraft.getSoundManager());
                pressed.onPress();
            }
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /**
     * Sends a change to the server, which responds with the new entries
     */
    public void sendEdit(EditConfigEntryMessage message)
    {
        // Reloading the configs would discard unsaved settings from other tabs
        ConfigScreen.saveConfig();
        ColdSweatPacketHandler.INSTANCE.sendToServer(message);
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
        int hash = entry.hash(RegistryHelper.getDynamicRegistries());
        Predicate<ConfigEntry<T>> sameId = other -> other.data().sourceId().equals(entry.data().sourceId());
        List<ConfigEntry<T>> sameSource = registry.entries().stream().filter(other -> other.data().source() == entry.data().source()).collect(Collectors.toList());
        List<ConfigEntry<T>> unchanged = sameSource.stream().filter(other -> other.hash(RegistryHelper.getDynamicRegistries()) == hash).collect(Collectors.toList());
        return Stream.of(unchanged.stream().filter(sameId), unchanged.stream(), sameSource.stream().filter(sameId)).flatMap(entries -> entries).findFirst().orElse(null);
    }

    private Row<T, E> createRow(ConfigEntry<T> entry)
    {
        T data = entry.data();
        Registry<E> elementRegistry = registry.elementRegistry();
        List<ITextComponent> names = new ArrayList<>();
        registry.<E>getElements(data).forEach(element -> names.add(renderer.getName(element, elementRegistry)),
                                              element -> names.add(new StringTextComponent("!").append(renderer.getName(element, elementRegistry))));
        NegatableList<RegistryKey<E>> missing = registry.<E>getIds(data).missing();
        List<ITextComponent> missingNames = new ArrayList<>();
        missing.forEach(key -> missingNames.add(renderer.getMissingName(key)),
                        key -> missingNames.add(new StringTextComponent("!").withStyle(TextFormatting.GOLD).append(renderer.getMissingName(key))));

        List<ITextComponent> tooltip = new ArrayList<>();
        for (List<ITextComponent> list : Arrays.asList(names, missingNames))
        {
            tooltip.addAll(list.subList(0, Math.min(list.size(), 8)));
            if (list.size() > 8)
            {   tooltip.add(new StringTextComponent("..."));
            }
        }
        names.addAll(missingNames);
        ITextComponent name = names.isEmpty() ? new TranslationTextComponent("cold_sweat.config.editor.unknown")
                       : names.size() == 1 ? names.get(0)
                       : new TranslationTextComponent("cold_sweat.config.entries.more", names.get(0), names.size() - 1);

        tooltip.addAll(this.getTooltip(data));
        List<EntryOverride<T, E>> overrides = entry.loaded().map(this::getOverrides).orElse(Arrays.asList());
        Map<E, OverrideType> overridden = new LinkedHashMap<>();
        overrides.forEach(override -> overridden.merge(override.element(), override.type(), (a, b) -> a.compareTo(b) < 0 ? a : b));
        for (OverrideType type : OverrideType.values())
        {   this.addOverrideWarning(tooltip, overridden, type);
        }
        if (!overrides.isEmpty())
        {   tooltip.add(new TranslationTextComponent("cold_sweat.config.entries.overrides.show").withStyle(TextFormatting.GRAY));
        }
        tooltip.add(new TranslationTextComponent("cold_sweat.config.entries.source." + data.source().getSerializedName(), data.sourceId()).withStyle(TextFormatting.GRAY));
        if (entry.state() == State.LOCKED)
        {   tooltip.add(new TranslationTextComponent("cold_sweat.config.entries.source.locked").withStyle(TextFormatting.RED));
        }
        if (!hasPermission(true))
        {   tooltip.add(new TranslationTextComponent("cold_sweat.config.require_op").withStyle(TextFormatting.RED));
        }
        List<E> icons = RegistryHelper.mapTaggableList(registry.<E>getElements(data)).stream().filter(Objects::nonNull).collect(Collectors.toList());
        // Includes the items or blocks in each tag
        String searchText = Stream.concat(names.stream().map(ITextComponent::getString),
                                          icons.stream().map(icon -> renderer.getName(icon).getString() + "\n" + elementRegistry.getKey(icon)))
                                  .collect(Collectors.joining("\n")).toLowerCase(Locale.ROOT);
        return new Row<>(entry, name, this.getSummary(data), icons, missing.requirements(), overrides, searchText, tooltip.stream().reduce((a, b) -> a.copy().append("\n").append(b)).get());
    }

    private void addOverrideWarning(List<ITextComponent> tooltip, Map<E, OverrideType> overridden, OverrideType type)
    {
        List<String> names = overridden.keySet().stream().filter(element -> overridden.get(element) == type)
                                       .map(element -> renderer.getName(Either.right(element), registry.elementRegistry()).getString()).collect(Collectors.toList());
        if (names.isEmpty()) return;
        ITextComponent name = new StringTextComponent(String.join(", ", names.subList(0, Math.min(names.size(), 3))));
        if (names.size() > 3)
        {   name = new TranslationTextComponent("cold_sweat.config.entries.more", name, names.size() - 3);
        }
        String key = type.name().toLowerCase(Locale.ROOT) + (names.size() == 1 ? ".single" : ".multiple");
        tooltip.add(new TranslationTextComponent("cold_sweat.config.entries.overridden." + key, name).withStyle(TextFormatting.YELLOW));
    }

    private static class Row<T extends ConfigData, E>
    {
        private final ConfigEntry<T> entry;
        private final ITextComponent name;
        private final ConfigSummary summary;
        private final List<E> icons;
        private final List<RegistryKey<E>> missingIcons;
        private final List<EntryOverride<T, E>> overrides;
        private final String searchText;
        private final ITextComponent tooltip;

        Row(ConfigEntry<T> entry, ITextComponent name, ConfigSummary summary, List<E> icons, List<RegistryKey<E>> missingIcons, List<EntryOverride<T, E>> overrides, String searchText, ITextComponent tooltip)
        {   this.entry = entry;
            this.name = name;
            this.summary = summary;
            this.icons = icons;
            this.missingIcons = missingIcons;
            this.overrides = overrides;
            this.searchText = searchText;
            this.tooltip = tooltip;
        }

        public ConfigEntry<T> entry()
        {   return entry;
        }
        public ITextComponent name()
        {   return name;
        }
        public ConfigSummary summary()
        {   return summary;
        }
        public List<E> icons()
        {   return icons;
        }
        public List<RegistryKey<E>> missingIcons()
        {   return missingIcons;
        }
        public List<EntryOverride<T, E>> overrides()
        {   return overrides;
        }
        public String searchText()
        {   return searchText;
        }
        public ITextComponent tooltip()
        {   return tooltip;
        }
    }

    /**
     * @param element The item or block that is affected
     * @param by The entry that is used instead
     */
    public static class EntryOverride<T extends ConfigData, E>
    {
        private final E element;
        private final T by;
        private final OverrideType type;

        public EntryOverride(E element, T by, OverrideType type)
        {   this.element = element;
            this.by = by;
            this.type = type;
        }

        public E element()
        {   return element;
        }
        public T by()
        {   return by;
        }
        public OverrideType type()
        {   return type;
        }
    }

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
        public void onPress()
        {   setFilter(row.entry);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button)
        {
            boolean isOver = mouseX >= this.x && mouseX < this.x + this.width && mouseY >= this.y && mouseY < this.y + this.height;
            if (button != 0 || !isOver || !this.active && !canReorder()) return false;
            pressedRow = this;
            pressedY = mouseY;
            return true;
        }

        @Override
        public void renderButton(MatrixStack poseStack, int mouseX, int mouseY, float partialTick)
        {
            GuiGraphics graphics = new GuiGraphics(poseStack);
            // Skip rows that are scrolled out of view
            if (this.y + this.height < getViewTop() || this.y > getViewBottom()) return;
            State state = row.entry.state();
            boolean disabled = state == State.DISABLED || state == State.LOCKED;

            boolean highlighted = draggingRow ? this == pressedRow : this.active && this.isHovered();
            graphics.setColor(1, 1, 1, disabled ? 0.5f : 1);
            ConfigPanel.render(graphics, highlighted ? ConfigPanel.Background.HOVERED_PANEL : ConfigPanel.Background.PANEL, this.x, this.y, panelWidth, this.height);
            graphics.setColor(1, 1, 1, 1);
            int iconY = this.y + (this.height - 16) / 2;
            renderer.render(graphics, row.icons, row.missingIcons, this.x + 5, iconY);
            if (disabled)
            {   graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 200);
                graphics.fill(this.x + 5, iconY, this.x + 21, iconY + 16, 0xA0202020);
                graphics.pose().popPose();
            }
            if (!row.overrides.isEmpty())
            {   graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 200);
                graphics.drawString(font, "!", this.x + 21 - font.width("!"), iconY + 9, 0xFFFF55);
                graphics.pose().popPose();
            }

            IFormattableTextComponent name = row.name.copy();
            if (disabled)
            {   name = new StringTextComponent("").append(name.withStyle(TextFormatting.STRIKETHROUGH)).append(" ").append(new TranslationTextComponent("cold_sweat.config.entries.state.disabled"));
            }
            else if (state == State.EDITED)
            {   name.append(" ").append(new TranslationTextComponent("cold_sweat.config.entries.state.edited").withStyle(TextFormatting.YELLOW));
            }
            drawText(graphics, name, this.x + ROW_TEXT_X, this.y + 4, this.width - ROW_TEXT_X - 4, disabled ? 0x808080 : 0xFFFFFF);
            summary.render(graphics, font, this.x + ROW_TEXT_X, this.y + 14, disabled);

            // Widget tooltips are too narrow for long IDs
            if (this.isHovered && !draggingRow)
            {   ITextComponent tooltip = !canReorder() ? row.tooltip
                                  : row.tooltip.copy().append("\n").append(new TranslationTextComponent("cold_sweat.config.entries.order.drag").withStyle(TextFormatting.GRAY));
                WidgetTooltip.setForNextRenderPass(font.split(tooltip, Math.min(TOOLTIP_WIDTH, AbstractConfigListPage.this.width - 20)));
            }
        }
    }
}
