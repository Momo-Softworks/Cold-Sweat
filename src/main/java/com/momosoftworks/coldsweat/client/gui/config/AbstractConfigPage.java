package com.momosoftworks.coldsweat.client.gui.config;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.server.permissions.Permissions;
import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.input.MouseButtonEvent;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.*;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

@EventBusSubscriber(Dist.CLIENT)
public abstract class AbstractConfigPage extends Screen
{
    // Count how many ticks the mouse has been still for
    static int MOUSE_STILL_TIMER = 0;
    static int TOOLTIP_DELAY = 5;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Pre event)
    {   MOUSE_STILL_TIMER++;
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY)
    {   MOUSE_STILL_TIMER = 0;
        super.mouseMoved(mouseX, mouseY);
    }

    private static final int COLUMN_WIDTH = 172;
    private static final int TWO_COLUMNS_WIDTH = 427;
    private static final int FULL_WIDTH = 304;
    private static final int STACKED_SECTION_GAP = 32;
    private static final int SCROLL_SPEED = 12;
    private static final int TAB_SPACING = 2;
    protected static final int EXPAND_BUTTON_WIDTH = 14;
    private static final int TAB_Y = 4;
    // Top of the row below the tabs, which holds the page title and page buttons
    protected static final int PAGE_HEADER_Y = TAB_Y + ConfigTabButton.HEIGHT + 8;
    private static final int TABS_UNDERLINE_LENGTH = 128;
    private static final int TITLE_Y = ConfigScreen.TITLE_Y;
    private static final int BOTTOM_BUTTON_Y_OFFSET = ConfigScreen.BOTTOM_BUTTON_Y_OFFSET;
    private static final int BOTTOM_BUTTON_WIDTH = ConfigScreen.BOTTOM_BUTTON_WIDTH;

    private static final String GUI_TEXTURE_PATH = "config/";

    public static final Identifier CLIENTSIDE_ICON_TEXTURE = Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "textures/gui/sprites/config/clientside_icon.png");
    public static final Identifier DIVIDER_TEXTURE = Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "textures/gui/sprites/config/divider.png");

    public static final WidgetSprites CONFIG_BUTTON_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "config_button"),
                                                                                Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "config_button_disabled"),
                                                                                Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "config_button_focus"));

    public static final WidgetSprites DIRECTION_RIGHT_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_right"),
                                                                                  Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_right_disabled"),
                                                                                  Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_right_focus"));

    public static final WidgetSprites DIRECTION_LEFT_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_left"),
                                                                                 Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_left_disabled"),
                                                                                 Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_left_focus"));

    public static final WidgetSprites DIRECTION_UP_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_up"),
                                                                               Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_up_disabled"),
                                                                               Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_up_focus"));

    public static final WidgetSprites DIRECTION_DOWN_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_down"),
                                                                                 Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_down_disabled"),
                                                                                 Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_down_focus"));

    public static final WidgetSprites DIRECTION_RESET_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_reset"),
                                                                                  Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_reset_disabled"),
                                                                                  Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_reset_focus"));

    public static final WidgetSprites DIRECTION_RESET_SMALL_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_reset_small"),
                                                                                        Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_reset_small_disabled"),
                                                                                        Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_reset_small_focus"));

    public static final WidgetSprites DIRECTION_VISIBILITY_ON_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_visibility_on"),
                                                                                          Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_visibility_on_disabled"),
                                                                                          Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_visibility_on_focus"));

    public static final WidgetSprites DIRECTION_VISIBILITY_OFF_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_visibility_off"),
                                                                                           Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_visibility_off_disabled"),
                                                                                           Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "direction_panel_visibility_off_focus"));

    public static final WidgetSprites NEXT_PAGE_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "next_page"),
                                                                            Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "next_page_disabled"),
                                                                            Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "next_page_focus"));

    public static final WidgetSprites PREV_PAGE_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "prev_page"),
                                                                            Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "prev_page_disabled"),
                                                                            Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "prev_page_focus"));

    public static final WidgetSprites EDIT_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "edit"),
                                                                       Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "edit_disabled"),
                                                                       Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "edit_focus"));

    public static final WidgetSprites DELETE_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "delete"),
                                                                         Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "delete_disabled"),
                                                                         Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "delete_focus"));

    public static final WidgetSprites ENABLE_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "enable"),
                                                                         Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "enable_disabled"),
                                                                         Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "enable_focus"));

    public static final WidgetSprites EXPAND_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "expand"),
                                                                         Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "expand_disabled"),
                                                                         Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "expand_focus"));

    public static final WidgetSprites SLIDER_BAR_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "slider_bar"),
                                                                             Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "slider_bar_focus"));

    public static final WidgetSprites SLIDER_HEAD_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "slider_head"),
                                                                              Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, GUI_TEXTURE_PATH + "slider_head_focus"));

    private final Screen parentScreen;

    private final Map<Side, List<ConfigGuiElement>> elements = new EnumMap<>(Side.class);
    private final Map<Side, Integer> scroll = new EnumMap<>(Side.class);
    @Nullable
    private Side draggedScrollbar = null;
    private double scrollbarGrabOffset = 0;
    private int pageButtonRight = 0;
    private final List<ImageButton> pageButtons = new ArrayList<>();
    protected Button bottomButton;

    public AbstractConfigPage(Screen parentScreen)
    {   this(parentScreen, Component.translatable("cold_sweat.config.title"));
    }

    public AbstractConfigPage(Screen parentScreen, Component title)
    {
        super(title);
        this.parentScreen = parentScreen;
        for (Side side : Side.values())
        {   elements.put(side, new ArrayList<>());
            scroll.put(side, 0);
        }
    }

    /**
     * @return The title of the left section. May be null (blank).
     */
    @Nullable
    public abstract Component leftSectionTitle();

    /**
     * @return The title of the right section. May be null (blank).
     */
    @Nullable
    public abstract Component rightSectionTitle();

    /**
     * @return Whether the tab bar and page buttons are displayed
     */
    public boolean showNavigation()
    {   return true;
    }

    /**
     * @return Whether to show the buttons that switch between the tab's pages
     */
    protected boolean showPageButtons()
    {   return this.showNavigation() && ConfigScreen.getSelectedTab().getPageCount() > 1;
    }

    protected Component getBottomButtonText()
    {   return CommonComponents.GUI_DONE;
    }

    protected void onDonePressed()
    {   this.onClose();
    }

    // Sections are only displayed if they have elements
    protected boolean hasSection(Side side)
    {   return !this.elements.get(side).isEmpty();
    }

    protected boolean hasBothSections()
    {   return this.hasSection(Side.LEFT) && this.hasSection(Side.RIGHT);
    }

    // Whether the right section is displayed below the left
    protected boolean isStacked()
    {   return this.hasBothSections() && this.width < COLUMN_WIDTH * 2 + 40;
    }

    protected boolean isFullWidth()
    {   return !this.hasBothSections() || this.isStacked();
    }

    protected int getColumnWidth()
    {
        if (this.isFullWidth()) return Math.min(FULL_WIDTH, this.width - 60);
        // Columns get wider if the gap is smaller
        int minGap = this.hasSectionTitles() ? 40 : 16;
        return Math.min((TWO_COLUMNS_WIDTH - this.getColumnGap()) / 2, (this.width - this.getLeftMargin() - 14 - minGap) / 2);
    }

    private boolean hasSectionTitles()
    {   return this.leftSectionTitle() != null || this.rightSectionTitle() != null;
    }

    // Titled sections need room for their section markers
    private int getLeftMargin()
    {   return this.hasSectionTitles() ? 28 : 10;
    }

    protected int getColumnX(Side side)
    {
        // Titled sections are shifted to make room for their section markers
        int titleOffset = this.hasSectionTitles() ? 14 : 0;
        int columnsX = this.width / 2 - TWO_COLUMNS_WIDTH / 2 + titleOffset;
        return this.isFullWidth() ? (this.width - this.getColumnWidth()) / 2
             : side == Side.LEFT ? Math.max(this.getLeftMargin(), columnsX)
             : Math.min(this.width - this.getColumnWidth() - 14, columnsX + this.getColumnWidth() + this.getColumnGap());
    }

    /**
     * @return The space between the two columns. The columns fill the remaining width.
     */
    protected int getColumnGap()
    {   return 83;
    }

    protected int getSectionTop()
    {
        // Make room for the page buttons
        boolean hasPageButtons = this.showNavigation() && ConfigScreen.getSelectedTab().getPageCount() > 1;
        return hasPageButtons ? Math.max(this.height / 4, PAGE_HEADER_Y + 50) : this.height / 4;
    }

    /**
     * @return Whether elements are vertically centered in the space between the title and the bottom button
     */
    protected boolean isVerticallyCentered()
    {   return false;
    }

    // Unscrolled bounds of the side's elements
    protected int getContentTop(Side side)
    {
        int stackedGap = this.rightSectionTitle() != null ? STACKED_SECTION_GAP : 8;
        if (side == Side.RIGHT && this.isStacked()) return this.getContentBottom(Side.LEFT) + stackedGap;

        int top = this.getSectionTop() - 8;
        if (!this.isVerticallyCentered()) return top;
        int height = this.isStacked() ? this.getContentHeight(Side.LEFT) + stackedGap + this.getContentHeight(Side.RIGHT) : this.getContentHeight(side);
        return top + Math.max(0, (this.getViewBottom() - top - height) / 2);
    }
    protected int getContentBottom(Side side)
    {   return this.getContentTop(side) + this.getContentHeight(side);
    }
    private int getContentHeight(Side side)
    {   return this.elements.get(side).stream().mapToInt(ConfigGuiElement::height).sum();
    }

    // Bounds of the scrollable area
    protected int getViewTop()
    {   return this.getSectionTop() - (this.isStacked() ? 30 : 16);
    }
    protected int getViewBottom()
    {   return this.height - BOTTOM_BUTTON_Y_OFFSET - 6;
    }

    protected boolean isInView(double mouseY)
    {   return mouseY >= this.getViewTop() && mouseY < this.getViewBottom();
    }

    protected static boolean hasPermission(boolean requireOP)
    {
        Player player = Minecraft.getInstance().player;
        return !requireOP || player == null || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
    }

    /**
     * Adds an element to the end of the list on the given side.
     * @param id The internal id of the element. Its widgets can be accessed by this id.
     * @param height The vertical space that the element occupies.
     * @param enabled If false, the tooltip is replaced with the "requires OP" message.
     * @param widgets The element's widgets, positioned relative to the element's top-left corner.
     */
    protected ConfigGuiElement addElement(String id, Side side, int height, boolean enabled, List<AbstractWidget> widgets, Component... tooltip)
    {   return this.addElement(id, side, this.getElements(side).size(), height, enabled, widgets, tooltip);
    }

    /**
     * @param index The position of the element in the given side's list.
     */
    protected ConfigGuiElement addElement(String id, Side side, int index, int height, boolean enabled, List<AbstractWidget> widgets, Component... tooltip)
    {
        List<Component> wrappedTooltip = new ArrayList<>();
        for (Component component : tooltip)
        {   // wrap lines at 300 px
            for (FormattedText line : font.getSplitter().splitLines(component, 300, component.getStyle()))
            {   wrappedTooltip.add(Component.literal(ClientOnlyHelper.getString(line)).withStyle(component.getStyle()));
            }
        }
        ConfigGuiElement element = new ConfigGuiElement(id, side, height, enabled, widgets, wrappedTooltip);
        this.elements.get(side).add(index, element);
        element.widgets().forEach(this::addWidget);
        return element;
    }

    /**
     * Adds a custom-rendered element to the end of the list on the given side.
     */
    protected ConfigGuiElement addElement(String id, Side side, int height, ConfigGuiElement.Renderer renderer, Component... tooltip)
    {
        AbstractWidget widget = new AbstractWidget(0, 0, 0, height, CommonComponents.EMPTY)
        {
            @Override
            protected void extractWidgetRenderState(GuiGraphicsExtractor graphics)
            {
                int mouseX = graphics.mouseX();
                int mouseY = graphics.mouseY();
                float partialTick = graphics.partialTicks();
                renderer.render(graphics, this.getX(), this.getY(), this.width, this.height, mouseX, mouseY, partialTick);
            }

            @Override
            protected void updateWidgetNarration(NarrationElementOutput narration) {}
        };
        widget.active = false;
        return this.addElement(id, side, height, true, List.of(widget), tooltip).onResize(widget::setWidth);
    }

    // Adds an element with an optional clientside indicator
    private ConfigGuiElement addOption(String id, Side side, int height, boolean enabled, boolean clientside, List<AbstractWidget> widgets, Component... tooltip)
    {
        List<AbstractWidget> widgetList = new ArrayList<>(widgets);
        List<Component> tooltipList = new ArrayList<>(Arrays.asList(tooltip));
        if (clientside)
        {   widgetList.add(new ConfigImageWidget(CLIENTSIDE_ICON_TEXTURE, -16, 4, 12, 12, 0, 0));
            tooltipList.add(Component.translatable("cold_sweat.config.clientside_warning").withStyle(ChatFormatting.DARK_GRAY));
        }
        return this.addElement(id, side, height, enabled, widgetList, tooltipList.toArray(Component[]::new));
    }

    protected void removeElement(String id)
    {
        ConfigGuiElement element = this.getElement(id);
        if (element == null) return;
        this.elements.get(element.side()).remove(element);
        for (AbstractWidget widget : element.widgets())
        {
            if (this.getFocused() == widget)
            {   this.setFocused(null);
            }
            this.removeWidget(widget);
        }
    }

    protected void moveElement(Side side, int from, int to)
    {   List<ConfigGuiElement> list = this.elements.get(side);
        list.add(to, list.remove(from));
    }

    @Nullable
    public ConfigGuiElement getElement(String id)
    {   return this.elements.values().stream().flatMap(List::stream).filter(element -> element.id().equals(id)).findFirst().orElse(null);
    }

    public List<ConfigGuiElement> getElements(Side side)
    {   return Collections.unmodifiableList(this.elements.get(side));
    }

    public List<AbstractWidget> getWidgetBatch(String id)
    {   return Objects.requireNonNull(this.getElement(id), () -> "No config element with id " + id).widgets();
    }

    // Stacked sections scroll together
    private Side getScrollSide(Side side)
    {   return this.isStacked() ? Side.LEFT : side;
    }

    private int getMaxScroll(Side side)
    {
        if (this.getScrollSide(side) != side) return 0;
        return Math.max(0, this.getContentBottom(this.isStacked() ? Side.RIGHT : side) - this.getViewBottom());
    }

    protected int getScroll(Side side)
    {   return this.scroll.get(side);
    }

    protected void setScroll(Side side, int amount)
    {   this.scroll.put(side, CSMath.clamp(amount, 0, this.getMaxScroll(side)));
    }

    private void layoutElements()
    {
        for (Side side : Side.values())
        {
            this.setScroll(side, this.scroll.get(side));
            int y = this.getContentTop(side) - this.scroll.get(this.getScrollSide(side));
            for (ConfigGuiElement element : this.elements.get(side))
            {   element.layout(this.getColumnX(side), y, this.getColumnWidth());
                y += element.height();
            }
        }
    }

    /**
     * Adds an empty block to the list on the given side. One unit is the height of a button.
     */
    protected void addEmptySpace(Side side, double height)
    {   this.addElement("", side, (int) (ConfigScreen.OPTION_SIZE * height), true, List.of());
    }

    /**
     * Adds a horizontal line to the list on the given side.
     */
    protected void addDivider(Side side)
    {   this.addElement("", side, 11, (graphics, x, y, width, height, mouseX, mouseY, partialTick) -> graphics.fill(x, y + 3, x + width, y + 4, 0xFF606060));
    }

    /**
     * Adds a label with plain text to the list on the given side.
     * @param id The internal id of the label. This widget can be accessed by this id.
     */
    protected void addLabel(String id, Side side, Component text)
    {   this.addElement(id, side, font.lineHeight + 4, true, List.of(new ConfigLabel(id, text, -6, 0)));
    }

    /**
     * Adds a button to the list on the given side.
     * @param id The internal id of the button. This widget can be accessed by this id.
     * @param dynamicLabel A supplier that returns the label of the button. The label is updated when the button is pressed.
     * @param onClick The action to perform when the button is pressed.
     * @param requireOP Whether the button should be disabled if the player is not OP.
     * @param setsCustomDifficulty Sets Cold Sweat's difficulty to custom when pressed, if true.
     * @param clientside Whether the button is clientside only (renders the clientside icon).
     * @param tooltip The tooltip of the button when hovered.
     */
    protected void addButton(String id, Side side, Supplier<Component> dynamicLabel, Consumer<Button> onClick,
                             boolean requireOP, boolean setsCustomDifficulty, boolean clientside,
                             Component... tooltip)
    {
        Component label = dynamicLabel.get();

        boolean shouldBeActive = hasPermission(requireOP);
        // Make the button
        Button button = new ConfigButton(0, 0, COLUMN_WIDTH, 20, label, button1 ->
        {
            onClick.accept(button1);
            button1.setMessage(dynamicLabel.get());
        })
        {
            @Override
            public boolean setsCustomDifficulty()
            {   return setsCustomDifficulty;
            }
        };
        button.active = shouldBeActive;

        this.addOption(id, side, ConfigScreen.OPTION_SIZE, shouldBeActive, clientside, List.of(button), tooltip)
            // Extend the button if the text is too long
            .onResize(width -> button.setWidth(Math.max(width, font.width(label) + 12)));
    }

    /**
     * Adds an input that accepts decimal numbers to the list on the given side.
     * @param id The internal id of the input. This widget can be accessed by this id.
     * @param label The label text of the input.
     * @param onEdited The action to perform when the input is changed.
     * @param onInit The action to perform when the input is initialized (when the screen is created).
     * @param requireOP Whether the input should be disabled if the player is not OP.
     * @param setsCustomDifficulty Sets Cold Sweat's difficulty to custom when edited, if true.
     * @param clientside Whether the input is clientside only.
     * @param tooltip The tooltip of the input when hovered.
     */
    protected void addDecimalInput(String id, Side side, MutableComponent label, Consumer<Double> onEdited, Consumer<EditBox> onInit,
                                   boolean requireOP, boolean setsCustomDifficulty, boolean clientside,
                                   Component... tooltip)
    {
        boolean shouldBeActive = hasPermission(requireOP);
        // Make the input
        EditBox textBox = new EditBox(this.font, 0, 0, 51, 18, Component.literal(""))
        {
            public void onEdit()
            {
                CSMath.tryCatch(() ->
                {
                    onEdited.accept(Double.parseDouble(this.getValue()));
                    if (setsCustomDifficulty)
                    {   ConfigSettings.DIFFICULTY.set(ConfigSettings.Difficulty.CUSTOM);
                    }
                });
            }

            @Override
            public void insertText(String text)
            {
                super.insertText(text);
                this.onEdit();
            }
            @Override
            public void deleteWords(int i)
            {
                super.deleteWords(i);
                this.onEdit();
            }
            @Override
            public void deleteChars(int i)
            {
                super.deleteChars(i);
                this.onEdit();
            }
        };

        // Disable the input if the player is not OP
        textBox.setEditable(shouldBeActive);

        // Set the initial value
        onInit.accept(textBox);

        // Round the input to 2 decimal places
        textBox.setValue(ConfigScreen.TWO_PLACES.format(Double.parseDouble(textBox.getValue())));

        // Make the label
        ConfigLabel configLabel = new ConfigLabel(id, label.withStyle(Style.EMPTY.withColor(shouldBeActive ? 16777215 : 8421504)), 4, 6);

        this.addOption(id, side, ConfigScreen.OPTION_SIZE, shouldBeActive, clientside, List.of(textBox, configLabel), tooltip).onResize(width ->
        {
            // Shrink the input if the text is too long
            int labelWidth = configLabel.getWidth();
            int labelOffset = labelWidth > width - 62 ? labelWidth - (width - 66) : 0;
            int boxWidth = Math.max(51 - labelOffset, 30);
            textBox.setX(width - 53 + labelOffset);
            if (textBox.getWidth() != boxWidth)
            {   textBox.setWidth(boxWidth);
                // Keep the cursor in view
                textBox.moveCursorTo(textBox.getCursorPosition(), false);
            }
        });
    }

    /**
     * Adds a text input to the list on the given side. The text is red if it is invalid.
     * @param id The internal id of the input. This widget can be accessed by this id.
     * @param label The label text of the input.
     * @param value The initial value of the input.
     * @param inputWidth The width of the text box.
     * @param expandable Whether there is a button that expands the text box. Meant for expressions and other long text.
     * @param onEdited The action to perform when the input is changed. Returns false if the text is invalid.
     * @param tooltip The tooltip of the input when hovered.
     */
    protected void addTextInput(String id, Side side, Component label, String value, int inputWidth, boolean expandable, Predicate<String> onEdited, Component... tooltip)
    {
        ConfigTextBox textBox = this.createTextBox(label, value, inputWidth, onEdited);
        Button expandButton = this.createExpandButton(textBox, 0);
        expandButton.setVisible(expandable);
        ConfigLabel configLabel = new ConfigLabel(id, label, 4, 6);
        this.addOption(id, side, ConfigScreen.OPTION_SIZE, true, false, List.of(textBox, configLabel, expandButton), tooltip).onResize(width ->
        {   textBox.setX(width - inputWidth - (expandable ? EXPAND_BUTTON_WIDTH + 3 : 1));
            expandButton.setX(width - EXPAND_BUTTON_WIDTH);
        });
    }

    /**
     * Creates a button that opens a wider version of the text box
     */
    protected Button createExpandButton(ConfigTextBox textBox, int y)
    {
        return new ImageButton(0, y, EXPAND_BUTTON_WIDTH, 20, EXPAND_SPRITES, button -> this.minecraft.gui.pushScreenLayer(new ExpandedTextScreen(textBox)),
                               Component.translatable("cold_sweat.config.editor.expand"));
    }

    protected ConfigTextBox createTextBox(Component label, String value, int width, Predicate<String> onEdited)
    {
        ConfigTextBox textBox = new ConfigTextBox(this.font, 0, 1, width, 18, label);
        textBox.setValue(value);
        textBox.moveCursorToStart(false);
        textBox.setResponder(text -> textBox.setTextColor(onEdited.test(text) ? EditBox.DEFAULT_TEXT_COLOR : 0xFFFF5555));
        return textBox;
    }

    /**
     * Adds a 4-way direction button panel with a reset button to the list on the given side.
     * @param id The internal id of the panel. This widget can be accessed by this id.
     * @param label The label text of the panel.
     * @param leftRightPressed The action to perform when the left or right button is pressed. 1 for right, -1 for left.
     * @param upDownPressed The action to perform when the up or down button is pressed. -1 for up, 1 for down.
     * @param reset The action to perform when the reset button is pressed.
     * @param requireOP Whether the panel should be disabled if the player is not OP.
     * @param setsCustomDifficulty Sets Cold Sweat's difficulty to custom when edited, if true.
     * @param clientside Whether the panel is clientside only (renders the clientside icon).
     * @param tooltip The tooltip of the panel when hovered.
     */
    protected void addDirectionPanel(String id, Side side, MutableComponent label, Consumer<Integer> leftRightPressed, Consumer<Integer> upDownPressed, Runnable reset, Supplier<Boolean> visible,
                                     boolean requireOP, boolean setsCustomDifficulty, boolean clientside, boolean canHide, Component... tooltip)
    {
        boolean shouldBeActive = hasPermission(requireOP);

        List<AbstractWidget> widgetBatch = new ArrayList<>();

        // Left button
        ImageButton leftButton = new ImageButton(0, 0, 14, 20, DIRECTION_LEFT_SPRITES, button ->
        {
            leftRightPressed.accept(-1);
            if (setsCustomDifficulty)
            {   ConfigSettings.DIFFICULTY.set(ConfigSettings.Difficulty.CUSTOM);
            }
        });
        leftButton.active = shouldBeActive;
        widgetBatch.add(leftButton);

        // Up button
        ImageButton upButton = new ImageButton(14, 0, 20, 10, DIRECTION_UP_SPRITES, button ->
        {
            upDownPressed.accept(-1);
            if (setsCustomDifficulty)
            {   ConfigSettings.DIFFICULTY.set(ConfigSettings.Difficulty.CUSTOM);
            }
        });
        upButton.active = shouldBeActive;
        widgetBatch.add(upButton);

        // Down button
        ImageButton downButton = new ImageButton(14, 10, 20, 10, DIRECTION_DOWN_SPRITES, button ->
        {
            upDownPressed.accept(1);
            if (setsCustomDifficulty)
            {   ConfigSettings.DIFFICULTY.set(ConfigSettings.Difficulty.CUSTOM);
            }
        });
        downButton.active = shouldBeActive;
        widgetBatch.add(downButton);

        // Right button
        ImageButton rightButton = new ImageButton(34, 0, 14, 20, DIRECTION_RIGHT_SPRITES, button ->
        {
            leftRightPressed.accept(1);
            if (setsCustomDifficulty)
            {   ConfigSettings.DIFFICULTY.set(ConfigSettings.Difficulty.CUSTOM);
            }
        });
        rightButton.active = shouldBeActive;
        widgetBatch.add(rightButton);

        // Reset button
        ImageButton resetButton = new ImageButton(52, 0, 20, canHide ? 10 : 20, canHide ? DIRECTION_RESET_SMALL_SPRITES : DIRECTION_RESET_SPRITES, button ->
        {
            reset.run();
            if (setsCustomDifficulty)
            {   ConfigSettings.DIFFICULTY.set(ConfigSettings.Difficulty.CUSTOM);
            }
        });
        resetButton.active = shouldBeActive;
        widgetBatch.add(resetButton);

        // hide button, displayed directly under the reset button if canHide is true
        if (canHide)
        {
            ImageButton hideButton = new ImageButton(52, 10, 20, 10, DIRECTION_VISIBILITY_ON_SPRITES, button ->
            {
                if (setsCustomDifficulty)
                {   ConfigSettings.DIFFICULTY.set(ConfigSettings.Difficulty.CUSTOM);
                }
                setButtonSprites((ImageButton) button, visible.get() ? DIRECTION_VISIBILITY_ON_SPRITES : DIRECTION_VISIBILITY_OFF_SPRITES);
            });
            visible.get();
            setButtonSprites(hideButton, visible.get() ? DIRECTION_VISIBILITY_ON_SPRITES : DIRECTION_VISIBILITY_OFF_SPRITES);
            hideButton.active = shouldBeActive;
            widgetBatch.add(hideButton);
        }

        // Add the option text
        List<AbstractWidget> buttons = List.copyOf(widgetBatch);
        int labelWidth = font.width(label.getString());
        widgetBatch.add(new ConfigLabel(id, label.withStyle(Style.EMPTY.withColor(shouldBeActive ? 16777215 : 8421504)), 2, 8));

        this.addOption(id, side, (int) (ConfigScreen.OPTION_SIZE * 1.05), shouldBeActive, clientside, widgetBatch, tooltip).onResize(width ->
        {
            int buttonX = width - 72 + Math.max(0, labelWidth - (width - 68));
            buttons.forEach(button -> button.setX(button.getX() + buttonX));
        });
    }

    protected void addSliderButton(String id, Side side, Supplier<Component> dynamicLabel, double minVal, double maxVal,
                                   BiConsumer<Double, ConfigSliderButton> onChanged, Consumer<ConfigSliderButton> onInit,
                                   boolean requireOP, boolean clientside,
                                   Component... tooltip)
    {
        Component label = dynamicLabel.get();
        boolean shouldBeActive = hasPermission(requireOP);

        // Make the input
        ConfigSliderButton sliderButton = new ConfigSliderButton(0, 0, COLUMN_WIDTH, 20, label, 0d)
        {
            @Override
            protected void updateMessage()
            {
                this.setMessage(dynamicLabel.get());
                onChanged.accept(CSMath.blend(minVal, maxVal, CSMath.truncate(this.value, 2), 0, 1), this);
            }

            @Override
            protected void applyValue()
            {   this.updateMessage();
            }
        };

        // Disable the input if the player is not OP
        sliderButton.active = shouldBeActive;

        // Set the initial value
        onInit.accept(sliderButton);

        this.addOption(id, side, ConfigScreen.OPTION_SIZE, shouldBeActive, clientside, List.of(sliderButton), tooltip)
            .onResize(width -> sliderButton.setWidth(Math.max(width, font.width(label) + 12)));
    }

    @Override
    protected void init()
    {
        MOUSE_STILL_TIMER = 0;
        this.setDragging(false);
        this.draggedScrollbar = null;
        this.elements.values().forEach(List::clear);
        this.pageButtons.clear();

        this.bottomButton = this.addRenderableWidget(Button.builder(this.getBottomButtonText(), button -> this.onDonePressed())
            .pos(this.width / 2 - BOTTOM_BUTTON_WIDTH / 2, this.height - BOTTOM_BUTTON_Y_OFFSET)
            .size(BOTTOM_BUTTON_WIDTH, 20)
            .build()
        );

        if (!this.showNavigation()) return;

        // Tabs
        ConfigTab currentTab = ConfigScreen.getSelectedTab();
        int spacing = TAB_SPACING * (ConfigScreen.TABS.size() - 1);
        // Collapse labels if there isn't enough room
        boolean showLabels = ConfigScreen.TABS.stream().mapToInt(tab -> ConfigTabButton.getWidth(tab, true)).sum() + spacing <= this.width - 8;
        int tabsWidth = ConfigScreen.TABS.stream().mapToInt(tab -> ConfigTabButton.getWidth(tab, showLabels || tab == currentTab)).sum() + spacing;
        int tabX = (this.width - tabsWidth) / 2;

        // Leading/trailing lines under tabs
        this.addTabLine(tabX - TABS_UNDERLINE_LENGTH, tabX);
        this.addTabLine(tabX + tabsWidth, tabX + tabsWidth + TABS_UNDERLINE_LENGTH);

        // Place tabs
        for (ConfigTab tab : ConfigScreen.TABS)
        {
            if (tab != ConfigScreen.TABS.get(0))
            {   this.addTabLine(tabX - TAB_SPACING, tabX);
            }
            boolean selected = tab == currentTab;
            tabX += this.addRenderableWidget(new ConfigTabButton(tabX, TAB_Y, tab, selected, showLabels || selected, button ->
            {   if (!selected) ConfigScreen.openTab(tab, parentScreen);
            })).getWidth() + TAB_SPACING;
        }

        // Page buttons, at the right edge of the page's content
        this.pageButtonRight = this.getColumnX(Side.LEFT) + this.getColumnWidth();
        ImageButton nextButton = new ImageButton(pageButtonRight - 20, PAGE_HEADER_Y, 20, 20, NEXT_PAGE_SPRITES, button -> this.changePage(1));
        nextButton.active = currentTab.getCurrentPage() < currentTab.getPageCount() - 1;
        ImageButton previousButton = new ImageButton(pageButtonRight - 64, PAGE_HEADER_Y, 20, 20, PREV_PAGE_SPRITES, button -> this.changePage(-1));
        previousButton.active = currentTab.getCurrentPage() > 0;
        pageButtons.add(this.addRenderableWidget(nextButton));
        pageButtons.add(this.addRenderableWidget(previousButton));
    }

    private void addTabLine(int left, int right)
    {   this.renderables.add(graphics -> ConfigTabButton.renderUnderline(graphics, left, right, TAB_Y + ConfigTabButton.HEIGHT));
    }

    private void changePage(int amount)
    {
        ConfigTab tab = ConfigScreen.getSelectedTab();
        tab.setCurrentPage(tab.getCurrentPage() + amount);
        ConfigScreen.openTab(tab, parentScreen);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics)
    {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        // Hide the mouse from widgets that are covered by a dropdown
        DropdownList dropdown = this.getDropdown();
        boolean mouseOverDropdown = dropdown != null && dropdown.isMouseOver(mouseX, mouseY);
        if (mouseOverDropdown) graphics.extractWithoutMouse(() -> super.extractRenderState(graphics));
        else super.extractRenderState(graphics);
        this.layoutElements();
        boolean showPageButtons = this.showPageButtons();
        this.pageButtons.forEach(button -> button.setVisible(showPageButtons));

        if (this.showNavigation())
        {
            // Page Number
            ConfigTab tab = ConfigScreen.getSelectedTab();
            if (showPageButtons)
            {   graphics.centeredText(this.font, (tab.getCurrentPage() + 1) + "/" + tab.getPageCount(), pageButtonRight - 32, PAGE_HEADER_Y + 6, ClientOnlyHelper.legacyTextColor(0xFFFFFF));
            }
        }
        else graphics.centeredText(this.font, this.title, this.width / 2, TITLE_Y, ClientOnlyHelper.legacyTextColor(0xFFFFFF));

        // Hide the mouse from elements that are scrolled out of view
        boolean mouseInView = this.isInView(mouseY) && !mouseOverDropdown;
        int sectionMouseX = mouseInView ? mouseX : -1;
        int sectionMouseY = mouseInView ? mouseY : -1;
        this.renderSection(graphics, sectionMouseX, sectionMouseY, Side.LEFT, this.leftSectionTitle());
        this.renderSection(graphics, sectionMouseX, sectionMouseY, Side.RIGHT, this.rightSectionTitle());

        graphics.enableScissor(0, this.getViewTop(), this.width, this.getViewBottom());
        if (mouseInView) this.renderElements(graphics);
        else graphics.extractWithoutMouse(() -> this.renderElements(graphics));
        graphics.disableScissor();

        if (dropdown != null) dropdown.render(graphics, mouseX, mouseY);

        // Render tooltip
        if (this.isDragging())
        {   MOUSE_STILL_TIMER = 0;
        }
        if (MOUSE_STILL_TIMER < TOOLTIP_DELAY || !mouseInView || dropdown != null && dropdown.isOpen()) return;

        this.elements.values().stream().flatMap(List::stream).filter(element -> element.isMouseOver(mouseX, mouseY)).findFirst().ifPresent(element ->
        {
            List<Component> tooltip = element.enabled()
                                      ? element.tooltip()
                                      : List.of(Component.translatable("cold_sweat.config.require_op").withStyle(ChatFormatting.RED));
            if (!tooltip.isEmpty())
            {   graphics.setTooltipForNextFrame(this.font, tooltip, Optional.empty(), mouseX, mouseY);
            }
        });
    }

    private void renderElements(GuiGraphicsExtractor graphics)
    {
        for (Side side : Side.values())
        {
            for (ConfigGuiElement element : List.copyOf(this.elements.get(side)))
            {   element.widgets().forEach(widget -> widget.extractRenderState(graphics));
            }
        }
    }

    private void renderSection(GuiGraphicsExtractor graphics, int mouseX, int mouseY, Side side, @Nullable Component title)
    {
        if (!this.hasSection(side)) return;
        int columnX = this.getColumnX(side);
        int viewTop = this.getViewTop();
        int viewHeight = this.getViewBottom() - viewTop;
        int contentTop = this.getContentTop(side);
        int stackedScroll = this.isStacked() ? this.scroll.get(Side.LEFT) : 0;

        // Title & section marker
        if (title != null)
        {
            graphics.enableScissor(0, this.isStacked() ? viewTop : 0, this.width, this.getViewBottom());
            graphics.text(this.font, title, columnX - 25, contentTop - 20 - stackedScroll, ClientOnlyHelper.legacyTextColor(0xFFFFFF), true);
            graphics.blit(GuiPipeline.TEXTURED, DIVIDER_TEXTURE, columnX - 23, contentTop - 8 - stackedScroll, 0, 0, 1, this.getContentBottom(side) - contentTop + 8, 1, 112, 1, 112);
            graphics.disableScissor();
        }

        // Scrollbar
        if (this.getMaxScroll(side) > 0)
        {
            int barX = this.getScrollbarX(side);
            int barHeight = this.getScrollbarHeight(side);
            int barY = (int) this.getScrollbarY(side);
            boolean highlighted = this.draggedScrollbar == side || this.draggedScrollbar == null && ConfigScrollbar.isMouseOverHandle(mouseX, mouseY, barX, barY, barHeight);
            ConfigScrollbar.render(graphics, barX, viewTop, viewHeight, barY, barHeight, highlighted);
        }
    }

    private int getScrollbarX(Side side)
    {   return Math.min(this.getColumnX(side) + this.getColumnWidth() + 6, this.width - ConfigScrollbar.WIDTH - 1);
    }

    private double getScrollbarY(Side side)
    {
        int trackHeight = this.getViewBottom() - this.getViewTop() - this.getScrollbarHeight(side);
        return this.getViewTop() + (double) trackHeight * this.scroll.get(side) / this.getMaxScroll(side);
    }

    private int getScrollbarHeight(Side side)
    {
        int viewHeight = this.getViewBottom() - this.getViewTop();
        return ConfigScrollbar.getHandleHeight(16, viewHeight, viewHeight + this.getMaxScroll(side));
    }

    // The dropdown of the focused widget, unless it is scrolled out of view
    @Nullable
    private DropdownList getDropdown()
    {
        if (!(this.getFocused() instanceof AbstractWidget widget) || !this.isInView(widget.getY())) return null;
        return widget instanceof ConfigTextBox textBox ? textBox.getSuggestions()
             : widget instanceof ConfigDropdownButton<?> button ? button.getDropdown()
             : null;
    }

    @Override
    public boolean keyPressed(KeyEvent event)
    {
        // Close dropdowns before the screen
        DropdownList dropdown = this.getDropdown();
        if (event.key() == InputConstants.KEY_ESCAPE && dropdown != null && dropdown.keyPressed(event.key())) return true;
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick)
    {
        DropdownList dropdown = this.getDropdown();
        if (dropdown != null && dropdown.mouseClicked(event.x(), event.y())) return true;
        // Unfocus widgets that weren't clicked
        this.children().forEach(child ->
        {
            if (child instanceof AbstractWidget widget && !widget.isMouseOver(event.x(), event.y()))
            {   widget.setFocused(false);
            }
        });
        if (this.isInView(event.y()))
        {
            for (Side side : Side.values())
            {
                int barX = this.getScrollbarX(side);
                if (event.button() == 0 && this.getMaxScroll(side) > 0 && event.x() >= barX - 1 && event.x() < barX + ConfigScrollbar.WIDTH + 1)
                {   this.draggedScrollbar = side;
                    this.scrollbarGrabOffset = ConfigScrollbar.getGrabOffset(event.y(), this.getScrollbarY(side), this.getScrollbarHeight(side));
                    this.dragScrollbar(event.y());
                    return true;
                }
            }
            boolean clicked = super.mouseClicked(event, doubleClick);
            // The clicked widget may have removed itself
            if (this.getFocused() != null && !this.children().contains(this.getFocused()))
            {   this.setFocused(null);
            }
            return clicked;
        }
        // Only widgets outside the scrollable area can be clicked here
        for (Renderable renderable : List.copyOf(this.renderables))
        {
            if (renderable instanceof GuiEventListener listener && listener.mouseClicked(event, doubleClick))
            {   // The clicked widget may have removed itself
                this.setFocused(this.children().contains(listener) ? listener : null);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY)
    {
        if (this.draggedScrollbar != null)
        {   this.dragScrollbar(event.y());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event)
    {   this.draggedScrollbar = null;
        return super.mouseReleased(event);
    }

    private void dragScrollbar(double mouseY)
    {
        int maxBarY = this.getViewBottom() - this.getScrollbarHeight(this.draggedScrollbar);
        this.setScroll(this.draggedScrollbar, (int) Math.round(CSMath.blend(0, this.getMaxScroll(this.draggedScrollbar), mouseY - scrollbarGrabOffset, this.getViewTop(), maxBarY)));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY)
    {
        DropdownList dropdown = this.getDropdown();
        if (dropdown != null && dropdown.mouseScrolled(mouseX, mouseY, deltaX, deltaY)) return true;
        if (super.mouseScrolled(mouseX, mouseY, deltaX, deltaY)) return true;
        Side side = this.isStacked() || !this.hasSection(Side.RIGHT) ? Side.LEFT
                  : !this.hasSection(Side.LEFT) || mouseX >= this.getColumnX(Side.RIGHT) - Math.min(23, this.getColumnGap() / 2) ? Side.RIGHT
                  : Side.LEFT;
        if (this.getMaxScroll(side) == 0) return false;
        this.setScroll(side, this.scroll.get(side) - (int) Math.round(deltaY * SCROLL_SPEED));
        MOUSE_STILL_TIMER = 0;
        return true;
    }

    @Override
    public void setFocused(@Nullable GuiEventListener listener)
    {
        super.setFocused(listener);
        // Scroll to elements focused with the keyboard
        if (listener instanceof AbstractWidget widget && this.minecraft.getLastInputType().isKeyboard())
        {
            this.elements.forEach((elementSide, list) ->
            {
                Side side = this.getScrollSide(elementSide);
                if (list.stream().noneMatch(element -> element.widgets().contains(widget))) return;
                int overflowTop = this.getViewTop() + 8 - widget.getY();
                int overflowBottom = widget.getY() + widget.getHeight() + 4 - this.getViewBottom();
                if (overflowTop > 0) this.setScroll(side, this.scroll.get(side) - overflowTop);
                else if (overflowBottom > 0) this.setScroll(side, this.scroll.get(side) + overflowBottom);
            });
        }
    }

    public enum Side
    {
        LEFT,
        RIGHT
    }

    public static void setButtonSprites(ImageButton button, WidgetSprites sprites)
    {
        Field spritesField = ObfuscationReflectionHelper.findField(ImageButton.class, "sprites");
        spritesField.setAccessible(true);
        try
        {   spritesField.set(button, sprites);
        }
        catch (Exception ignored) {}
    }

    @Override
    public void onClose()
    {   Minecraft.getInstance().gui.setScreen(this.parentScreen);
        ConfigScreen.saveConfig();
    }

    public MutableComponent getToggleButtonText(MutableComponent text, boolean on)
    {
        return text.append(": ")
                   .append(on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    }

    public <T extends Enum<T> & StringRepresentable> MutableComponent getEnumButtonText(MutableComponent text, T value)
    {
        return text.append(": ")
                   .append(Component.translatable(value.getSerializedName()));
    }

    public <T extends Enum<T>> T getNextCycle(T current)
    {
        T[] values = current.getDeclaringClass().getEnumConstants();
        int index = (current.ordinal() + 1) % values.length;
        return values[index];
    }

    public MutableComponent getSliderPercentageText(MutableComponent message, double value, double offAt)
    {
        return message.append(": ")
                      .append(Double.compare(offAt, value) != 0
                              ? Component.literal((int) (value * 100) + "%")
                              : Component.literal(CommonComponents.OPTION_OFF.getString()));
    }

    public MutableComponent getSliderText(MutableComponent message, int value, int min, int max, int offAt)
    {
        return message.append(": ")
                      .append((value > min || value < max) && value != offAt
                              ? Component.literal(value + "")
                              : Component.literal(CommonComponents.OPTION_OFF.getString()));
    }

    public MutableComponent getSliderText(MutableComponent message, double value, double min, double max, double offAt)
    {
        return message.append(": ")
                .append((value > min || value < max) && Double.compare(value, offAt) != 0
                        ? Component.literal(CSMath.truncate(value, 1) + "")
                        : Component.literal(CommonComponents.OPTION_OFF.getString()));
    }
}
