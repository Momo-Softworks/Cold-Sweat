package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.google.gson.JsonPrimitive;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.event.TooltipHandler;
import com.momosoftworks.coldsweat.client.gui.config.ConfigTextBox;
import com.momosoftworks.coldsweat.client.gui.tooltip.ClientConditionalTooltip;
import com.momosoftworks.coldsweat.client.gui.tooltip.Tooltip;
import com.momosoftworks.coldsweat.compat.CompatManager;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.data.codec.configuration.ItemTempData.SlotType;
import com.momosoftworks.coldsweat.data.codec.configuration.ItemTempData;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.NbtRequirement;
import com.momosoftworks.coldsweat.data.codec.util.AttributeModifierMap;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.IntegerBounds;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.tags.ITag;
import net.minecraft.util.text.IFormattableTextComponent;
import net.minecraft.util.text.TranslationTextComponent;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class ItemTempConfigPage extends AbstractElementConfigPage<ItemTempData, Item>
{
    private static final ValueGetter<Double> NO_MAX = ValueGetter.constant(Double.POSITIVE_INFINITY);
    private static final ValueGetter<Double> NO_MIN = ValueGetter.constant(Double.NEGATIVE_INFINITY);
    private static final Codec<ValueGetter<Double>> TEMPERATURE_CODEC = ValueGetter.codec(ExtraCodecs.DOUBLE, 0.0);
    private static final Codec<ValueGetter<Double>> MAX_CODEC = ValueGetter.codec(ExtraCodecs.DOUBLE, Double.POSITIVE_INFINITY);
    private static final Codec<ValueGetter<Double>> MIN_CODEC = ValueGetter.codec(ExtraCodecs.DOUBLE, Double.NEGATIVE_INFINITY);
    private static final ItemTempData DEFAULT = new ItemTempData(new NegatableList<>(), Arrays.asList(Either.right(SlotType.INVENTORY)), ValueGetter.constant(0.1),
                                                                 Temperature.Trait.WORLD, NO_MAX, NO_MAX, NO_MIN, new NegatableList<>(), new AttributeModifierMap(),
                                                                 CSMath.mapOf(), ValueGetter.constant(false));

    private final ItemTempData original;
    private ValueGetter<Double> temperature;
    private Temperature.Trait trait;
    private List<Either<IntegerBounds, SlotType>> slots;
    private ValueGetter<Double> maxEffect;
    private ValueGetter<Double> maxTemp;
    private ValueGetter<Double> minTemp;
    private NbtRequirement nbt;
    private ValueGetter<Boolean> hideIfUnmet;

    public ItemTempConfigPage(AbstractConfigListPage<ItemTempData, Item> parentPage, @Nullable ConfigEntry<ItemTempData> entry, @Nullable ItemTempData data)
    {
        super(parentPage, new TranslationTextComponent("cold_sweat.config.item_temp.title"), entry,
              data == null ? new NegatableList<>() : data.item().merge(ItemRequirement::items),
              data == null || data.item().exclusions().isEmpty() && data.item().requirements().size() <= 1);
        this.original = data == null ? DEFAULT : data;
        this.temperature = original.temperature();
        this.trait = original.trait();
        this.slots = original.slots();
        this.maxEffect = original.maxEffect();
        this.maxTemp = original.maxTemp();
        this.minTemp = original.minTemp();
        this.nbt = original.item().first().map(ItemRequirement::nbt).orElse(NbtRequirement.NONE);
        this.hideIfUnmet = original.hideIfUnmet();
    }

    @Override
    protected String getElementName()
    {   return "item";
    }

    @Override
    protected void addOptions()
    {
        this.addValueInput("temperature", "cold_sweat.config.item_temp.temperature", temperature, TEMPERATURE_CODEC, 64, value ->
        {   temperature = value;
            return true;
        });

        this.addButton("trait", Side.LEFT, () -> new TranslationTextComponent("cold_sweat.config.item_temp.trait").append(": " + trait.getFormattedName()),
                       button ->
                       {
                           do trait = this.getNextCycle(trait);
                           while (!trait.isForModifiers());
                       }, false, false, false, new TranslationTextComponent("cold_sweat.config.item_temp.trait.desc"));

        this.addValidatedInput("slots", "cold_sweat.config.item_temp.slots", slots.stream().map(slot -> slot.map(IntegerBounds::toRangeString, SlotType::getSerializedName)).collect(Collectors.joining(",")), 100, true, text ->
        {
            List<Optional<Either<IntegerBounds, SlotType>>> parsed = Arrays.stream(text.split(",", -1)).map(slot -> parseSlot(slot.trim())).distinct().collect(Collectors.toList());
            if (parsed.stream().anyMatch(slot -> !slot.isPresent())) return false;
            slots = parsed.stream().map(Optional::get).collect(Collectors.toList());
            return true;
        });
        ((ConfigTextBox) this.getWidgetBatch("slots").get(0)).setSuggestions(ItemTempConfigPage::getSlotSuggestions);

        this.addValueInput("max_effect", "cold_sweat.config.item_temp.max_effect", maxEffect, NO_MAX, MAX_CODEC, 64, value ->
        {
            if (value.constantSign() < 0) return false;
            maxEffect = value;
            return true;
        });

        this.addValueInput("max_temp", "cold_sweat.config.item_temp.max_temp", maxTemp, NO_MAX, MAX_CODEC, 64, value ->
        {   maxTemp = value;
            return true;
        });

        this.addValueInput("min_temp", "cold_sweat.config.item_temp.min_temp", minTemp, NO_MIN, MIN_CODEC, 64, value ->
        {   minTemp = value;
            return true;
        });

        if (this.hasSingleRequirement())
        {
            this.addValidatedInput("nbt", "cold_sweat.config.item_temp.nbt", nbt.isEmpty() ? "" : nbt.tag().toString(), 100, true, text ->
            {
                Optional<NbtRequirement> value = NbtRequirement.TOML_CODEC.parse(JsonOps.INSTANCE, new JsonPrimitive(text)).result();
                value.ifPresent(requirement -> nbt = requirement);
                return value.isPresent();
            });
        }

        this.addButton("hide_if_unmet", Side.LEFT, () ->
                       {
                           IFormattableTextComponent label = new TranslationTextComponent("cold_sweat.config.item_temp.hide_if_unmet");
                           return hideIfUnmet.isConstant() ? this.getToggleButtonText(label, hideIfUnmet.get(CSMath.mapOf()))
                                                           : label.append(": ").append(new TranslationTextComponent("cold_sweat.config.entries.varies"));
                       },
                       button -> hideIfUnmet = ValueGetter.constant(!hideIfUnmet.isConstant() || !hideIfUnmet.get(CSMath.mapOf())),
                       false, false, false, new TranslationTextComponent("cold_sweat.config.item_temp.hide_if_unmet.desc"));
    }

    private static Optional<Either<IntegerBounds, SlotType>> parseSlot(String text)
    {
        // Slot number or range, such as 5, 9:35, or 9:
        if (text.matches("\\d+|\\d+:\\d*|:\\d+"))
        {
            String[] limits = text.split(":", -1);
            int min = limits[0].isEmpty() ? IntegerBounds.NONE.min() : Integer.parseInt(limits[0]);
            int max = limits.length == 1 ? min : limits[1].isEmpty() ? IntegerBounds.NONE.max() : Integer.parseInt(limits[1]);
            return min <= max ? Optional.of(Either.left(new IntegerBounds(min, max))) : Optional.empty();
        }
        return Arrays.stream(SlotType.values()).filter(type -> type.getSerializedName().equalsIgnoreCase(text)).findFirst().map(Either::right);
    }

    // Completes the last slot in the list
    private static List<String> getSlotSuggestions(String text)
    {
        String previous = text.substring(0, text.lastIndexOf(',') + 1);
        String query = text.substring(previous.length()).trim().toLowerCase(Locale.ROOT);
        List<String> used = Arrays.stream(previous.split(",")).map(String::trim).collect(Collectors.toList());
        return Arrays.stream(SlotType.values()).filter(type -> type != SlotType.CURIO || CompatManager.isCuriosLoaded())
                     .map(SlotType::getSerializedName).filter(name -> name.startsWith(query) && !used.contains(name))
                     .map(name -> previous + name).collect(Collectors.toList());
    }

    // Shows how the temperature will look on the item
    @Override
    protected List<Tooltip> getPreviewTooltip()
    {
        ItemStack stack = new ItemStack(previewElements.isEmpty() ? Items.LAVA_BUCKET : previewElements.get(0));
        double temp = this.buildConfig().getTemperature(this.minecraft.player, stack);
        return Stream.of(TooltipHandler.getItemTempSectionTitle(slots), TooltipHandler.getItemTempTooltip(temp, trait))
                     .map(line -> (Tooltip) new ClientConditionalTooltip(line, font, false, null)).collect(Collectors.toList());
    }

    private boolean hasSingleRequirement()
    {   return original.item().exclusions().isEmpty() && original.item().requirements().size() <= 1;
    }

    @Override
    protected ItemTempData buildConfig()
    {
        NegatableList<ItemRequirement> item = original.item();
        if (this.hasSingleRequirement())
        {
            ItemRequirement requirement = item.first().orElse(ItemRequirement.NONE);
            NegatableList<Either<ITag<Item>, Item>> targets = this.getTargets();
            item = targets.isEmpty() ? new NegatableList<>()
                 : new NegatableList<>(new ItemRequirement(targets, requirement.count(), requirement.durability(), requirement.enchantments(),
                                                           requirement.potion(), nbt, requirement.predicate()));
        }
        return new ItemTempData(item, slots, temperature, trait, maxEffect, maxTemp, minTemp, original.entityRequirement(), original.attributeModifiers(),
                                original.immuneTempModifiers(), hideIfUnmet, original.requiredMods());
    }
}
