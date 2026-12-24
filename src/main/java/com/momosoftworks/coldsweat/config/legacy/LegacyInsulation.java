package com.momosoftworks.coldsweat.config.legacy;

import java.util.stream.Collectors;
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
import com.momosoftworks.coldsweat.data.codec.requirement.NbtRequirement;
import com.momosoftworks.coldsweat.data.codec.util.AttributeModifierMap;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;
import com.momosoftworks.coldsweat.data.codec.util.TomlOps;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.ResourceLocation;
import net.minecraft.entity.ai.attributes.Attribute;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.registries.ForgeRegistries;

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
                    list -> list.stream().flatMap(value -> value.map(Static::toInsulation, Adaptive::toInsulation).stream()).collect(Collectors.toList())));

    public static final Codec<Boolean> FILL_SLOTS_CODEC = ValueGetter.codec(Codec.BOOL, true).xmap(getter ->
    {
        if (!getter.isConstant())
        {   ColdSweat.LOGGER.warn("Insulator \"fill_slots\" no longer supports dynamic values; it will be evaluated without an item: {}", getter.path());
        }
        return getter.get(CSMath.mapOf());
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
        Function<Map.Entry<Attribute, AttributeModifier>, String> keyGetter = entry ->
        {   AttributeModifier modifier = entry.getValue();
            return String.join("|", ForgeRegistries.ATTRIBUTES.getKey(entry.getKey()).toString(), modifier.getOperation().name(), "" + modifier.getAmount(), modifier.getName());
        };
        // Sorted, so the ID is the same on every load
        List<Map.Entry<Attribute, AttributeModifier>> entries = attributes.getMap().entries().stream().sorted(Comparator.comparing(keyGetter)).collect(Collectors.toList());
        if (entries.isEmpty() && immuneTempModifiers.isEmpty()) return Arrays.asList();

        Map<Attribute, List<InsulationTypeData.Modifier>> modifiers = new HashMap<>();
        entries.forEach(entry ->
        {   AttributeModifier modifier = entry.getValue();
            modifiers.computeIfAbsent(entry.getKey(), key -> new ArrayList<>())
                     .add(new InsulationTypeData.Modifier(modifier.getOperation(), ValueGetter.constant(modifier.getAmount()), Optional.of(modifier.getName())));
        });
        Map<ResourceLocation, ValueGetter<Double>> immunities = new HashMap<>();
        immuneTempModifiers.forEach((tempModifier, immunity) -> immunities.put(tempModifier, ValueGetter.constant(immunity)));

        InsulationTypeData type = new InsulationTypeData(0, false, new CompoundNBT(), modifiers, immunities, CSMath.mapOf());
        String contents = entries.stream().map(keyGetter).collect(Collectors.toList()) + new TreeMap<>(immuneTempModifiers).toString();
        type.setId(new ResourceLocation(ColdSweat.MOD_ID, "legacy_insulator/" + UUID.nameUUIDFromBytes(contents.getBytes(StandardCharsets.UTF_8))));
        return Arrays.asList(new ConfiguredInsulation(type, 1, new CompoundNBT()));
    }

    /**
     * A legacy cell was 2 points of cold or heat, or 1 point of each
     */
    public static class Static
    {
        private final double cold;
        private final double heat;

        public Static(double cold, double heat)
        {   this.cold = cold;
            this.heat = heat;
        }

        public double cold()
        {   return cold;
        }
        public double heat()
        {   return heat;
        }

        public static final Codec<Static> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ExtraCodecs.DOUBLE.fieldOf("cold").forGetter(Static::cold),
                ExtraCodecs.DOUBLE.fieldOf("heat").forGetter(Static::heat)
        ).apply(instance, Static::new));

        public List<ConfiguredInsulation> toInsulation()
        {
            double neutral = cold > 0 == heat > 0 ? CSMath.minAbs(cold, heat) : 0;
            return Stream.of(new ConfiguredInsulation(new ResourceLocation(ColdSweat.MOD_ID, "cold"), (cold - neutral) / 2),
                             new ConfiguredInsulation(new ResourceLocation(ColdSweat.MOD_ID, "neutral"), neutral),
                             new ConfiguredInsulation(new ResourceLocation(ColdSweat.MOD_ID, "heat"), (heat - neutral) / 2))
                         .filter(insul -> insul.getAmount() != 0).collect(Collectors.toList());
        }

        @Override
        public boolean equals(Object other)
        {
            if (this == other) return true;
            if (!(other instanceof Static)) return false;
            Static that = (Static) other;
            return cold == that.cold && heat == that.heat;
        }

        @Override
        public int hashCode()
        {   return Objects.hash(cold, heat);
        }
    }

    public static class Adaptive
    {
        private final double value;
        private final double speed;

        public Adaptive(double value, double speed)
        {   this.value = value;
            this.speed = speed;
        }

        public double value()
        {   return value;
        }
        public double speed()
        {   return speed;
        }

        public static final Codec<Adaptive> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ExtraCodecs.DOUBLE.fieldOf("value").forGetter(Adaptive::value),
                ExtraCodecs.DOUBLE.fieldOf("adapt_speed").forGetter(Adaptive::speed)
        ).apply(instance, Adaptive::new));

        public List<ConfiguredInsulation> toInsulation()
        {
            CompoundNBT nbt = new CompoundNBT();
            nbt.putDouble("adaptation_speed", speed);
            return value == 0 ? Arrays.asList() : Arrays.asList(new ConfiguredInsulation(new ResourceLocation(ColdSweat.MOD_ID, "adaptive"), value / 2, nbt));
        }

        @Override
        public boolean equals(Object other)
        {
            if (this == other) return true;
            if (!(other instanceof Adaptive)) return false;
            Adaptive that = (Adaptive) other;
            return value == that.value && speed == that.speed;
        }

        @Override
        public int hashCode()
        {   return Objects.hash(value, speed);
        }
    }

    /**
     * Format: {@code ["item_id", cold, heat, *"static"/"adaptive", *"{nbt}", *fillSlots]}<br>
     * Cold and heat can be lists of numbers. For adaptive insulation, they are the amount and adaptation speed.
     */
    public static class Toml
    {
        private final String items;
        private final List<Double> cold;
        private final List<Double> heat;
        private final String mode;
        private final CompoundNBT nbt;
        private final boolean fillSlots;

        public Toml(String items, List<Double> cold, List<Double> heat, String mode, CompoundNBT nbt, boolean fillSlots)
        {
            if (mode.equals("adaptive") && (cold.size() != 1 || heat.size() != 1))
            {   throw new IllegalArgumentException("Adaptive insulation can't have a list of values");
            }
            this.items = items;
            this.cold = cold;
            this.heat = heat;
            this.mode = mode;
            this.nbt = nbt;
            this.fillSlots = fillSlots;
        }

        public String items()
        {   return items;
        }
        public List<Double> cold()
        {   return cold;
        }
        public List<Double> heat()
        {   return heat;
        }
        public String mode()
        {   return mode;
        }
        public CompoundNBT nbt()
        {   return nbt;
        }
        public boolean fillSlots()
        {   return fillSlots;
        }

        public static final Codec<Toml> CODEC = TomlCodec.create(instance -> instance.group(
                TomlCodec.element(Codec.STRING, "item_id").forGetter(Toml::items),
                TomlCodec.element(ExtraCodecs.singleOrList(ExtraCodecs.DOUBLE), "cold").forGetter(Toml::cold),
                TomlCodec.element(ExtraCodecs.singleOrList(ExtraCodecs.DOUBLE), "heat").forGetter(Toml::heat),
                TomlCodec.optionalElement(Codec.STRING, "mode", "static").forGetter(Toml::mode),
                TomlCodec.optionalElement(TomlCodec.NBT, "nbt", new CompoundNBT()).forGetter(Toml::nbt),
                TomlCodec.optionalElement(Codec.BOOL, "fill_slots", true).forGetter(Toml::fillSlots)
        ).apply(instance, Toml::new));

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
            return values.stream().flatMap(value -> value.toInsulation().stream()).collect(Collectors.toList());
        }

        public DataResult<InsulatorData> toInsulator(Insulation.Slot slot)
        {
            List<ConfiguredInsulation> insulation = this.toInsulation();
            return ConfigHelper.ITEM_LIST_CODEC.parse(TomlOps.INSTANCE, items).map(
                    items -> new InsulatorData(new ItemRequirement(items, new NbtRequirement(nbt)), slot, Optional.of(getSlots(insulation, fillSlots, slot)), insulation));
        }

        @Override
        public boolean equals(Object other)
        {
            if (this == other) return true;
            if (!(other instanceof Toml)) return false;
            Toml that = (Toml) other;
            return Objects.equals(items, that.items) && Objects.equals(cold, that.cold) && Objects.equals(heat, that.heat) && Objects.equals(mode, that.mode) && Objects.equals(nbt, that.nbt) && fillSlots == that.fillSlots;
        }

        @Override
        public int hashCode()
        {   return Objects.hash(items, cold, heat, mode, nbt, fillSlots);
        }
    }
}
