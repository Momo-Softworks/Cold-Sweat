package com.momosoftworks.coldsweat.client.gui.config.editor;

import java.util.Arrays;
import net.minecraftforge.registries.IForgeRegistryEntry;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.util.text.StringTextComponent;
import com.momosoftworks.coldsweat.client.gui.config.ConfigTextBox;
import com.mojang.blaze3d.matrix.MatrixStack;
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
import com.momosoftworks.coldsweat.client.gui.util.ImageButton;
import net.minecraft.client.gui.widget.button.Button;
import net.minecraft.client.gui.widget.Widget;
import com.momosoftworks.coldsweat.client.gui.util.WidgetTooltip;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.LanguageMap;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.ITextProperties;
import net.minecraft.util.text.IFormattableTextComponent;
import net.minecraft.util.IReorderingProcessor;
import net.minecraft.util.registry.Registry;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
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

    private final RegistryHolder<T> registry;
    protected final ConfigElementRenderer<E> renderer;
    private final List<Row<T, E>> rows = new ArrayList<>();
    // Whether the server hasn't responded to an edit yet
    private boolean waiting = false;
    @Nullable
    private String error = null;
    private String search = "";

    public AbstractConfigListPage(Screen parentScreen, ITextComponent title, RegistryHolder<T> registry, ConfigElementRenderer<E> renderer)
    {
        super(parentScreen, title);
        this.registry = registry;
        this.renderer = renderer;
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
     * Converts a temperature to the given units. Only converted temperatures are rounded.
     * @param absolute See {@link Temperature#convert}
     */
    protected static String formatTemp(double temp, Temperature.Units from, Temperature.Units to, boolean absolute)
    {   return AbstractElementConfigPage.formatNumber(from == to ? temp : Math.round(Temperature.convert(temp, from, to, absolute) * 100) / 100.0);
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
        this.addRenderableOnly((poseStack, mouseX, mouseY, partialTick) -> new GuiGraphics(poseStack).drawString(font, this.title, this.getColumnX(Side.LEFT), PAGE_NAME_Y, 0xFFFFFF));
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
        ConfigTextBox searchBox = new ConfigTextBox(font, left + 1, HEADER_Y + 1, width - ADD_BUTTON_WIDTH - 5, 18, new TranslationTextComponent("cold_sweat.config.editor.search"));
        searchBox.setHint(new TranslationTextComponent("cold_sweat.config.editor.search").withStyle(TextFormatting.DARK_GRAY));
        searchBox.setValue(search);
        searchBox.setResponder(text ->
        {   search = text;
            this.updateEntries();
            this.setScroll(Side.LEFT, 0);
        });
        this.addButton(searchBox);

        Button addButton = new Button(left + width - ADD_BUTTON_WIDTH, HEADER_Y, ADD_BUTTON_WIDTH, 20, new TranslationTextComponent("cold_sweat.config.entries.add"), button ->
        {   if (!waiting) this.minecraft.setScreen(this.createEditor(null));
        });
        addButton.active = hasPermission(true);
        if (!addButton.active)
        {   WidgetTooltip.set(addButton, new TranslationTextComponent("cold_sweat.config.require_op"));
        }
        this.addButton(addButton);
    }

    private void updateEntries()
    {
        new ArrayList<>(this.getElements(Side.LEFT)).forEach(element -> this.removeElement(element.id()));

        if (error != null)
        {   this.addMessage("error", new TranslationTextComponent("cold_sweat.config.entries.error", error).withStyle(TextFormatting.RED));
        }
        if (rows.isEmpty())
        {   this.addMessage("empty", new TranslationTextComponent("cold_sweat.config.entries.empty"));
        }
        String query = search.toLowerCase(Locale.ROOT).trim();
        List<Row<T, E>> results = rows.stream().filter(row -> row.searchText().contains(query)).collect(Collectors.toList());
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
        Runnable remove = () -> this.sendEdit(new EditConfigEntryMessage(Action.REMOVE, row.entry()));
        if (row.entry().data().source() == Source.DATAPACK)
        {   remove.run();
            return;
        }
        this.minecraft.setScreen(new ConfirmScreen(confirmed ->
        {   this.minecraft.setScreen(this);
            if (confirmed) remove.run();
        }, new TranslationTextComponent("cold_sweat.config.entries.delete.confirm"), new TranslationTextComponent("cold_sweat.config.entries.delete.warning", row.name())));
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
     * @param error The reason that an edit failed, if it did
     */
    public void onEntriesReceived(@Nullable String error)
    {
        this.waiting = false;
        this.error = error;
        if (this.minecraft.player != null) this.updateRows();
    }

    private void updateRows()
    {
        this.rows.clear();
        registry.entries().stream()
                // User-defined TOML entries keep the order of the config
                .sorted(Comparator.<ConfigEntry<T>, Source>comparing(entry -> entry.data().source())
                                  .thenComparing(entry -> entry.data().source() == Source.JSON || entry.data().source() == Source.DATAPACK ? entry.data().sourceId() : ""))
                .forEach(entry -> rows.add(this.createRow(entry)));
        this.updateEntries();
    }

    private Row<T, E> createRow(ConfigEntry<T> entry)
    {
        T data = entry.data();
        Registry<E> elementRegistry = registry.elementRegistry();
        List<ITextComponent> names = new ArrayList<>();
        registry.<E>getElements(data).forEach(element -> names.add(renderer.getName(element, elementRegistry)),
                                              element -> names.add(new StringTextComponent("!").append(renderer.getName(element, elementRegistry))));
        ITextComponent name = names.isEmpty() ? new TranslationTextComponent("cold_sweat.config.editor.unknown")
                       : names.size() == 1 ? names.get(0)
                       : new TranslationTextComponent("cold_sweat.config.entries.more", names.get(0), names.size() - 1);

        List<ITextComponent> tooltip = new ArrayList<>(names.subList(0, Math.min(names.size(), 8)));
        if (names.size() > 8)
        {   tooltip.add(new StringTextComponent("..."));
        }
        tooltip.addAll(this.getTooltip(data));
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
        return new Row<>(entry, name, this.getSummary(data), icons, searchText, tooltip.stream().reduce((a, b) -> a.copy().append("\n").append(b)).get());
    }

    private static class Row<T extends ConfigData, E>
    {
        private final ConfigEntry<T> entry;
        private final ITextComponent name;
        private final ConfigSummary summary;
        private final List<E> icons;
        private final String searchText;
        private final ITextComponent tooltip;

        Row(ConfigEntry<T> entry, ITextComponent name, ConfigSummary summary, List<E> icons, String searchText, ITextComponent tooltip)
        {   this.entry = entry;
            this.name = name;
            this.summary = summary;
            this.icons = icons;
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
        public String searchText()
        {   return searchText;
        }
        public ITextComponent tooltip()
        {   return tooltip;
        }
    }

    private class RowWidget extends Widget
    {
        private final Row<T, E> row;
        private final ConfigSummary.Wrapped summary;
        private int panelWidth = 0;

        RowWidget(Row<T, E> row, ConfigSummary.Wrapped summary, int height)
        {
            super(0, 0, 0, height, row.name);
            this.row = row;
            this.summary = summary;
            this.active = false;
        }

        @Override
        public void renderButton(MatrixStack poseStack, int mouseX, int mouseY, float partialTick)
        {
            GuiGraphics graphics = new GuiGraphics(poseStack);
            // Skip rows that are scrolled out of view
            if (this.y + this.height < getViewTop() || this.y > getViewBottom()) return;
            State state = row.entry.state();
            boolean disabled = state == State.DISABLED || state == State.LOCKED;

            graphics.setColor(1, 1, 1, disabled ? 0.5f : 1);
            ConfigPanel.render(graphics, this.x, this.y, panelWidth, this.height);
            graphics.setColor(1, 1, 1, 1);
            int iconY = this.y + (this.height - 16) / 2;
            renderer.render(graphics, row.icons, this.x + 5, iconY);
            if (disabled)
            {   graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 200);
                graphics.fill(this.x + 5, iconY, this.x + 21, iconY + 16, 0xA0202020);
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
            if (this.isHovered)
            {   WidgetTooltip.setForNextRenderPass(font.split(row.tooltip, Math.min(TOOLTIP_WIDTH, AbstractConfigListPage.this.width - 20)));
            }
        }
    }
}
