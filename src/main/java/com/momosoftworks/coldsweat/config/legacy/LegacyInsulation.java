package com.momosoftworks.coldsweat.config.legacy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Encoder;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.ConfiguredInsulation;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulationTypeData;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemComponentsRequirement;
import com.momosoftworks.coldsweat.data.codec.util.AttributeModifierMap;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;
import com.momosoftworks.coldsweat.data.codec.util.TomlOps;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Insulator formats from before insulation types were data-driven
 */
public class LegacyInsulation
{
    public static final Codec<List<ConfiguredInsulation>> CODEC = Codec.of(
            Encoder.error("Legacy insulation is read-only"),
            ExtraCodecs.singleOrList(Codec.either(Static.CODEC, Adaptive.CODEC)).map(
                    list -> list.stream().flatMap(value -> value.map(Static::toInsulation, Adaptive::toInsulation).stream()).toList()));

    public static final Codec<Boolean> FILL_SLOTS_CODEC = ValueGetter.codec(Codec.BOOL, true).xmap(getter ->
    {
        if (!getter.isConstant())
        {   ColdSweat.LOGGER.warn("Insulator \"fill_slots\" no longer supports dynamic values; it will be evaluated without an item: {}", getter.path());
        }
        return getter.get(Map.of());
    },
    ValueGetter::constant);

    /**
     * @return The number of slots occupied by the insulation, which depended on its amount
     */
    public static int getSlots(List<ConfiguredInsulation> insulation, boolean fillSlots, Insulation.Slot slot)
    {
        if (!fillSlots) return slot == Insulation.Slot.ARMOR ? 0 : 1;
        return insulation.stream().mapToInt(insul -> (int) Math.ceil(Math.abs(insul.getAmount()))).sum();
    }

    /**
     * Attributes and immunities were defined by the insulator, instead of its insulation types
     * @return Insulation with an inline type that has the given effects, or nothing if there are none
     */
    public static List<ConfiguredInsulation> fromEffects(AttributeModifierMap attributes, Map<ResourceLocation, Double> immuneTempModifiers)
    {
        Function<Map.Entry<Holder<Attribute>, AttributeModifier>, String> keyGetter = entry ->
        {   AttributeModifier modifier = entry.getValue();
            return String.join("|", entry.getKey().getRegisteredName(), modifier.operation().name(), "" + modifier.amount(), modifier.id().toString());
        };
        // Sorted, so the ID is the same on every load
        List<Map.Entry<Holder<Attribute>, AttributeModifier>> entries = attributes.getMap().entries().stream().sorted(Comparator.comparing(keyGetter)).toList();
        if (entries.isEmpty() && immuneTempModifiers.isEmpty()) return List.of();

        Map<Holder<Attribute>, List<InsulationTypeData.Modifier>> modifiers = new HashMap<>();
        entries.forEach(entry ->
        {   AttributeModifier modifier = entry.getValue();
            modifiers.computeIfAbsent(entry.getKey(), key -> new ArrayList<>())
                     .add(new InsulationTypeData.Modifier(modifier.operation(), ValueGetter.constant(modifier.amount()), Optional.of(modifier.id().toString())));
        });
        Map<ResourceLocation, ValueGetter<Double>> immunities = new HashMap<>();
        immuneTempModifiers.forEach((tempModifier, immunity) -> immunities.put(tempModifier, ValueGetter.constant(immunity)));

        InsulationTypeData type = new InsulationTypeData(0, false, new CompoundTag(), modifiers, immunities, Map.of());
        String contents = entries.stream().map(keyGetter).toList() + new TreeMap<>(immuneTempModifiers).toString();
        type.setId(ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "legacy_insulator/" + UUID.nameUUIDFromBytes(contents.getBytes(StandardCharsets.UTF_8))));
        return List.of(new ConfiguredInsulation(type, 1, new CompoundTag()));
    }

    /**
     * A legacy cell was 2 points of cold or heat, or 1 point of each
     */
    public record Static(double cold, double heat)
    {
        public static final Codec<Static> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ExtraCodecs.DOUBLE.fieldOf("cold").forGetter(Static::cold),
                ExtraCodecs.DOUBLE.fieldOf("heat").forGetter(Static::heat)
        ).apply(instance, Static::new));

        public List<ConfiguredInsulation> toInsulation()
        {
            double neutral = cold > 0 == heat > 0 ? CSMath.minAbs(cold, heat) : 0;
            return Stream.of(new ConfiguredInsulation(ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "cold"), (cold - neutral) / 2),
                             new ConfiguredInsulation(ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "neutral"), neutral),
                             new ConfiguredInsulation(ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "heat"), (heat - neutral) / 2))
                         .filter(insul -> insul.getAmount() != 0).toList();
        }
    }

    public record Adaptive(double value, double speed)
    {
        public static final Codec<Adaptive> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ExtraCodecs.DOUBLE.fieldOf("value").forGetter(Adaptive::value),
                ExtraCodecs.DOUBLE.fieldOf("adapt_speed").forGetter(Adaptive::speed)
        ).apply(instance, Adaptive::new));

        public List<ConfiguredInsulation> toInsulation()
        {
            CompoundTag nbt = new CompoundTag();
            nbt.putDouble("adaptation_speed", speed);
            return value == 0 ? List.of() : List.of(new ConfiguredInsulation(ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "adaptive"), value / 2, nbt));
        }
    }

    /**
     * Format: {@code ["item_id", cold, heat, *"static"/"adaptive", *"{nbt}", *fillSlots]}<br>
     * Cold and heat can be lists of numbers. For adaptive insulation, they are the amount and adaptation speed.
     */
    public record Toml(String items, List<Double> cold, List<Double> heat, String mode, ItemComponentsRequirement components, boolean fillSlots)
    {
        public static final Codec<Toml> CODEC = TomlCodec.create(instance -> instance.group(
                TomlCodec.element(Codec.STRING, "item_id").forGetter(Toml::items),
                TomlCodec.element(ExtraCodecs.singleOrList(ExtraCodecs.DOUBLE), "cold").forGetter(Toml::cold),
                TomlCodec.element(ExtraCodecs.singleOrList(ExtraCodecs.DOUBLE), "heat").forGetter(Toml::heat),
                TomlCodec.optionalElement(Codec.STRING, "mode", "static").forGetter(Toml::mode),
                TomlCodec.optionalElement(ItemComponentsRequirement.TOML_CODEC, "components", ItemComponentsRequirement.NONE).forGetter(Toml::components),
                TomlCodec.optionalElement(Codec.BOOL, "fill_slots", true).forGetter(Toml::fillSlots)
        ).apply(instance, Toml::new));

        public Toml
        {
            if (mode.equals("adaptive") && (cold.size() != 1 || heat.size() != 1))
            {   throw new IllegalArgumentException("Adaptive insulation can't have a list of values");
            }
        }

        public List<ConfiguredInsulation> toInsulation()
        {
            if (mode.equals("adaptive"))
            {   return new Adaptive(cold.get(0), heat.get(0)).toInsulation();
            }
            List<Static> values = new ArrayList<>();
            List<Double> unpairedHeat = new ArrayList<>(heat);
            for (double cold : this.cold)
            {
                // Pair each cold value with a heat value to make neutral insulation
                double heat = cold > 0 ? unpairedHeat.stream().filter(value -> value > 0).findFirst().orElse(0.0) : 0;
                unpairedHeat.remove(heat);
                double neutral = Math.max(0, Math.min(cold, heat));
                values.add(new Static(neutral, neutral));
                values.add(new Static(cold - neutral, heat - neutral));
            }
            unpairedHeat.forEach(heat -> values.add(new Static(0, heat)));
            return values.stream().flatMap(value -> value.toInsulation().stream()).toList();
        }

        public DataResult<InsulatorData> toInsulator(Insulation.Slot slot)
        {
            List<ConfiguredInsulation> insulation = this.toInsulation();
            return ConfigHelper.ITEM_LIST_CODEC.parse(TomlOps.INSTANCE, items).map(
                    items -> new InsulatorData(new ItemRequirement(items, components), slot, Optional.of(getSlots(insulation, fillSlots, slot)), insulation));
        }
    }
}
