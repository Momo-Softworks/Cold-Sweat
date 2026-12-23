package com.momosoftworks.coldsweat.data.codec.configuration;

import com.momosoftworks.coldsweat.util.math.CSMath;
import java.util.stream.Collectors;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.ConfiguredInsulation;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.config.legacy.LegacyInsulation;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.RequirementHolder;
import com.momosoftworks.coldsweat.data.codec.requirement.EntityRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.NbtRequirement;
import com.momosoftworks.coldsweat.data.codec.util.AttributeModifierMap;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.IFormattableTextComponent;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Stream;

public class InsulatorData extends ConfigData implements RequirementHolder
{
    final NegatableList<ItemRequirement> item;
    final Insulation.Slot slot;
    final int slots;
    List<ConfiguredInsulation> insulation;
    final NegatableList<EntityRequirement> entity;
    final ValueGetter<Boolean> hideIfUnmet;
    final Optional<HintText> hint;
    boolean legacy = false;
    @Nullable
    LegacyInsulation.Effects legacyEffects;
    @Nullable
    ResourceLocation sourceId;

    public InsulatorData(NegatableList<ItemRequirement> item, Insulation.Slot slot, int slots,
                         List<ConfiguredInsulation> insulation, NegatableList<EntityRequirement> entity,
                         ValueGetter<Boolean> hideIfUnmet, Optional<HintText> hint, NegatableList<String> requiredMods)
    {
        super(requiredMods);
        if (slot == Insulation.Slot.ITEM && slots < 1)
        {   ColdSweat.LOGGER.warn("Sewable insulators must occupy at least 1 slot (got {}); using 1 instead", slots);
            slots = 1;
        }
        this.item = item;
        this.slot = slot;
        this.slots = Math.max(0, slots);
        this.insulation = insulation.stream().filter(insul -> insul.getAmount() != 0).collect(Collectors.toList());
        this.insulation.forEach(insul -> insul.setInsulatorParent(this));
        this.entity = entity;
        this.hideIfUnmet = hideIfUnmet;
        this.hint = hint;
    }

    public InsulatorData(NegatableList<ItemRequirement> item, Insulation.Slot slot, int slots, List<ConfiguredInsulation> insulation,
                         NegatableList<EntityRequirement> entity, ValueGetter<Boolean> hideIfUnmet, Optional<HintText> hint)
    {
        this(item, slot, slots, insulation, entity, hideIfUnmet, hint, new NegatableList<>());
    }

    public InsulatorData(ItemRequirement item, Insulation.Slot slot, int slots, List<ConfiguredInsulation> insulation)
    {   this(new NegatableList<>(item), slot, slots, insulation, new NegatableList<>(), ValueGetter.constant(false), Optional.empty());
    }

    /**
     * Resolves the JSON format's optional and legacy values.
     * @param insulation The insulation, on the right if it was in the legacy format
     */
    private InsulatorData(NegatableList<ItemRequirement> item, Insulation.Slot slot, Either<List<ConfiguredInsulation>, List<ConfiguredInsulation>> insulation,
                          Optional<Integer> slots, Optional<Boolean> fillSlots, NegatableList<EntityRequirement> entity,
                          Optional<AttributeModifierMap> attributes, Optional<Map<ResourceLocation, Double>> immuneTempModifiers,
                          ValueGetter<Boolean> hideIfUnmet, Optional<HintText> hint)
    {
        this(item, slot, slots.orElseGet(() -> insulation.map(
                // Armor with only legacy effects occupies no slots
                current -> slot == Insulation.Slot.ARMOR && (current.isEmpty() || !fillSlots.orElse(true)) ? 0 : 1,
                legacy -> LegacyInsulation.getSlots(legacy, fillSlots.orElse(true), slot))),
             insulation.map(current -> current, legacy -> legacy), entity, hideIfUnmet, hint);
        this.legacy = insulation.right().isPresent() || fillSlots.isPresent();
        this.setLegacyEffects(new LegacyInsulation.Effects(attributes.orElseGet(AttributeModifierMap::new), immuneTempModifiers.orElseGet(HashMap::new)));
    }

    public NegatableList<ItemRequirement> item()
    {   return item;
    }
    public Insulation.Slot slot()
    {   return slot;
    }
    public int slots()
    {   return slots;
    }
    public List<ConfiguredInsulation> insulation()
    {   return insulation;
    }
    public NegatableList<EntityRequirement> entity()
    {   return entity;
    }
    public ValueGetter<Boolean> hideIfUnmet()
    {   return hideIfUnmet;
    }
    public boolean hideIfUnmet(ItemStack stack)
    {   return hideIfUnmet.get(CSMath.mapOf("item", stack));
    }
    public Optional<HintText> hint()
    {   return hint;
    }

    public boolean isLegacy()
    {   return legacy;
    }

    public Optional<LegacyInsulation.Effects> legacyEffects()
    {   return Optional.ofNullable(legacyEffects);
    }

    public void setLegacyEffects(@Nullable LegacyInsulation.Effects legacyEffects)
    {   this.legacyEffects = legacyEffects == null || legacyEffects.isEmpty() ? null : legacyEffects;
    }

    public Optional<ResourceLocation> sourceId()
    {   return Optional.ofNullable(sourceId);
    }

    public void setSourceId(@Nullable ResourceLocation sourceId)
    {   this.sourceId = sourceId;
    }

    // Legacy format is tried first, so the current format's error is the one reported
    private static final Codec<Either<List<ConfiguredInsulation>, List<ConfiguredInsulation>>> INSULATION_CODEC =
            Codec.either(LegacyInsulation.CODEC, ExtraCodecs.singleOrList(ConfiguredInsulation.CODEC))
                 .xmap(Either::swap, Either::swap);

    public static final Codec<InsulatorData> CODEC = createCodec(RecordCodecBuilder.mapCodec(instance -> instance.group(
            NegatableList.codec(ItemRequirement.CODEC).optionalFieldOf("item", new NegatableList<>()).forGetter(InsulatorData::item),
            Insulation.Slot.CODEC.fieldOf("type").forGetter(InsulatorData::slot),
            ExtraCodecs.strictOptionalField(INSULATION_CODEC, "insulation", Either.left(Arrays.asList())).forGetter(data -> Either.left(data.insulation())),
            Codec.INT.optionalFieldOf("slots").forGetter(data -> Optional.of(data.slots())),
            // Legacy; replaced by "slots"
            LegacyInsulation.FILL_SLOTS_CODEC.optionalFieldOf("fill_slots").forGetter(data -> Optional.empty()),
            NegatableList.codec(EntityRequirement.getCodec()).optionalFieldOf("entity", new NegatableList<>()).forGetter(InsulatorData::entity),
            // Legacy; migrated into an inline insulation type
            AttributeModifierMap.CODEC.optionalFieldOf("attributes").forGetter(data -> data.legacyEffects().map(LegacyInsulation.Effects::attributes).filter(map -> !map.isEmpty())),
            Codec.unboundedMap(ResourceLocation.CODEC, ExtraCodecs.DOUBLE).optionalFieldOf("immune_temp_modifiers").forGetter(data -> data.legacyEffects().map(LegacyInsulation.Effects::immuneTempModifiers).filter(map -> !map.isEmpty())),
            ValueGetter.optionalFieldCodec("hide_if_unmet", Codec.BOOL, false).forGetter(InsulatorData::hideIfUnmet),
            HintText.CODEC.optionalFieldOf("hint").forGetter(InsulatorData::hint)
    ).apply(instance, InsulatorData::new)));

    /**
     * Format: {@code ["item_id", "type", amount, cells, *slots, *"{nbt}"]}. Slots defaults to the number of cells.<br>
     * Also reads the legacy format (see {@link LegacyInsulation.Toml})
     */
    public static Codec<InsulatorData> tomlCodec(Insulation.Slot slot)
    {
        // Only one type of insulation can be written
        Function<InsulatorData, ConfiguredInsulation> insulationGetter = data -> data.insulation().get(0);
        Function<InsulatorData, Integer> cellGetter = data -> Collections.frequency(data.insulation(), insulationGetter.apply(data));

        Codec<InsulatorData> codec = TomlCodec.create(instance -> instance.group(
                TomlCodec.element(ConfigHelper.ITEM_LIST_CODEC, "item_id").forGetter(data -> data.item().merge(ItemRequirement::items)),
                TomlCodec.element(ExtraCodecs.COLD_SWEAT_LOCATION, "type").forGetter(insulationGetter.andThen(ConfiguredInsulation::getTypeId)),
                TomlCodec.element(ExtraCodecs.DOUBLE, "amount").forGetter(insulationGetter.andThen(ConfiguredInsulation::getAmount)),
                TomlCodec.element(Codec.intRange(1, Integer.MAX_VALUE), "cells").forGetter(cellGetter),
                TomlCodec.optionalElement(Codec.INT, "slots").forGetter(data -> Optional.of(data.slots()).filter(slots -> !slots.equals(cellGetter.apply(data)))),
                TomlCodec.optionalElement(TomlCodec.NBT, "nbt", new CompoundNBT()).forGetter(insulationGetter.andThen(ConfiguredInsulation::getNBT))
        ).apply(instance, (items, type, amount, cells, slots, nbt) ->
        {
            // Each cell is its own piece of insulation
            List<ConfiguredInsulation> insulation = Stream.generate(() -> new ConfiguredInsulation(type, amount, nbt.copy())).limit(cells).collect(Collectors.toList());
            return new InsulatorData(new ItemRequirement(items, NbtRequirement.NONE), slot, slots.orElse(cells), insulation);
        }));

        return TomlCodec.withLegacy(codec, LegacyInsulation.Toml.CODEC.flatMap(legacy -> legacy.toInsulator(slot)));
    }

    @Override
    public Codec<InsulatorData> getCodec()
    {   return CODEC;
    }

    public int getCellCount()
    {   return insulation.stream().filter(ConfiguredInsulation::isRendered).mapToInt(insul -> (int) Math.ceil(Math.abs(insul.getAmount()))).sum();
    }

    public boolean hasRenderedInsulation()
    {   return insulation.stream().anyMatch(ConfiguredInsulation::isRendered);
    }

    public List<InsulationContext> createTooltipContexts(@Nullable LivingEntity entity, ItemStack holder, @Nullable ItemStack insulatorItem)
    {
        List<InsulationContext> contexts = new ArrayList<>();
        for (ConfiguredInsulation configured : insulation)
        {   contexts.add(new InsulationContext(entity, holder, insulatorItem, null, configured.createInstance()));
        }
        return contexts;
    }

    @Override
    public boolean test(ItemStack stack)
    {   return item.test(rq -> rq.test(stack, true));
    }

    @Override
    public boolean test(Entity entity)
    {   return entity == null || this.entity.test(rq -> rq.test(entity));
    }

    public boolean migrateLegacyEffects(ResourceLocation typeId)
    {
        if (legacyEffects == null) return false;
        ConfiguredInsulation configured = new ConfiguredInsulation(legacyEffects.toInsulationType(typeId), 1, new CompoundNBT());
        configured.setInsulatorParent(this);
        List<ConfiguredInsulation> migrated = new ArrayList<>(insulation);
        migrated.add(configured);
        this.insulation = new ArrayList<>(migrated);
        this.legacyEffects = null;
        return true;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        InsulatorData that = (InsulatorData) obj;
        return super.equals(obj)
            && slot == that.slot
            && slots == that.slots
            && insulation.equals(that.insulation)
            && item.equals(that.item)
            && entity.equals(that.entity)
            && Objects.equals(legacyEffects, that.legacyEffects);
    }

    public static class HintText
    {
        private final Optional<String> key;
        private final Optional<String> text;

        public HintText(Optional<String> key, Optional<String> text)
        {   this.key = key;
            this.text = text;
        }

        public Optional<String> key()
        {   return key;
        }
        public Optional<String> text()
        {   return text;
        }

        public static final Codec<HintText> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.optionalFieldOf("key").forGetter(HintText::key),
                Codec.STRING.optionalFieldOf("text").forGetter(HintText::text)
        ).apply(instance, HintText::new));

        public IFormattableTextComponent getText()
        {   return key.<IFormattableTextComponent>map(TranslationTextComponent::new).orElse(text.map(StringTextComponent::new).orElse(new StringTextComponent("")));
        }

        @Override
        public boolean equals(Object other)
        {
            if (this == other) return true;
            if (!(other instanceof HintText)) return false;
            HintText that = (HintText) other;
            return Objects.equals(key, that.key) && Objects.equals(text, that.text);
        }

        @Override
        public int hashCode()
        {   return Objects.hash(key, text);
        }
    }
}
