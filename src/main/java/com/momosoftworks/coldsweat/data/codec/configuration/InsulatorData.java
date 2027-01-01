package com.momosoftworks.coldsweat.data.codec.configuration;

import java.util.stream.Collectors;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.ConfiguredInsulation;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.config.legacy.LegacyInsulation;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.RequirementHolder;
import com.momosoftworks.coldsweat.data.codec.requirement.EntityRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.NbtRequirement;
import com.momosoftworks.coldsweat.data.codec.util.AttributeModifierMap;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.RegistryList;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import com.momosoftworks.coldsweat.util.serialization.OptionalHolder;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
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
    // Empty if the slots depend on the amount of insulation
    final Optional<Integer> slots;
    final List<ConfiguredInsulation> insulation;
    final NegatableList<EntityRequirement> entity;
    final ValueGetter<Boolean> hideIfUnmet;
    final Optional<HintText> hint;
    boolean legacy = false;

    /**
     * @param slots The number of slots occupied, or empty to occupy one slot per cell of insulation
     */
    public InsulatorData(NegatableList<ItemRequirement> item, Insulation.Slot slot, Optional<Integer> slots,
                         List<ConfiguredInsulation> insulation, NegatableList<EntityRequirement> entity,
                         ValueGetter<Boolean> hideIfUnmet, Optional<HintText> hint, NegatableList<String> requiredMods)
    {
        super(requiredMods);
        int minSlots = slot == Insulation.Slot.ITEM ? 1 : 0;
        if (minSlots == 1 && slots.isPresent() && slots.get() < 1)
        {   ColdSweat.LOGGER.warn("Sewable insulators must occupy at least 1 slot (got {}); using 1 instead", slots.get());
        }
        this.item = item;
        this.slot = slot;
        this.slots = slots.map(count -> Math.max(minSlots, count));
        this.insulation = insulation.stream().filter(insul -> insul.getAmount() != 0).collect(Collectors.toList());
        this.insulation.forEach(insul -> insul.setInsulatorParent(this));
        this.entity = entity;
        this.hideIfUnmet = hideIfUnmet;
        this.hint = hint;
    }

    public InsulatorData(NegatableList<ItemRequirement> item, Insulation.Slot slot, Optional<Integer> slots, List<ConfiguredInsulation> insulation,
                         NegatableList<EntityRequirement> entity, ValueGetter<Boolean> hideIfUnmet, Optional<HintText> hint)
    {
        this(item, slot, slots, insulation, entity, hideIfUnmet, hint, new NegatableList<>());
    }

    public InsulatorData(ItemRequirement item, Insulation.Slot slot, Optional<Integer> slots, List<ConfiguredInsulation> insulation)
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
        this(item, slot, slots.isPresent() ? slots : insulation.map(
                // Legacy effects don't occupy slots
                current -> !fillSlots.orElse(true) ? Optional.of(LegacyInsulation.getSlots(current, false, slot))
                         : attributes.isPresent() || immuneTempModifiers.isPresent() ? Optional.of(getDefaultSlots(current, slot))
                         : Optional.empty(),
                legacy -> Optional.of(LegacyInsulation.getSlots(legacy, fillSlots.orElse(true), slot))),
             CSMath.append(insulation.map(current -> current, legacy -> legacy),
                           LegacyInsulation.fromEffects(attributes.orElseGet(AttributeModifierMap::new), immuneTempModifiers.orElseGet(HashMap::new))),
             entity, hideIfUnmet, hint);
        this.legacy = insulation.right().isPresent() || fillSlots.isPresent() || attributes.isPresent() || immuneTempModifiers.isPresent();
    }

    public NegatableList<ItemRequirement> item()
    {   return item;
    }
    public Insulation.Slot slot()
    {   return slot;
    }
    /**
     * @return The number of slots occupied by this insulator
     */
    public int slots()
    {   return slots.orElseGet(() -> getDefaultSlots(insulation, slot));
    }
    /**
     * @return The configured number of slots, or empty if it depends on the amount of insulation
     */
    public Optional<Integer> fixedSlots()
    {   return slots;
    }
    public static int getDefaultSlots(List<ConfiguredInsulation> insulation, Insulation.Slot slot)
    {   return Math.max(slot == Insulation.Slot.ITEM ? 1 : 0, insulation.size());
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

    // Legacy format is tried first, so the current format's error is the one reported
    private static final Codec<Either<List<ConfiguredInsulation>, List<ConfiguredInsulation>>> INSULATION_CODEC =
            Codec.either(LegacyInsulation.CODEC, ExtraCodecs.singleOrList(ConfiguredInsulation.CODEC))
                 .xmap(Either::swap, Either::swap);

    public static final Codec<InsulatorData> CODEC = createCodec(RecordCodecBuilder.create(instance -> instance.group(
            NegatableList.codec(ItemRequirement.CODEC).optionalFieldOf("item", new NegatableList<>()).forGetter(InsulatorData::item),
            Insulation.Slot.CODEC.fieldOf("type").forGetter(InsulatorData::slot),
            ExtraCodecs.strictOptionalField(INSULATION_CODEC, "insulation", Either.left(Arrays.asList())).forGetter(data -> Either.left(data.insulation())),
            Codec.INT.optionalFieldOf("slots").forGetter(InsulatorData::fixedSlots),
            // Legacy; replaced by "slots"
            LegacyInsulation.FILL_SLOTS_CODEC.optionalFieldOf("fill_slots").forGetter(data -> Optional.empty()),
            NegatableList.codec(EntityRequirement.getCodec()).optionalFieldOf("entity", new NegatableList<>()).forGetter(InsulatorData::entity),
            // Legacy; converted to an inline insulation type
            AttributeModifierMap.CODEC.optionalFieldOf("attributes").forGetter(data -> Optional.empty()),
            Codec.unboundedMap(ResourceLocation.CODEC, ExtraCodecs.DOUBLE).optionalFieldOf("immune_temp_modifiers").forGetter(data -> Optional.empty()),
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
                TomlCodec.element(ConfigHelper.ITEM_LIST_CODEC, "item_id").forGetter(data -> RegistryList.merge(data.item(), ItemRequirement::ids)),
                TomlCodec.element(ExtraCodecs.COLD_SWEAT_LOCATION, "type").forGetter(insulationGetter.andThen(ConfiguredInsulation::getTypeId)),
                TomlCodec.element(ExtraCodecs.DOUBLE, "amount").forGetter(insulationGetter.andThen(ConfiguredInsulation::getAmount)),
                TomlCodec.element(Codec.intRange(1, Integer.MAX_VALUE), "cells").forGetter(cellGetter),
                TomlCodec.optionalElement(Codec.INT, "slots").forGetter(InsulatorData::fixedSlots),
                TomlCodec.optionalElement(TomlCodec.NBT, "nbt", new CompoundNBT()).forGetter(insulationGetter.andThen(ConfiguredInsulation::getNBT))
        ).apply(instance, (items, type, amount, cells, slots, nbt) ->
        {
            // Each cell is its own piece of insulation
            List<ConfiguredInsulation> insulation = Stream.generate(() -> new ConfiguredInsulation(type, amount, nbt.copy())).limit(cells).collect(Collectors.toList());
            return new InsulatorData(new ItemRequirement(items, NbtRequirement.NONE), slot, slots, insulation);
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

    /**
     * Registers inline insulation types, and unloads the insulators that define them incorrectly
     */
    public static void validate(List<ConfigEntry<InsulatorData>> insulators)
    {
        // Inline type IDs, mapped to the insulator that defined them
        Map<ResourceLocation, String> inlineTypes = new HashMap<>();
        for (ConfigEntry<InsulatorData> entry : insulators)
        {
            InsulatorData insulator = entry.loaded().orElse(null);
            if (insulator == null || insulator.source() == Source.TOML) continue;
            String name = insulator.source() == Source.JSON ? "(config folder) " + insulator.sourceId() : insulator.sourceId();
            if (insulator.isLegacy())
            {
                String converted = CODEC.encodeStart(JsonOps.INSTANCE, insulator).result().map(Object::toString).orElse("?");
                ColdSweat.LOGGER.warn("Insulator {} uses the legacy format, and was converted to: {}", name, converted);
            }
            if (RegistryHelper.getItems(insulator.item()).isEmpty()) continue;
            if (!registerInlineInsulationTypes(insulator, name, inlineTypes))
            {   entry.unload();
                continue;
            }
            if (insulator.slot() != Insulation.Slot.CURIO && insulator.slots() > 0
            && !insulator.insulation().isEmpty() && !insulator.hasRenderedInsulation())
            {   ColdSweat.LOGGER.warn("Insulator {} occupies {} insulation slot(s), but none of its insulation is rendered, so its slots will appear empty. "
                                    + "Set \"render\" to true on one of its insulation types, or set \"slots\" to 0 (armor only)", name, insulator.slots());
            }
        }
    }

    /**
     * @return False if the insulator defines an invalid inline type, in which case none are registered
     */
    private static boolean registerInlineInsulationTypes(InsulatorData insulator, String name, Map<ResourceLocation, String> inlineTypes)
    {
        List<InsulationTypeData> defined = insulator.insulation().stream().map(ConfiguredInsulation::getTypeHolder)
                                                   .filter(OptionalHolder::isDirect).map(OptionalHolder::get).collect(Collectors.toList());
        if (defined.isEmpty()) return true;

        Map<ResourceLocation, InsulationTypeData> types = ConfigSettings.INSULATION_TYPES.get();
        Set<ResourceLocation> ids = new HashSet<>();
        for (InsulationTypeData type : defined)
        {
            ResourceLocation id = type.id();
            String error = !ids.add(id) ? "it is defined more than once in this insulator; reference it by ID instead"
                         // Insulators can share a type if their definitions are identical
                         : inlineTypes.containsKey(id) ? type.equals(types.get(id)) ? null : "it is already defined differently by insulator " + inlineTypes.get(id)
                         : types.containsKey(id) ? "an insulation type file with that ID already exists"
                         : null;
            if (error != null)
            {   ColdSweat.LOGGER.error("Skipping insulator {}: cannot register inline insulation type {}, because {}", name, id, error);
                return false;
            }
        }
        for (InsulationTypeData type : defined)
        {
            type.setConfigType(insulator.configType());
            type.setSource(insulator.source(), insulator.sourceId());
            types.put(type.id(), type);
            inlineTypes.put(type.id(), name);
        }
        return true;
    }

    @Override
    public boolean test(ItemStack stack)
    {   return item.test(rq -> rq.test(stack, true));
    }

    @Override
    public boolean test(Entity entity)
    {   return entity == null || this.entity.test(rq -> rq.test(entity));
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        InsulatorData that = (InsulatorData) obj;
        return super.equals(obj)
            && slot == that.slot
            && slots.equals(that.slots)
            && insulation.equals(that.insulation)
            && item.equals(that.item)
            && entity.equals(that.entity);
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
