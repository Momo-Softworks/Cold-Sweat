package com.momosoftworks.coldsweat.data.codec.configuration;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.ConfiguredInsulation;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.RequirementHolder;
import com.momosoftworks.coldsweat.data.codec.requirement.EntityRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.NbtRequirement;
import com.momosoftworks.coldsweat.data.codec.util.AttributeModifierMap;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import com.momosoftworks.coldsweat.util.serialization.NBTHelper;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.tags.ITag;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.IFormattableTextComponent;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.entity.ai.attributes.Attribute;
import net.minecraft.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.*;
import java.util.stream.Collectors;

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
    LegacyEffects legacyEffects;
    @Nullable
    ResourceLocation sourceId;

    public InsulatorData(NegatableList<ItemRequirement> item, Insulation.Slot slot, int slots,
                         List<ConfiguredInsulation> insulation, NegatableList<EntityRequirement> entity,
                         ValueGetter<Boolean> hideIfUnmet, Optional<HintText> hint, NegatableList<String> requiredMods)
    {
        super(requiredMods);
        this.item = item;
        this.slot = slot;
        this.slots = slots;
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

    // Decodes by the input's shape, so errors in the values are reported instead of "not a list"
    private static <T> Codec<List<T>> singleOrList(Codec<T> codec)
    {
        Codec<List<T>> listCodec = codec.listOf();
        return new Codec<List<T>>()
        {
            @Override
            public <O> DataResult<Pair<List<T>, O>> decode(DynamicOps<O> ops, O input)
            {
                return ops.getStream(input).result().isPresent()
                       ? listCodec.decode(ops, input)
                       : codec.decode(ops, input).map(pair -> pair.mapFirst(Arrays::asList));
            }

            @Override
            public <O> DataResult<O> encode(List<T> input, DynamicOps<O> ops, O prefix)
            {   return input.size() == 1 ? codec.encode(input.get(0), ops, prefix) : listCodec.encode(input, ops, prefix);
            }
        };
    }

    // Legacy format is tried first, so the current format's error is the one reported
    private static final Codec<Either<List<ConfiguredInsulation>, List<Either<LegacyStatic, LegacyAdaptive>>>> INSULATION_CODEC =
            Codec.either(singleOrList(Codec.either(LegacyStatic.CODEC, LegacyAdaptive.CODEC)), singleOrList(ConfiguredInsulation.CODEC))
                 .xmap(Either::swap, Either::swap);

    public static final Codec<InsulatorData> CODEC = createCodec(RecordCodecBuilder.mapCodec(instance -> instance.group(
            NegatableList.codec(ItemRequirement.CODEC).optionalFieldOf("item", new NegatableList<>()).forGetter(InsulatorData::item),
            Insulation.Slot.CODEC.fieldOf("type").forGetter(InsulatorData::slot),
            // Strict, so invalid insulation is reported instead of silently emptied
            ExtraCodecs.strictOptionalField(INSULATION_CODEC, "insulation", Either.left(Arrays.asList())).forGetter(data -> Either.left(data.insulation())),
            Codec.INT.optionalFieldOf("slots").forGetter(data -> Optional.of(data.slots())),
            // Legacy; replaced by "slots"
            ValueGetter.codec(Codec.BOOL, true).optionalFieldOf("fill_slots").forGetter(data -> Optional.empty()),
            NegatableList.codec(EntityRequirement.getCodec()).optionalFieldOf("entity", new NegatableList<>()).forGetter(InsulatorData::entity),
            // Legacy; migrated into an inline insulation type
            AttributeModifierMap.CODEC.optionalFieldOf("attributes").forGetter(data -> data.legacyEffects().map(LegacyEffects::attributes).filter(map -> !map.isEmpty())),
            Codec.unboundedMap(ResourceLocation.CODEC, ExtraCodecs.DOUBLE).optionalFieldOf("immune_temp_modifiers").forGetter(data -> data.legacyEffects().map(LegacyEffects::immuneTempModifiers).filter(map -> !map.isEmpty())),
            ValueGetter.optionalFieldCodec("hide_if_unmet", Codec.BOOL, false).forGetter(InsulatorData::hideIfUnmet),
            HintText.CODEC.optionalFieldOf("hint").forGetter(InsulatorData::hint)
    ).apply(instance, InsulatorData::decode)));

    private static InsulatorData decode(NegatableList<ItemRequirement> item, Insulation.Slot slot,
                                        Either<List<ConfiguredInsulation>, List<Either<LegacyStatic, LegacyAdaptive>>> insulation,
                                        Optional<Integer> slots, Optional<ValueGetter<Boolean>> fillSlotsGetter,
                                        NegatableList<EntityRequirement> entity, Optional<AttributeModifierMap> attributes,
                                        Optional<Map<ResourceLocation, Double>> immuneTempModifiers, ValueGetter<Boolean> hideIfUnmet,
                                        Optional<HintText> hint)
    {
        boolean isArmor = slot == Insulation.Slot.ARMOR;
        Optional<Boolean> fillSlots = fillSlotsGetter.map(getter ->
        {
            if (getter.type() != ValueGetter.Type.CONSTANT)
            {   ColdSweat.LOGGER.warn("Insulator \"fill_slots\" no longer supports dynamic values; it will be evaluated without an item: {}", getter.path());
            }
            return getter.get(CSMath.mapOf());
        });

        List<ConfiguredInsulation> entries;
        int slotCount;
        boolean legacy = fillSlots.isPresent();
        if (insulation.right().isPresent())
        {
            List<ConfiguredInsulation> pieces = new ArrayList<>();
            for (Either<LegacyStatic, LegacyAdaptive> value : insulation.right().get())
            {   pieces.addAll(value.map(stat -> fromLegacyStatic(stat.cold(), stat.heat()),
                                        adapt -> fromLegacyAdaptive(adapt.value(), adapt.speed())));
            }
            entries = pieces;
            slotCount = slots.orElseGet(() -> legacySlots(pieces, fillSlots.orElse(true), isArmor));
            legacy = true;
        }
        else
        {
            entries = insulation.left().orElse(Arrays.asList());
            // Armor with only legacy effects occupies no slots
            slotCount = slots.orElseGet(() -> isArmor && (entries.isEmpty() || fillSlots.isPresent() && !fillSlots.get()) ? 0 : 1);
        }

        InsulatorData data = new InsulatorData(item, slot, validateSlots(slotCount, slot), entries, entity, hideIfUnmet, hint);
        data.legacy = legacy;
        LegacyEffects effects = new LegacyEffects(attributes.orElseGet(AttributeModifierMap::new), immuneTempModifiers.orElseGet(HashMap::new));
        if (!effects.isEmpty())
        {   data.legacyEffects = effects;
        }
        return data;
    }

    private static int validateSlots(int slots, Insulation.Slot slot)
    {
        if (slot == Insulation.Slot.ITEM && slots < 1)
        {   ColdSweat.LOGGER.warn("Sewable insulators must occupy at least 1 slot (got {}); using 1 instead", slots);
            return 1;
        }
        return Math.max(0, slots);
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

    public Optional<LegacyEffects> legacyEffects()
    {   return Optional.ofNullable(legacyEffects);
    }

    public void setLegacyEffects(@Nullable LegacyEffects legacyEffects)
    {   this.legacyEffects = legacyEffects == null || legacyEffects.isEmpty() ? null : legacyEffects;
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

    public Optional<ResourceLocation> sourceId()
    {   return Optional.ofNullable(sourceId);
    }

    public void setSourceId(@Nullable ResourceLocation sourceId)
    {   this.sourceId = sourceId;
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

    @Nullable
    public static InsulatorData fromToml(List<?> entry, Insulation.Slot slot)
    {
        if (entry.size() < 3)
        {   ColdSweat.LOGGER.error("Error parsing {} insulator config: not enough arguments", slot.getSerializedName());
            return null;
        }
        NegatableList<Either<ITag<Item>, Item>> items = ConfigHelper.getItems((String) entry.get(0));
        if (items.isEmpty())
        {   return null;
        }

        // Current format: ["item_id", "type", amount, cells, *slots, *"{nbt}"]
        if (entry.get(1) instanceof String)
        {   return fromTomlEntry(entry, items, slot);
        }

        // Legacy format: ["item_id", cold, heat, *"static"/"adaptive", *"{nbt}", *fillSlots]
        List<ConfiguredInsulation> legacyInsulation = fromLegacyToml(entry);
        if (legacyInsulation == null)
        {   ColdSweat.LOGGER.error("Error parsing {} insulator config: invalid insulation values: {}", slot.getSerializedName(), entry);
            return null;
        }

        CompoundNBT tag = entry.size() > 4 ? NBTHelper.parseCompoundNbt((String) entry.get(4)) : new CompoundNBT();
        boolean fillSlots = entry.size() <= 5 || (Boolean) entry.get(5);
        int slots = validateSlots(legacySlots(legacyInsulation, fillSlots, slot == Insulation.Slot.ARMOR), slot);

        ItemRequirement itemRequirement = new ItemRequirement(items, new NbtRequirement(tag));

        InsulatorData result = new InsulatorData(new NegatableList<>(itemRequirement), slot, slots, legacyInsulation, new NegatableList<>(),
                                                 ValueGetter.constant(false), Optional.empty());
        result.setConfigType(Type.TOML);
        return result;
    }

    @Nullable // Returns null if cold/heat values are invalid
    public static List<ConfiguredInsulation> fromLegacyToml(List<?> entry)
    {
        if (entry.size() > 3 && "adaptive".equals(entry.get(3)))
        {
            if (!(entry.get(1) instanceof Number) || !(entry.get(2) instanceof Number))
            {   return null;
            }
            Number speed = (Number) entry.get(2);
            Number value = (Number) entry.get(1);
            return fromLegacyAdaptive(value.doubleValue(), speed.doubleValue());
        }
        List<Number> coldValues = legacyValues(entry.get(1));
        List<Number> heatValues = legacyValues(entry.get(2));
        if (coldValues == null || heatValues == null)
        {   return null;
        }
        // Combine lists of cold & hot insulation
        List<LegacyStatic> coldList = coldValues.stream().map(val -> new LegacyStatic(val.doubleValue(), 0)).collect(Collectors.toList());
        List<LegacyStatic> hotList = heatValues.stream().map(val -> new LegacyStatic(0, val.doubleValue())).collect(Collectors.toList());
        List<ConfiguredInsulation> pieces = new ArrayList<>();
        for (LegacyStatic value : combineLegacy(coldList, hotList))
        {   pieces.addAll(fromLegacyStatic(value.cold(), value.heat()));
        }
        return pieces;
    }

    @Nullable
    private static List<Number> legacyValues(Object value)
    {
        if (value instanceof Number)
        {
            Number number = (Number) value;
            return Arrays.asList(number);
        }
        if (value instanceof List && ((List<?>) value).stream().allMatch(val -> val instanceof Number))
        {
            List<?> list = (List<?>) value;
            return (List<Number>) list;
        }
        return null;
    }

    @Nullable
    private static InsulatorData fromTomlEntry(List<?> entry, NegatableList<Either<ITag<Item>, Item>> items, Insulation.Slot slot)
    {
        if (entry.size() < 4 || !(entry.get(2) instanceof Number) || !(entry.get(3) instanceof Number))
        {   ColdSweat.LOGGER.error("Error parsing {} insulator config: expected [\"item_id\", \"type\", amount, cells, *slots, *\"{nbt}\"], got {}", slot.getSerializedName(), entry);
            return null;
        }
        Number cellCount = (Number) entry.get(3);
        Number amount = (Number) entry.get(2);
        String typeName = (String) entry.get(1);
        ResourceLocation type = ResourceLocation.tryParse(typeName.contains(":") ? typeName : ColdSweat.MOD_ID + ":" + typeName);
        int cells = cellCount.intValue();
        if (type == null || cells < 1)
        {   ColdSweat.LOGGER.error("Error parsing {} insulator config: invalid insulation type or cell count: {}", slot.getSerializedName(), entry);
            return null;
        }
        int slots = entry.size() > 4 ? ((Number) entry.get(4)).intValue() : cells;
        CompoundNBT nbt = entry.size() > 5 ? NBTHelper.parseCompoundNbt((String) entry.get(5)) : new CompoundNBT();

        // Each cell is its own piece of insulation
        List<ConfiguredInsulation> insulation = new ArrayList<>();
        for (int i = 0; i < cells; i++)
        {   insulation.add(new ConfiguredInsulation(type, amount.doubleValue(), nbt.copy()));
        }
        InsulatorData result = new InsulatorData(new NegatableList<>(new ItemRequirement(items, new NbtRequirement(new CompoundNBT()))), slot,
                                                 validateSlots(slots, slot), insulation, new NegatableList<>(),
                                                 ValueGetter.constant(false), Optional.empty());
        result.setConfigType(Type.TOML);
        return result;
    }

    private static final ResourceLocation COLD = new ResourceLocation(ColdSweat.MOD_ID, "cold");
    private static final ResourceLocation HEAT = new ResourceLocation(ColdSweat.MOD_ID, "heat");
    private static final ResourceLocation NEUTRAL = new ResourceLocation(ColdSweat.MOD_ID, "neutral");
    private static final ResourceLocation ADAPTIVE = new ResourceLocation(ColdSweat.MOD_ID, "adaptive");

    private static class LegacyStatic
    {
        private final double cold;
        private final double heat;

        LegacyStatic(double cold, double heat)
        {   this.cold = cold;
            this.heat = heat;
        }

        public double cold()
        {   return cold;
        }
        public double heat()
        {   return heat;
        }

        static final Codec<LegacyStatic> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ExtraCodecs.DOUBLE.fieldOf("cold").forGetter(LegacyStatic::cold),
                ExtraCodecs.DOUBLE.fieldOf("heat").forGetter(LegacyStatic::heat)
        ).apply(instance, LegacyStatic::new));

        @Override
        public boolean equals(Object other)
        {
            if (this == other) return true;
            if (!(other instanceof LegacyStatic)) return false;
            LegacyStatic that = (LegacyStatic) other;
            return cold == that.cold && heat == that.heat;
        }

        @Override
        public int hashCode()
        {   return Objects.hash(cold, heat);
        }
    }

    private static class LegacyAdaptive
    {
        private final double value;
        private final double speed;

        LegacyAdaptive(double value, double speed)
        {   this.value = value;
            this.speed = speed;
        }

        public double value()
        {   return value;
        }
        public double speed()
        {   return speed;
        }

        static final Codec<LegacyAdaptive> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ExtraCodecs.DOUBLE.fieldOf("value").forGetter(LegacyAdaptive::value),
                ExtraCodecs.DOUBLE.fieldOf("adapt_speed").forGetter(LegacyAdaptive::speed)
        ).apply(instance, LegacyAdaptive::new));

        @Override
        public boolean equals(Object other)
        {
            if (this == other) return true;
            if (!(other instanceof LegacyAdaptive)) return false;
            LegacyAdaptive that = (LegacyAdaptive) other;
            return value == that.value && speed == that.speed;
        }

        @Override
        public int hashCode()
        {   return Objects.hash(value, speed);
        }
    }

    public static List<ConfiguredInsulation> fromLegacyStatic(double cold, double heat)
    {
        double neutral = cold > 0 == heat > 0 ? CSMath.minAbs(cold, heat) : 0;
        cold -= neutral;
        heat -= neutral;
        List<ConfiguredInsulation> insulation = new ArrayList<>();
        // A legacy cell was 2 points of cold or heat, or 1 point of each
        if (cold != 0) insulation.add(new ConfiguredInsulation(COLD, cold / 2));
        if (neutral != 0) insulation.add(new ConfiguredInsulation(NEUTRAL, neutral));
        if (heat != 0) insulation.add(new ConfiguredInsulation(HEAT, heat / 2));
        return insulation;
    }

    public static List<ConfiguredInsulation> fromLegacyAdaptive(double value, double speed)
    {
        CompoundNBT nbt = new CompoundNBT();
        nbt.putDouble("adaptation_speed", speed);
        return value == 0 ? Arrays.asList() : Arrays.asList(new ConfiguredInsulation(ADAPTIVE, value / 2, nbt));
    }

    public static int legacySlots(List<ConfiguredInsulation> pieces, boolean fillSlots, boolean isArmor)
    {
        if (!fillSlots) return isArmor ? 0 : 1;
        return pieces.stream().mapToInt(insul -> (int) Math.ceil(Math.abs(insul.getAmount()))).sum();
    }

    private static List<LegacyStatic> combineLegacy(List<LegacyStatic> list1, List<LegacyStatic> list2)
    {
        List<LegacyStatic> combined = new ArrayList<>();
        List<LegacyStatic> remaining = new ArrayList<>(list2);
        for (LegacyStatic ins1 : list1)
        {
            boolean matched = false;
            for (int i = 0; i < remaining.size(); i++)
            {
                LegacyStatic ins2 = remaining.get(i);
                double cold = ins1.cold() > 0 && ins2.heat() > 0 ? ins1.cold() : ins1.heat() > 0 && ins2.cold() > 0 ? ins2.cold() : 0;
                double heat = ins1.cold() > 0 && ins2.heat() > 0 ? ins2.heat() : ins1.heat() > 0 && ins2.cold() > 0 ? ins1.heat() : 0;
                if (cold == 0) continue;
                double min = Math.min(cold, heat);
                combined.add(new LegacyStatic(min, min));
                if (cold > min) combined.add(new LegacyStatic(cold - min, 0));
                if (heat > min) combined.add(new LegacyStatic(0, heat - min));
                remaining.remove(i);
                matched = true;
                break;
            }
            if (!matched) combined.add(ins1);
        }
        combined.addAll(remaining);
        combined.removeIf(ins -> ins.cold() == 0 && ins.heat() == 0);
        return combined;
    }

    @Override
    public Codec<InsulatorData> getCodec()
    {   return CODEC;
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

    public static class LegacyEffects
    {
        private final AttributeModifierMap attributes;
        private final Map<ResourceLocation, Double> immuneTempModifiers;

        public LegacyEffects(AttributeModifierMap attributes, Map<ResourceLocation, Double> immuneTempModifiers)
        {   this.attributes = attributes;
            this.immuneTempModifiers = immuneTempModifiers;
        }

        public AttributeModifierMap attributes()
        {   return attributes;
        }
        public Map<ResourceLocation, Double> immuneTempModifiers()
        {   return immuneTempModifiers;
        }

        public boolean isEmpty()
        {   return attributes.isEmpty() && immuneTempModifiers.isEmpty();
        }

        public InsulationTypeData toInsulationType(ResourceLocation id)
        {
            Map<Attribute, List<InsulationTypeData.Modifier>> modifiers = new HashMap<>();
            attributes.getMap().forEach((attribute, modifier) ->
            {
                // Unknown attributes decode as null
                if (attribute == null) return;
                modifiers.computeIfAbsent(attribute, key -> new ArrayList<>())
                         .add(new InsulationTypeData.Modifier(modifier.getOperation(), ValueGetter.constant(modifier.getAmount()), Optional.of(modifier.getName())));
            });
            Map<ResourceLocation, ValueGetter<Double>> immunities = new HashMap<>();
            immuneTempModifiers.forEach((tempModifier, immunity) -> immunities.put(tempModifier, ValueGetter.constant(immunity)));
            InsulationTypeData type = new InsulationTypeData(0, false, new CompoundNBT(), modifiers, immunities, CSMath.mapOf());
            type.setId(id);
            return type;
        }

        @Override
        public boolean equals(Object other)
        {
            if (this == other) return true;
            if (!(other instanceof LegacyEffects)) return false;
            LegacyEffects that = (LegacyEffects) other;
            return Objects.equals(attributes, that.attributes) && Objects.equals(immuneTempModifiers, that.immuneTempModifiers);
        }

        @Override
        public int hashCode()
        {   return Objects.hash(attributes, immuneTempModifiers);
        }
    }

    public static final class HintText
    {
        private final Optional<String> key;
        private final Optional<String> text;

        public static final Codec<HintText> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.optionalFieldOf("key").forGetter(HintText::key),
                Codec.STRING.optionalFieldOf("text").forGetter(HintText::text)
        ).apply(instance, HintText::new));

        public HintText(Optional<String> key, Optional<String> text)
        {
            this.key = key;
            this.text = text;
        }

        public Optional<String> key()
        {   return key;
        }

        public Optional<String> text()
        {   return text;
        }

        public IFormattableTextComponent getText()
        {   return key.<IFormattableTextComponent>map(TranslationTextComponent::new).orElse(text.map(StringTextComponent::new).orElse(new StringTextComponent("")));
        }
    }
}
