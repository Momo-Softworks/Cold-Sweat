package com.momosoftworks.coldsweat.client.gui.config.editor;

import net.minecraftforge.registries.IForgeRegistryEntry;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import com.momosoftworks.coldsweat.client.gui.config.AbstractConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.ConfigDropdownButton;
import com.momosoftworks.coldsweat.client.gui.config.ConfigLabel;
import com.momosoftworks.coldsweat.client.gui.config.ConfigPanel;
import com.momosoftworks.coldsweat.client.gui.config.ConfigScreen;
import com.momosoftworks.coldsweat.client.gui.config.ConfigTextBox;
import com.momosoftworks.coldsweat.client.gui.util.ImageButton;
import com.momosoftworks.coldsweat.client.gui.util.WidgetTooltip;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.core.network.message.EditConfigEntryMessage;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.RegistryList;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Edits a single config entry, with its options on the left and a preview of its items or blocks on the right.<br>
 * Changes are only applied when saved, so closing the screen discards them.
 */
public abstract class AbstractConfigEditorPage<T extends ConfigData, E extends IForgeRegistryEntry<E>> extends AbstractConfigPage
{
    private static final int PREVIEW_SCALE = 2;
    private static final int PREVIEW_SIZE = 16 * PREVIEW_SCALE + 8;

    private final AbstractConfigListPage<T, E> parentPage;
    private final RegistryHolder<T> registry;
    private final Registry<E> elementRegistry;
    @Nullable
    private final ConfigEntry<T> entry;
    // Entries with multiple requirements can't be represented by a single list of elements
    private final boolean canEditElements;

    private final List<Target<E>> targets = new ArrayList<>();
    private boolean toml;
    private boolean formatPicked = false;
    // Entries that would be used instead of this one if it was stored as TOML
    private List<String> tomlOverrides = List.of();

    private final Set<String> invalidInputs = new HashSet<>();
    protected List<E> previewElements = List.of();
    private Button formatButton;
    private int previewTooltipWidth = 0;

    /**
     * @param entry The entry being edited, or null if it is new
     */
    public AbstractConfigEditorPage(AbstractConfigListPage<T, E> parentPage, Component title, @Nullable ConfigEntry<T> entry, boolean canEditElements)
    {
        super(parentPage, title);
        this.parentPage = parentPage;
        this.registry = parentPage.getRegistry();
        this.elementRegistry = registry.elementRegistry();
        this.entry = entry;
        if (entry != null)
        {   registry.<E>getIds(entry.data()).join().forEach(id -> targets.add(new Target<>(id, false)), id -> targets.add(new Target<>(id, true)));
        }
        this.canEditElements = canEditElements;
        this.toml = entry == null || entry.data().source() == ConfigData.Source.TOML;
    }

    protected abstract void addOptions();

    /**
     * @return A new config with the current options. Properties that aren't shown are copied from the original.
     */
    protected abstract T buildConfig();

    /**
     * @return "item" or "block"; used for translation keys
     */
    protected abstract String getElementName();

    /**
     * @return Whether an item or block only uses its first matching entry, rather than combining them all
     */
    protected boolean usesFirstMatch()
    {   return false;
    }

    /**
     * @return Whether the other entry could be used instead of this one, if they are for the same item or block
     */
    protected boolean canOverride(T other)
    {   return true;
    }

    /**
     * @return The tooltip to show next to the item or block, if any
     */
    protected List<ClientTooltipComponent> getPreviewTooltip()
    {   return List.of();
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

    @Override
    public boolean showNavigation()
    {   return false;
    }

    @Override
    protected int getSectionTop()
    {   return this.isStacked() ? 56 : 46;
    }

    @Override
    protected int getColumnGap()
    {   return 36;
    }

    @Override
    protected boolean isVerticallyCentered()
    {   return true;
    }

    @Override
    protected Component getBottomButtonText()
    {   return new TranslatableComponent("cold_sweat.config.save");
    }

    @Override
    protected void onDonePressed()
    {
        registry.toJson(this.buildConfig(), RegistryHelper.getRegistryAccess()).result().ifPresent(json ->
        {   this.onClose();
            parentPage.sendEdit(EditConfigEntryMessage.save(registry, entry, json, toml));
        });
    }

    // Settings are saved by the parent page
    @Override
    public void onClose()
    {   this.minecraft.setScreen(parentPage);
    }

    @Override
    protected void init()
    {
        super.init();
        this.invalidInputs.clear();
        this.updatePreview();

        // Save & Cancel
        int buttonWidth = ConfigScreen.BOTTOM_BUTTON_WIDTH / 2 - 2;
        this.bottomButton.setWidth(buttonWidth);
        this.bottomButton.x = this.width / 2 - buttonWidth - 2;
        this.addRenderableWidget(new Button(this.width / 2 + 2, this.bottomButton.y, buttonWidth, 20, CommonComponents.GUI_CANCEL, button -> this.onClose()));

        this.addOptions();

        this.addPreview();
        this.addTargets();

        this.addEmptySpace(Side.RIGHT, 0.4);
        this.addButton("format", Side.RIGHT, this::getFormatText, button ->
        {   toml = !toml;
            this.formatPicked = true;
            this.updateButtons();
        }, false, false, false);
        this.formatButton = (Button) this.getWidgetBatch("format").get(0);
        this.updateButtons();
    }

    // Shows the item or block, with its tooltip next to it
    private void addPreview()
    {
        int elementHeight = Math.max(PREVIEW_SIZE, InsulationTooltipRenderer.getHeight(this.getPreviewTooltip()) + 8);
        this.addElement("preview", Side.RIGHT, elementHeight + 6, (graphics, x, y, width, height, mouseX, mouseY, partialTick) ->
        {
            List<ClientTooltipComponent> tooltip = this.getPreviewTooltip();
            int totalWidth = PREVIEW_SIZE + (tooltip.isEmpty() ? 0 : previewTooltipWidth + 12);
            // Wide tooltips can extend past the column, but not off the screen
            int left = Math.min(x + (width - totalWidth) / 2, this.width - totalWidth - 1);

            int previewY = y + (elementHeight - PREVIEW_SIZE) / 2;
            ConfigPanel.render(graphics, left, previewY, PREVIEW_SIZE, PREVIEW_SIZE);
            graphics.pose().pushPose();
            graphics.pose().translate(left + 4, previewY + 4, 0);
            graphics.pose().scale(PREVIEW_SCALE, PREVIEW_SCALE, 1);
            parentPage.renderer.render(graphics, previewElements, this.getMissingTargets().requirements(), 0, 0);
            graphics.pose().popPose();

            if (tooltip.isEmpty()) return;
            int tooltipY = y + (elementHeight - InsulationTooltipRenderer.getHeight(tooltip)) / 2;
            InsulationTooltipRenderer.render(graphics, font, tooltip, left + PREVIEW_SIZE + 8, tooltipY, previewTooltipWidth);
            // The insulation bar only knows its width after it is rendered
            this.previewTooltipWidth = InsulationTooltipRenderer.getWidth(tooltip, font);
        });
    }

    private void addTargets()
    {
        if (!canEditElements)
        {
            targets.forEach(this::addTargetLabel);
            font.split(new TranslatableComponent("cold_sweat.config.editor.locked").withStyle(ChatFormatting.GRAY), this.getColumnWidth()).forEach(line ->
                    this.addElement("locked", Side.RIGHT, 10, (graphics, x, y, width, height, mouseX, mouseY, partialTick) -> graphics.drawString(font, line, x, y, 0xFFFFFF)));
            return;
        }
        targets.stream().filter(target -> !target.isTag()).forEach(this::addTargetLabel);
        targets.stream().filter(Target::isTag).forEach(this::addTagInput);
        this.addEmptySpace(Side.RIGHT, 0.2);

        Button addElementButton = new Button(0, 0, 150, 20, new TranslatableComponent("cold_sweat.config.editor.add_" + this.getElementName()), button -> this.pickElement(element -> targets.add(new Target<>(Either.left(Either.right(element)), false))));
        this.addElement("add_element", Side.RIGHT, addElementButton.getHeight(), true, List.of(addElementButton)).onResize(addElementButton::setWidth);

        this.addButton("add_tag", Side.RIGHT, () -> new TranslatableComponent("cold_sweat.config.editor.add_tag"), button ->
        {
            targets.add(new Target<>());
            this.init(this.minecraft, this.width, this.height);
            // Start typing in the new text box
            this.setInitialFocus(this.getWidgetBatch("tag_" + (targets.size() - 1)).get(1));
        }, false, false, false);
    }

    private void addTargetLabel(Target<E> target)
    {
        MutableComponent name = target.isTag() ? new TextComponent(target.tag)
                              : new TextComponent(target.excluded ? "!" : "").append(target.missing != null ? parentPage.renderer.getMissingName(target.missing)
                                                                                                            : parentPage.renderer.getName(Either.right(target.element), elementRegistry));
        Component id = new TextComponent(target.isTag() ? target.tag : target.missing != null ? target.missing.location().toString() : target.element == null ? "*" : elementRegistry.getKey(target.element).toString());

        ConfigPanel panel = new ConfigPanel();
        ConfigLabel label = this.createScrollingLabel(name.withStyle(target.missing != null ? ChatFormatting.GOLD : target.isExcluded() ? ChatFormatting.RED : ChatFormatting.WHITE), 7, 8);
        Button editButton = this.createEditButton(() -> this.pickElement(element ->
        {   target.element = element;
            target.missing = null;
        }));
        Button removeButton = this.createRemoveButton(() -> targets.remove(target));
        editButton.visible = canEditElements;
        removeButton.visible = canEditElements;

        this.addElement("element", Side.RIGHT, ConfigPanel.HEIGHT + 2, true, List.of(panel, editButton, removeButton, label), id).onResize(width ->
        {   panel.setWidth(width);
            editButton.x = width - 43;
            removeButton.x = width - 22;
            label.setWidth(Math.min(font.width(label.getMessage()) + 1, width - (canEditElements ? 54 : 14)));
        });
    }

    private void addTagInput(Target<E> target)
    {
        String id = "tag_" + targets.indexOf(target);
        ConfigPanel panel = new ConfigPanel();
        Predicate<String> onEdited = this.trackValidity(id, text ->
        {
            target.tag = text;
            this.updatePreview();
            return this.parseTag(target) != null;
        });
        ConfigTextBox textBox = this.createTextBox(new TranslatableComponent("cold_sweat.config.editor.tag"), target.tag, 80, onEdited);
        textBox.setHint(new TranslatableComponent("cold_sweat.config.editor.tag").withStyle(ChatFormatting.DARK_GRAY));
        // Unfinished tags are kept when the screen is refreshed
        textBox.setTextColor(onEdited.test(target.tag) ? EditBox.DEFAULT_TEXT_COLOR : 0xFF5555);
        textBox.x = 3;
        textBox.y = 3;
        textBox.setSuggestions(text ->
        {
            String query = text.replaceFirst("^!?#?", "").toLowerCase(Locale.ROOT).trim();
            // Tags that start with the text come first
            return elementRegistry.getTagNames().map(TagKey::location).filter(tag -> tag.toString().contains(query))
                                  .sorted(Comparator.<ResourceLocation, Boolean>comparing(tag -> !tag.getPath().startsWith(query) && !tag.toString().startsWith(query))
                                                    .thenComparing(ResourceLocation::toString))
                                  .map(tag -> (text.startsWith("!") ? "!#" : "#") + tag).toList();
        });
        Button expandButton = this.createExpandButton(textBox, 2);
        Button removeButton = this.createRemoveButton(() -> targets.remove(target));

        this.addElement(id, Side.RIGHT, ConfigPanel.HEIGHT + 2, true, List.of(panel, textBox, removeButton, expandButton), new TranslatableComponent("cold_sweat.config.editor.tag.desc")).onResize(width ->
        {   panel.setWidth(width);
            textBox.setWidth(width - 43);
            expandButton.x = width - 37;
            removeButton.x = width - 22;
        });
    }

    private void pickElement(Consumer<E> onPicked)
    {
        // Air can't be selected
        List<E> options = elementRegistry.stream().filter(element -> !new ResourceLocation("air").equals(elementRegistry.getKey(element)))
                                                    .filter(element -> !(element instanceof Block && ((Block) element).defaultBlockState().isAir())).toList();
        this.minecraft.setScreen(new ElementPickerScreen<>(this, new TranslatableComponent("cold_sweat.config.editor.pick_" + this.getElementName()),
                                                           elementRegistry, options, parentPage.renderer, onPicked));
    }

    /**
     * @return The items or blocks that the config is for, without unfinished tags or duplicates
     */
    protected NegatableList<Either<TagKey<E>, E>> getTargets()
    {
        NegatableList<Either<TagKey<E>, E>> elements = new NegatableList<>();
        for (Target<E> target : targets)
        {
            if (target.missing != null) continue;
            TagKey<E> tag = target.isTag() ? this.parseTag(target) : null;
            if (target.isTag() && tag == null) continue;
            Either<TagKey<E>, E> element = tag != null ? Either.left(tag) : Either.right(target.element);
            if (!(target.isExcluded() ? elements.exclusions() : elements.requirements()).contains(element))
            {   elements.add(element, target.isExcluded());
            }
        }
        return elements;
    }

    /**
     * @return The items or blocks that the config is for, but aren't in the current world
     */
    private NegatableList<ResourceKey<E>> getMissingTargets()
    {
        NegatableList<ResourceKey<E>> elements = new NegatableList<>();
        targets.stream().filter(target -> target.missing != null).forEach(target -> elements.add(target.missing, target.excluded));
        return elements;
    }

    /**
     * @return Everything that the config is for, which should be used by {@link #buildConfig()} so that missing items or blocks aren't lost
     */
    protected RegistryList<E> getIds()
    {   return new RegistryList<>(this.getTargets(), this.getMissingTargets());
    }

    protected void updatePreview()
    {
        this.previewElements = RegistryHelper.mapRegistryTagList(elementRegistry, this.getTargets()).stream().filter(Objects::nonNull).toList();
        if (!this.usesFirstMatch()) return;
        this.tomlOverrides = registry.entries().stream().filter(this::overridesToml).map(other -> other.data().sourceId()).toList();
        // New entries are stored as TOML unless they would have no effect
        if (entry == null && !formatPicked)
        {   this.toml = tomlOverrides.isEmpty();
        }
    }

    private boolean overridesToml(ConfigEntry<T> other)
    {
        T data = other.data();
        if (data.source() == ConfigData.Source.TOML) return false;
        // Entries keep their place in a custom order, regardless of their format
        if (entry != null && registry.isReordered()) return false;
        // New entries are added after the last TOML entry, which some entries might have a lower priority than
        List<ConfigEntry<T>> entries = registry.entries();
        boolean hasToml = entries.stream().anyMatch(e -> e.data().source() == ConfigData.Source.TOML);
        if (hasToml && entries.subList(entries.indexOf(other), entries.size()).stream().noneMatch(e -> e.data().source() == ConfigData.Source.TOML)) return false;
        // The entry being edited will be replaced
        if (entry != null && data.source() == entry.data().source() && data.sourceId().equals(entry.data().sourceId())) return false;
        return other.loaded().filter(this::canOverride).map(loaded -> !Collections.disjoint(previewElements, RegistryHelper.mapRegistryTagList(elementRegistry, registry.<E>getElements(loaded)))).orElse(false);
    }

    /**
     * Creates a label whose text scrolls if it is wider than the label
     */
    protected ConfigLabel createScrollingLabel(Component text, int x, int y)
    {
        return new ConfigLabel("", text, x, y)
        {
            @Override
            public void renderButton(PoseStack poseStack, int mouseX, int mouseY, float partialTick)
            {
                GuiGraphics graphics = new GuiGraphics(poseStack);
                graphics.drawScrollingString(font, this.getMessage(), this.x, this.y, this.x + this.width, this.y + font.lineHeight, 0xFFFFFF);
            }
        };
    }

    /**
     * Creates a button with a pencil icon. Meant to be placed on a {@link ConfigPanel}.
     */
    protected Button createEditButton(Runnable onPress)
    {   return new ImageButton(0, 2, 20, 20, 148, 0, 20, TEXTURE, 256, 256, button -> onPress.run(), new TranslatableComponent("cold_sweat.config.entries.edit"));
    }

    /**
     * Creates a button that removes something from the config and refreshes the screen. Meant to be placed on a {@link ConfigPanel}.
     */
    protected Button createRemoveButton(Runnable onRemoved)
    {
        return new ImageButton(0, 2, 20, 20, 168, 0, 20, TEXTURE, 256, 256, button ->
        {   onRemoved.run();
            this.init(this.minecraft, this.width, this.height);
        }, new TranslatableComponent("cold_sweat.config.editor.remove"));
    }

    /**
     * @return Null if the tag doesn't exist, unless it was already in the config
     */
    @Nullable
    private TagKey<E> parseTag(Target<E> target)
    {
        ResourceLocation id = ResourceLocation.tryParse(target.tag.replaceFirst("^!?#?", ""));
        if (id == null) return null;
        TagKey<E> tag = TagKey.create(elementRegistry.key(), id);
        return elementRegistry.getTag(tag).isPresent() || target.tag.equals(target.originalTag) ? tag : null;
    }

    /**
     * Adds a button that opens a list of values to pick from
     */
    protected <V> void addDropdown(String id, String translationKey, List<V> values, V value, Function<V, String> nameGetter, Consumer<V> onPicked)
    {
        ConfigDropdownButton<V> button = new ConfigDropdownButton<>(this.getColumnWidth(), 20, new TranslatableComponent(translationKey), values, value, nameGetter, onPicked);
        this.addElement(id, Side.LEFT, ConfigScreen.OPTION_SIZE, true, List.of(button), new TranslatableComponent(translationKey + ".desc")).onResize(button::setWidth);
    }

    /**
     * Adds a text input that prevents the config from being saved while it is invalid
     */
    protected void addValidatedInput(String id, String translationKey, String value, int width, boolean expandable, Predicate<String> onEdited)
    {
        this.addTextInput(id, Side.LEFT, new TranslatableComponent(translationKey), value, width, expandable, this.trackValidity(id, onEdited), new TranslatableComponent(translationKey + ".desc"));
    }

    /**
     * Adds a validated input for a number or formula
     */
    protected <N extends Number> void addValueInput(String id, String translationKey, ValueGetter<N> value, Codec<ValueGetter<N>> codec, int width, Predicate<ValueGetter<N>> onEdited)
    {   this.addValueInput(id, translationKey, value, null, codec, width, onEdited);
    }

    /**
     * @param blankValue The value to use if the text is blank, or null if it can't be
     */
    protected <N extends Number> void addValueInput(String id, String translationKey, ValueGetter<N> value, @Nullable ValueGetter<N> blankValue, Codec<ValueGetter<N>> codec, int width, Predicate<ValueGetter<N>> onEdited)
    {
        String valueText = value.isConstant() ? formatNumber(value.get(Map.of()).doubleValue())
                         : codec.encodeStart(JsonOps.INSTANCE, value).result().map(JsonElement::getAsString).orElse("");
        this.addValidatedInput(id, translationKey, valueText, width, true, text ->
        {
            if (blankValue != null && text.isBlank()) return onEdited.test(blankValue);
            boolean isFormula = text.contains("{");
            JsonElement json = isFormula ? new JsonPrimitive(text) : new JsonPrimitive(parseNumber(text));
            Optional<ValueGetter<N>> parsed = codec.parse(JsonOps.INSTANCE, json).result();
            // Integers can't have decimals
            return parsed.isPresent() && (isFormula || parsed.get().get(Map.of()).doubleValue() == json.getAsDouble()) && onEdited.test(parsed.get());
        });
    }

    protected <N extends Number> void addNumberInput(String id, String translationKey, N value, Codec<N> codec, int width, Predicate<N> onEdited)
    {
        this.addValidatedInput(id, translationKey, formatNumber(value.doubleValue()), width, true, text ->
        {
            Optional<N> parsed = codec.parse(JsonOps.INSTANCE, new JsonPrimitive(parseNumber(text))).result();
            return parsed.isPresent() && onEdited.test(parsed.get());
        });
    }

    protected static double parseNumber(String text)
    {
        double number = Double.parseDouble(text);
        if (!Double.isFinite(number)) throw new NumberFormatException(text);
        return number;
    }

    /**
     * Prevents the config from being saved if the input is invalid
     */
    protected Predicate<String> trackValidity(String id, Predicate<String> onEdited)
    {
        return text ->
        {
            boolean valid;
            try
            {   valid = onEdited.test(text);
            }
            catch (IllegalArgumentException e)
            {   valid = false;
            }
            if (valid) invalidInputs.remove(id);
            else invalidInputs.add(id);
            return valid;
        };
    }

    private Component getFormatText()
    {   return new TranslatableComponent("cold_sweat.config.editor.format", toml ? "TOML" : "JSON");
    }

    @Override
    public void tick()
    {
        super.tick();
        this.updateButtons();
    }

    // Warn if saving to TOML would lose data or have no effect
    private void updateButtons()
    {
        T data = this.buildConfig();
        MutableComponent tooltip = new TranslatableComponent("cold_sweat.config.editor.format.desc");
        ChatFormatting color = ChatFormatting.WHITE;
        boolean hasElements = !registry.getIds(data).isEmpty();
        boolean canSave = invalidInputs.isEmpty() && hasElements;
        if (toml)
        {
            DataResult<List<String>> losses = registry.getTomlLosses(data, RegistryHelper.getRegistryAccess());
            if (losses.error().isPresent())
            {
                canSave = false;
                // An incomplete config isn't a problem with the format
                if (hasElements)
                {   color = ChatFormatting.RED;
                    tooltip.append("\n").append(new TranslatableComponent("cold_sweat.config.editor.format.error", losses.error().get().message()).withStyle(color));
                }
            }
            else if (!losses.result().get().isEmpty())
            {   color = ChatFormatting.YELLOW;
                tooltip.append("\n").append(new TranslatableComponent("cold_sweat.config.editor.format.warning", String.join(", ", losses.result().get())).withStyle(color));
            }
            if (!tomlOverrides.isEmpty())
            {
                if (color == ChatFormatting.WHITE) color = ChatFormatting.YELLOW;
                String names = String.join(", ", tomlOverrides.subList(0, Math.min(tomlOverrides.size(), 3))) + (tomlOverrides.size() > 3 ? ", ..." : "");
                tooltip.append("\n").append(new TranslatableComponent("cold_sweat.config.editor.format.overridden", names).withStyle(ChatFormatting.YELLOW));
            }
            if (entry != null && entry.data().source() == ConfigData.Source.DATAPACK)
            {   tooltip.append("\n").append(new TranslatableComponent("cold_sweat.config.editor.format.datapack").withStyle(ChatFormatting.GRAY));
            }
        }
        // The config itself may be incomplete, no matter the format
        Optional<String> error = registry.toJson(data, RegistryHelper.getRegistryAccess()).error().map(DataResult.PartialResult::message);
        WidgetTooltip.set(bottomButton, error.map(message -> new TextComponent(message).withStyle(ChatFormatting.RED)).orElse(null));
        formatButton.setMessage(this.getFormatText().copy().withStyle(color));
        WidgetTooltip.set(formatButton, tooltip);
        bottomButton.active = canSave && error.isEmpty();
    }

    public static String formatNumber(double number)
    {   return Double.isInfinite(number) ? "" : number == Math.rint(number) && Math.abs(number) < 1e9 ? String.valueOf((long) number) : String.valueOf(number);
    }

    // An item, block, or tag that the config is for. Tags are stored as text so they can be edited.
    private static class Target<E>
    {
        @Nullable
        private final String originalTag;
        private String tag;
        private E element;
        // If present, this is used instead of the element
        @Nullable
        private ResourceKey<E> missing;
        private final boolean excluded;

        Target(Either<Either<TagKey<E>, E>, ResourceKey<E>> id, boolean excluded)
        {
            Optional<Either<TagKey<E>, E>> element = id.left();
            this.originalTag = element.flatMap(either -> either.left()).map(tag -> (excluded ? "!#" : "#") + tag.location()).orElse(null);
            this.tag = originalTag;
            this.element = element.flatMap(either -> either.right()).orElse(null);
            this.missing = id.right().orElse(null);
            this.excluded = excluded;
        }

        // Creates a blank tag
        Target()
        {   this.originalTag = null;
            this.tag = "";
            this.excluded = false;
        }

        boolean isTag()
        {   return tag != null;
        }

        boolean isExcluded()
        {   return this.isTag() ? tag.startsWith("!") : excluded;
        }
    }
}
