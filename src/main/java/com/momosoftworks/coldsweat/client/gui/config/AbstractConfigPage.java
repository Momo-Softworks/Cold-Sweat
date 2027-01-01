package com.momosoftworks.coldsweat.client.gui.config;

import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.util.text.StringTextComponent;
import com.mojang.blaze3d.matrix.MatrixStack;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.client.Minecraft;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import com.momosoftworks.coldsweat.client.gui.util.ImageButton;
import net.minecraft.client.gui.widget.Widget;
import net.minecraft.client.gui.widget.button.Button;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.IRenderable;
import net.minecraft.client.gui.IGuiEventListener;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.ITextProperties;
import net.minecraft.util.text.IFormattableTextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.client.gui.DialogTexts;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.Color;
import com.momosoftworks.coldsweat.util.serialization.StringRepresentable;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

@Mod.EventBusSubscriber(Dist.CLIENT)
public abstract class AbstractConfigPage extends Screen
{
    // Count how many ticks the mouse has been still for
    static int MOUSE_STILL_TIMER = 0;
    static int TOOLTIP_DELAY = 5;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event)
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

    protected static ResourceLocation TEXTURE = new ResourceLocation("cold_sweat:textures/gui/screen/config_gui.png");

    private final Screen parentScreen;

    private final Map<Side, List<ConfigGuiElement>> elements = new EnumMap<>(Side.class);
    private final Map<Side, Integer> scroll = new EnumMap<>(Side.class);
    private final List<IRenderable> renderables = new ArrayList<>();
    @Nullable
    private Side draggedScrollbar = null;
    private double scrollbarGrabOffset = 0;
    private int pageButtonRight = 0;
    private final List<ImageButton> pageButtons = new ArrayList<>();
    protected Button bottomButton;

    public AbstractConfigPage(Screen parentScreen)
    {   this(parentScreen, new TranslationTextComponent("cold_sweat.config.title"));
    }

    public AbstractConfigPage(Screen parentScreen, ITextComponent title)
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
    public abstract ITextComponent leftSectionTitle();

    /**
     * @return The title of the right section. May be null (blank).
     */
    @Nullable
    public abstract ITextComponent rightSectionTitle();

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

    protected ITextComponent getBottomButtonText()
    {   return DialogTexts.GUI_DONE;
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
        PlayerEntity player = Minecraft.getInstance().player;
        return !requireOP || player == null || player.hasPermissions(2);
    }

    /**
     * Adds an element to the end of the list on the given side.
     * @param id The internal id of the element. Its widgets can be accessed by this id.
     * @param height The vertical space that the element occupies.
     * @param enabled If false, the tooltip is replaced with the "requires OP" message.
     * @param widgets The element's widgets, positioned relative to the element's top-left corner.
     */
    protected ConfigGuiElement addElement(String id, Side side, int height, boolean enabled, List<Widget> widgets, ITextComponent... tooltip)
    {   return this.addElement(id, side, this.getElements(side).size(), height, enabled, widgets, tooltip);
    }

    /**
     * @param index The position of the element in the given side's list.
     */
    protected ConfigGuiElement addElement(String id, Side side, int index, int height, boolean enabled, List<Widget> widgets, ITextComponent... tooltip)
    {
        List<ITextComponent> wrappedTooltip = new ArrayList<>();
        for (ITextComponent component : tooltip)
        {   // wrap lines at 300 px
            for (ITextProperties line : font.getSplitter().splitLines(component, 300, component.getStyle()))
            {   wrappedTooltip.add(new StringTextComponent(line.getString()).withStyle(component.getStyle()));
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
    protected ConfigGuiElement addElement(String id, Side side, int height, ConfigGuiElement.Renderer renderer, ITextComponent... tooltip)
    {
        Widget widget = new Widget(0, 0, 0, height, StringTextComponent.EMPTY)
        {
            @Override
            public void renderButton(MatrixStack poseStack, int mouseX, int mouseY, float partialTick)
            {
                GuiGraphics graphics = new GuiGraphics(poseStack);
                renderer.render(graphics, this.x, this.y, this.width, this.height, mouseX, mouseY, partialTick);
            }
        };
        widget.active = false;
        return this.addElement(id, side, height, true, Arrays.asList(widget), tooltip).onResize(widget::setWidth);
    }

    // Adds an element with an optional clientside indicator
    private ConfigGuiElement addOption(String id, Side side, int height, boolean enabled, boolean clientside, List<Widget> widgets, ITextComponent... tooltip)
    {
        List<Widget> widgetList = new ArrayList<>(widgets);
        List<ITextComponent> tooltipList = new ArrayList<>(Arrays.asList(tooltip));
        if (clientside)
        {   widgetList.add(new ConfigImage(TEXTURE, -16, 4, 12, 12, 0, 76));
            tooltipList.add(new TranslationTextComponent("cold_sweat.config.clientside_warning").withStyle(TextFormatting.DARK_GRAY));
        }
        return this.addElement(id, side, height, enabled, widgetList, tooltipList.toArray(new ITextComponent[0]));
    }

    protected void removeElement(String id)
    {
        ConfigGuiElement element = this.getElement(id);
        if (element == null) return;
        this.elements.get(element.side()).remove(element);
        for (Widget widget : element.widgets())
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

    public List<Widget> getWidgetBatch(String id)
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
    {   this.addElement("", side, (int) (ConfigScreen.OPTION_SIZE * height), true, Arrays.asList());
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
    protected void addLabel(String id, Side side, ITextComponent text)
    {   this.addElement(id, side, font.lineHeight + 4, true, Arrays.asList(new ConfigLabel(id, text, -6, 0)));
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
    protected void addButton(String id, Side side, Supplier<ITextComponent> dynamicLabel, Consumer<Button> onClick,
                             boolean requireOP, boolean setsCustomDifficulty, boolean clientside,
                             ITextComponent... tooltip)
    {
        ITextComponent label = dynamicLabel.get();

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

        this.addOption(id, side, ConfigScreen.OPTION_SIZE, shouldBeActive, clientside, Arrays.asList(button), tooltip)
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
    protected void addDecimalInput(String id, Side side, IFormattableTextComponent label, Consumer<Double> onEdited, Consumer<TextFieldWidget> onInit,
                                   boolean requireOP, boolean setsCustomDifficulty, boolean clientside,
                                   ITextComponent... tooltip)
    {
        boolean shouldBeActive = hasPermission(requireOP);
        // Make the input
        TextFieldWidget textBox = new TextFieldWidget(this.font, 0, 0, 51, 18, new StringTextComponent(""))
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
        ConfigLabel configLabel = new ConfigLabel(id, label.withStyle(Style.EMPTY.withColor(Color.fromRgb(shouldBeActive ? 16777215 : 8421504))), 4, 6);

        this.addOption(id, side, ConfigScreen.OPTION_SIZE, shouldBeActive, clientside, Arrays.asList(textBox, configLabel), tooltip).onResize(width ->
        {
            // Shrink the input if the text is too long
            int labelWidth = configLabel.getWidth();
            int labelOffset = labelWidth > width - 62 ? labelWidth - (width - 66) : 0;
            int boxWidth = Math.max(51 - labelOffset, 30);
            textBox.x = width - 53 + labelOffset;
            if (textBox.getWidth() != boxWidth)
            {   textBox.setWidth(boxWidth);
                // Keep the cursor in view
                textBox.moveCursorTo(textBox.getCursorPosition());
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
    protected void addTextInput(String id, Side side, ITextComponent label, String value, int inputWidth, boolean expandable, Predicate<String> onEdited, ITextComponent... tooltip)
    {
        ConfigTextBox textBox = this.createTextBox(label, value, inputWidth, onEdited);
        Button expandButton = this.createExpandButton(textBox, 0);
        expandButton.visible = expandable;
        ConfigLabel configLabel = new ConfigLabel(id, label, 4, 6);
        this.addOption(id, side, ConfigScreen.OPTION_SIZE, true, false, Arrays.asList(textBox, configLabel, expandButton), tooltip).onResize(width ->
        {   textBox.x = width - inputWidth - (expandable ? EXPAND_BUTTON_WIDTH + 3 : 1);
            expandButton.x = width - EXPAND_BUTTON_WIDTH;
        });
    }

    /**
     * Creates a button that opens a wider version of the text box
     */
    protected Button createExpandButton(ConfigTextBox textBox, int y)
    {
        return new ImageButton(0, y, EXPAND_BUTTON_WIDTH, 20, 208, 0, 20, TEXTURE, 256, 256, button -> this.minecraft.pushGuiLayer(new ExpandedTextScreen(textBox)),
                               new TranslationTextComponent("cold_sweat.config.editor.expand"));
    }

    protected ConfigTextBox createTextBox(ITextComponent label, String value, int width, Predicate<String> onEdited)
    {
        ConfigTextBox textBox = new ConfigTextBox(this.font, 0, 1, width, 18, label);
        textBox.setValue(value);
        textBox.moveCursorToStart();
        textBox.setResponder(text -> textBox.setTextColor(onEdited.test(text) ? ConfigTextBox.DEFAULT_TEXT_COLOR : 0xFF5555));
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
    protected void addDirectionPanel(String id, Side side, IFormattableTextComponent label, Consumer<Integer> leftRightPressed, Consumer<Integer> upDownPressed, Runnable reset, Supplier<Boolean> visible,
                                     boolean requireOP, boolean setsCustomDifficulty, boolean clientside, boolean canHide, ITextComponent... tooltip)
    {
        boolean shouldBeActive = hasPermission(requireOP);

        List<Widget> widgetBatch = new ArrayList<>();

        // Left button
        ImageButton leftButton = new ImageButton(0, 0, 14, 20, 0, 0, 20, TEXTURE, button ->
        {
            leftRightPressed.accept(-1);
            if (setsCustomDifficulty)
            {   ConfigSettings.DIFFICULTY.set(ConfigSettings.Difficulty.CUSTOM);
            }
        });
        leftButton.active = shouldBeActive;
        widgetBatch.add(leftButton);

        // Up button
        ImageButton upButton = new ImageButton(14, 0, 20, 10, 14, 0, 20, TEXTURE, button ->
        {
            upDownPressed.accept(-1);
            if (setsCustomDifficulty)
            {   ConfigSettings.DIFFICULTY.set(ConfigSettings.Difficulty.CUSTOM);
            }
        });
        upButton.active = shouldBeActive;
        widgetBatch.add(upButton);

        // Down button
        ImageButton downButton = new ImageButton(14, 10, 20, 10, 14, 10, 20, TEXTURE, button ->
        {
            upDownPressed.accept(1);
            if (setsCustomDifficulty)
            {   ConfigSettings.DIFFICULTY.set(ConfigSettings.Difficulty.CUSTOM);
            }
        });
        downButton.active = shouldBeActive;
        widgetBatch.add(downButton);

        // Right button
        ImageButton rightButton = new ImageButton(34, 0, 14, 20, 34, 0, 20, TEXTURE, button ->
        {
            leftRightPressed.accept(1);
            if (setsCustomDifficulty)
            {   ConfigSettings.DIFFICULTY.set(ConfigSettings.Difficulty.CUSTOM);
            }
        });
        rightButton.active = shouldBeActive;
        widgetBatch.add(rightButton);

        // Reset button
        ImageButton resetButton = new ImageButton(52, 0, 20, canHide ? 10 : 20, canHide ? 68 : 48, 0, 20, TEXTURE, button ->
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
            ImageButton hideButton = new ImageButton(52, 10, 20, 10, 68, 10, 20, TEXTURE, button ->
            {
                if (setsCustomDifficulty)
                {   ConfigSettings.DIFFICULTY.set(ConfigSettings.Difficulty.CUSTOM);
                }
                setButtonImageX((ImageButton) button, visible.get() ? 68 : 88);
            });
            visible.get();
            setButtonImageX(hideButton, visible.get() ? 68 : 88);
            hideButton.active = shouldBeActive;
            widgetBatch.add(hideButton);
        }

        // Add the option text
        List<Widget> buttons = new ArrayList<>(widgetBatch);
        int labelWidth = font.width(label.getString());
        widgetBatch.add(new ConfigLabel(id, label.withStyle(Style.EMPTY.withColor(Color.fromRgb(shouldBeActive ? 16777215 : 8421504))), 2, 8));

        this.addOption(id, side, (int) (ConfigScreen.OPTION_SIZE * 1.05), shouldBeActive, clientside, widgetBatch, tooltip).onResize(width ->
        {
            int buttonX = width - 72 + Math.max(0, labelWidth - (width - 68));
            buttons.forEach(button -> button.x = button.x + buttonX);
        });
    }

    protected void addSliderButton(String id, Side side, Supplier<ITextComponent> dynamicLabel, double minVal, double maxVal,
                                   BiConsumer<Double, ConfigSliderButton> onChanged, Consumer<ConfigSliderButton> onInit,
                                   boolean requireOP, boolean clientside,
                                   ITextComponent... tooltip)
    {
        ITextComponent label = dynamicLabel.get();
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

        this.addOption(id, side, ConfigScreen.OPTION_SIZE, shouldBeActive, clientside, Arrays.asList(sliderButton), tooltip)
            .onResize(width -> sliderButton.setWidth(Math.max(width, font.width(label) + 12)));
    }

    @Override
    protected void init()
    {
        MOUSE_STILL_TIMER = 0;
        this.setDragging(false);
        this.draggedScrollbar = null;
        this.elements.values().forEach(List::clear);
        this.renderables.clear();
        this.pageButtons.clear();

        this.bottomButton = this.addButton(new Button(this.width / 2 - BOTTOM_BUTTON_WIDTH / 2, this.height - BOTTOM_BUTTON_Y_OFFSET, BOTTOM_BUTTON_WIDTH, 20, this.getBottomButtonText(), button -> this.onDonePressed())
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
            tabX += this.addButton(new ConfigTabButton(tabX, TAB_Y, tab, selected, showLabels || selected, button ->
            {   if (!selected) ConfigScreen.openTab(tab, parentScreen);
            })).getWidth() + TAB_SPACING;
        }

        // Page buttons, at the right edge of the page's content
        this.pageButtonRight = this.getColumnX(Side.LEFT) + this.getColumnWidth();
        ImageButton nextButton = new ImageButton(pageButtonRight - 20, PAGE_HEADER_Y, 20, 20, 108, 0, 20, TEXTURE, button -> this.changePage(1));
        nextButton.active = currentTab.getCurrentPage() < currentTab.getPageCount() - 1;
        ImageButton previousButton = new ImageButton(pageButtonRight - 64, PAGE_HEADER_Y, 20, 20, 128, 0, 20, TEXTURE, button -> this.changePage(-1));
        previousButton.active = currentTab.getCurrentPage() > 0;
        pageButtons.add(this.addButton(nextButton));
        pageButtons.add(this.addButton(previousButton));
    }

    protected void addRenderableOnly(IRenderable renderable)
    {   this.renderables.add(renderable);
    }

    protected void removeWidget(Widget widget)
    {   this.buttons.remove(widget);
        this.children.remove(widget);
    }

    private void addTabLine(int left, int right)
    {   this.addRenderableOnly((poseStack, mouseX, mouseY, partialTick) -> ConfigTabButton.renderUnderline(new GuiGraphics(poseStack), left, right, TAB_Y + ConfigTabButton.HEIGHT));
    }

    private void changePage(int amount)
    {
        ConfigTab tab = ConfigScreen.getSelectedTab();
        tab.setCurrentPage(tab.getCurrentPage() + amount);
        ConfigScreen.openTab(tab, parentScreen);
    }

    @Override
    public void render(MatrixStack poseStack, int mouseX, int mouseY, float partialTicks)
    {
        GuiGraphics graphics = new GuiGraphics(poseStack);
        this.renderBackground(poseStack);
        this.layoutElements();
        boolean showPageButtons = this.showPageButtons();
        this.pageButtons.forEach(button -> button.visible = showPageButtons);

        if (this.showNavigation())
        {
            // Page Number
            ConfigTab tab = ConfigScreen.getSelectedTab();
            if (showPageButtons)
            {   graphics.drawCenteredString(this.font, (tab.getCurrentPage() + 1) + "/" + tab.getPageCount(), pageButtonRight - 32, PAGE_HEADER_Y + 6, 0xFFFFFF);
            }
        }
        else graphics.drawCenteredString(this.font, this.title, this.width / 2, TITLE_Y, 0xFFFFFF);

        // Hide the mouse from elements that are scrolled out of view, or covered by a dropdown
        DropdownList dropdown = this.getDropdown();
        boolean mouseOverDropdown = dropdown != null && dropdown.isMouseOver(mouseX, mouseY);
        boolean mouseInView = this.isInView(mouseY) && !mouseOverDropdown;
        int elementMouseX = mouseInView ? mouseX : -1;
        int elementMouseY = mouseInView ? mouseY : -1;

        this.renderSection(graphics, elementMouseX, elementMouseY, Side.LEFT, this.leftSectionTitle());
        this.renderSection(graphics, elementMouseX, elementMouseY, Side.RIGHT, this.rightSectionTitle());

        graphics.enableScissor(0, this.getViewTop(), this.width, this.getViewBottom());
        for (Side side : Side.values())
        {
            for (ConfigGuiElement element : new ArrayList<>(this.elements.get(side)))
            {   element.widgets().forEach(widget -> widget.render(graphics.pose(), elementMouseX, elementMouseY, partialTicks));
            }
        }
        graphics.disableScissor();

        int widgetMouseX = mouseOverDropdown ? -1 : mouseX;
        int widgetMouseY = mouseOverDropdown ? -1 : mouseY;
        this.renderables.forEach(renderable -> renderable.render(poseStack, widgetMouseX, widgetMouseY, partialTicks));
        super.render(poseStack, widgetMouseX, widgetMouseY, partialTicks);
        if (dropdown != null) dropdown.render(graphics, mouseX, mouseY);

        // Render tooltip
        if (this.isDragging())
        {   MOUSE_STILL_TIMER = 0;
        }
        if (MOUSE_STILL_TIMER < TOOLTIP_DELAY || !mouseInView || dropdown != null && dropdown.isOpen()) return;

        this.elements.values().stream().flatMap(List::stream).filter(element -> element.isMouseOver(mouseX, mouseY)).findFirst().ifPresent(element ->
        {
            List<ITextComponent> tooltip = element.enabled()
                                      ? element.tooltip()
                                      : Arrays.asList(new TranslationTextComponent("cold_sweat.config.require_op").withStyle(TextFormatting.RED));
            if (!tooltip.isEmpty())
            {   graphics.renderTooltip(this.font, tooltip, mouseX, mouseY);
            }
        });
    }

    private void renderSection(GuiGraphics graphics, int mouseX, int mouseY, Side side, @Nullable ITextComponent title)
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
            graphics.drawString(this.font, title, columnX - 25, contentTop - 20 - stackedScroll, 0xFFFFFF, true);
            graphics.blit(TEXTURE, columnX - 23, contentTop - 8 - stackedScroll, 1, this.getContentBottom(side) - contentTop + 8, 255, 42, 1, 112, 256, 256);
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
        IGuiEventListener focused = this.getFocused();
        if (!(focused instanceof Widget) || !this.isInView(((Widget) focused).y)) return null;
        return focused instanceof ConfigTextBox ? ((ConfigTextBox) focused).getSuggestions()
             : focused instanceof ConfigDropdownButton ? ((ConfigDropdownButton<?>) focused).getDropdown()
             : null;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers)
    {
        // Close dropdowns before the screen
        DropdownList dropdown = this.getDropdown();
        if (key == GLFW.GLFW_KEY_ESCAPE && dropdown != null && dropdown.keyPressed(key)) return true;
        // Widgets can use tab before the screen does
        if (key == GLFW.GLFW_KEY_TAB && this.getFocused() != null && this.getFocused().keyPressed(key, scanCode, modifiers)) return true;
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        DropdownList dropdown = this.getDropdown();
        if (dropdown != null && dropdown.mouseClicked(mouseX, mouseY)) return true;
        // Unfocus widgets that weren't clicked
        this.children().forEach(child ->
        {
            if (child instanceof TextFieldWidget && !child.isMouseOver(mouseX, mouseY))
            {   ((TextFieldWidget) child).setFocus(false);
            }
        });
        if (this.isInView(mouseY))
        {
            for (Side side : Side.values())
            {
                int barX = this.getScrollbarX(side);
                if (button == 0 && this.getMaxScroll(side) > 0 && mouseX >= barX - 1 && mouseX < barX + ConfigScrollbar.WIDTH + 1)
                {   this.draggedScrollbar = side;
                    this.scrollbarGrabOffset = ConfigScrollbar.getGrabOffset(mouseY, this.getScrollbarY(side), this.getScrollbarHeight(side));
                    this.dragScrollbar(mouseY);
                    return true;
                }
            }
            boolean clicked = super.mouseClicked(mouseX, mouseY, button);
            // The clicked widget may have removed itself
            if (this.getFocused() != null && !this.children().contains(this.getFocused()))
            {   this.setFocused(null);
            }
            return clicked;
        }
        // Only widgets outside the scrollable area can be clicked here
        for (Widget renderable : new ArrayList<>(this.buttons))
        {
            if (renderable instanceof IGuiEventListener && ((IGuiEventListener) renderable).mouseClicked(mouseX, mouseY, button))
            {
                IGuiEventListener listener = (IGuiEventListener) renderable;
                // The clicked widget may have removed itself
                this.setFocused(this.children().contains(listener) ? listener : null);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY)
    {
        if (this.draggedScrollbar != null)
        {   this.dragScrollbar(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button)
    {   this.draggedScrollbar = null;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void dragScrollbar(double mouseY)
    {
        int maxBarY = this.getViewBottom() - this.getScrollbarHeight(this.draggedScrollbar);
        this.setScroll(this.draggedScrollbar, (int) Math.round(CSMath.blend(0, this.getMaxScroll(this.draggedScrollbar), mouseY - scrollbarGrabOffset, this.getViewTop(), maxBarY)));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta)
    {
        DropdownList dropdown = this.getDropdown();
        if (dropdown != null && dropdown.mouseScrolled(mouseX, mouseY, delta)) return true;
        if (super.mouseScrolled(mouseX, mouseY, delta)) return true;
        Side side = this.isStacked() || !this.hasSection(Side.RIGHT) ? Side.LEFT
                  : !this.hasSection(Side.LEFT) || mouseX >= this.getColumnX(Side.RIGHT) - Math.min(23, this.getColumnGap() / 2) ? Side.RIGHT
                  : Side.LEFT;
        if (this.getMaxScroll(side) == 0) return false;
        this.setScroll(side, this.scroll.get(side) - (int) Math.round(delta * SCROLL_SPEED));
        MOUSE_STILL_TIMER = 0;
        return true;
    }

    @Override
    public boolean changeFocus(boolean forward)
    {
        boolean focused = super.changeFocus(forward);
        // Scroll to elements focused with the keyboard
        if (focused && this.getFocused() instanceof Widget)
        {
            Widget widget = (Widget) this.getFocused();
            this.elements.forEach((elementSide, list) ->
            {
                Side side = this.getScrollSide(elementSide);
                if (list.stream().noneMatch(element -> element.widgets().contains(widget))) return;
                int overflowTop = this.getViewTop() + 8 - widget.y;
                int overflowBottom = widget.y + widget.getHeight() + 4 - this.getViewBottom();
                if (overflowTop > 0) this.setScroll(side, this.scroll.get(side) - overflowTop);
                else if (overflowBottom > 0) this.setScroll(side, this.scroll.get(side) + overflowBottom);
            });
        }
        return focused;
    }

    public enum Side
    {
        LEFT,
        RIGHT
    }

    public static void setButtonImageX(net.minecraft.client.gui.widget.button.ImageButton button, int x)
    {
        Field imageX = ObfuscationReflectionHelper.findField(net.minecraft.client.gui.widget.button.ImageButton.class, "field_191747_p");
        imageX.setAccessible(true);
        try
        {   imageX.set(button, x);
        }
        catch (Exception ignored) {}
    }

    @Override
    public void onClose()
    {   Minecraft.getInstance().setScreen(this.parentScreen);
        ConfigScreen.saveConfig();
    }

    public IFormattableTextComponent getToggleButtonText(IFormattableTextComponent text, boolean on)
    {
        return text.append(": ")
                   .append(on ? DialogTexts.OPTION_ON : DialogTexts.OPTION_OFF);
    }

    public <T extends Enum<T> & StringRepresentable> IFormattableTextComponent getEnumButtonText(IFormattableTextComponent text, T value)
    {
        return text.append(": ")
                   .append(new TranslationTextComponent(value.getSerializedName()));
    }

    public <T extends Enum<T>> T getNextCycle(T current)
    {
        T[] values = current.getDeclaringClass().getEnumConstants();
        int index = (current.ordinal() + 1) % values.length;
        return values[index];
    }

    public IFormattableTextComponent getSliderPercentageText(IFormattableTextComponent message, double value, double offAt)
    {
        return message.append(": ")
                      .append(Double.compare(offAt, value) != 0
                              ? new StringTextComponent((int) (value * 100) + "%")
                              : new StringTextComponent(DialogTexts.OPTION_OFF.getString()));
    }

    public IFormattableTextComponent getSliderText(IFormattableTextComponent message, int value, int min, int max, int offAt)
    {
        return message.append(": ")
                      .append((value > min || value < max) && value != offAt
                              ? new StringTextComponent(value + "")
                              : new StringTextComponent(DialogTexts.OPTION_OFF.getString()));
    }

    public IFormattableTextComponent getSliderText(IFormattableTextComponent message, double value, double min, double max, double offAt)
    {
        return message.append(": ")
                .append((value > min || value < max) && Double.compare(value, offAt) != 0
                        ? new StringTextComponent(CSMath.truncate(value, 1) + "")
                        : new StringTextComponent(DialogTexts.OPTION_OFF.getString()));
    }
}
