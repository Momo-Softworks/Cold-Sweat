package com.momosoftworks.coldsweat.data.codec.configuration;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import com.momosoftworks.coldsweat.util.serialization.OptionalHolder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraftforge.registries.IForgeRegistryEntry;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

public class BiomeTempData extends ConfigData implements IForgeRegistryEntry<BiomeTempData>
{
    final NegatableList<Either<TagKey<Biome>, OptionalHolder<Biome>>> biomes;
    final Optional<Double> min;
    final Optional<Double> max;
    final Temperature.Units units;
    final Optional<Double> waterTemp;
    final Optional<Double> freezingPoint;
    final boolean isOffset;
    final boolean isDisabled;

    public BiomeTempData(NegatableList<Either<TagKey<Biome>, OptionalHolder<Biome>>> biomes, Optional<Double> min, Optional<Double> max,
                         Temperature.Units units, Optional<Double> waterTemp, Optional<Double> freezingPoint, boolean isOffset, boolean isDisabled, NegatableList<String> requiredMods)
    {
        super(requiredMods);
        this.biomes = biomes;
        this.min = min;
        this.max = max;
        this.units = units;
        this.isOffset = isOffset;
        this.isDisabled = isDisabled;
        this.waterTemp = waterTemp;
        this.freezingPoint = freezingPoint;
    }

    public BiomeTempData(NegatableList<Either<TagKey<Biome>, OptionalHolder<Biome>>> biomes, double min, double max,
                         Temperature.Units units, Optional<Double> waterTemp, Optional<Double> freezingPoint, boolean isOffset, boolean isDisabled)
    {
        this(biomes, Optional.of(min), Optional.of(max), units, waterTemp, freezingPoint, isOffset, isDisabled, new NegatableList<>());
    }

    public BiomeTempData(OptionalHolder<Biome> biome, double min, double max, Temperature.Units units, Optional<Double> waterTemp, Optional<Double> freezingPoint, boolean isOffset, boolean isDisabled)
    {   this(new NegatableList<>(Either.right(biome)), min, max, units, waterTemp, freezingPoint, isOffset, isDisabled);
    }

    public static final Codec<BiomeTempData> CODEC = createCodec(RecordCodecBuilder.<BiomeTempData>create(instance -> instance.group(
            NegatableList.listCodec(ConfigHelper.tagOrHolderCodec(Registry.BIOME_REGISTRY)).fieldOf("biomes").forGetter(BiomeTempData::biomes),
            ExtraCodecs.DOUBLE.optionalFieldOf("temperature").forGetter(data -> Optional.empty()),
            ExtraCodecs.DOUBLE.optionalFieldOf("min_temp").forGetter(BiomeTempData::min),
            ExtraCodecs.DOUBLE.optionalFieldOf("max_temp").forGetter(BiomeTempData::max),
            Temperature.Units.CODEC.optionalFieldOf("units", Temperature.Units.MC).forGetter(BiomeTempData::units),
            ExtraCodecs.DOUBLE.optionalFieldOf("water_temp").forGetter(BiomeTempData::waterTemp),
            ExtraCodecs.DOUBLE.optionalFieldOf("freezing_point").forGetter(BiomeTempData::freezingPoint),
            Codec.BOOL.optionalFieldOf("is_offset", false).forGetter(BiomeTempData::isOffset),
            Codec.BOOL.optionalFieldOf("disable", false).forGetter(BiomeTempData::isDisabled)
    ).apply(instance, (biomes, temperature, min, max, units, waterTemp, freezingPoint, isOffset, isDisabled) ->
                      new BiomeTempData(biomes, temperature.or(() -> min), temperature.or(() -> max), units, waterTemp, freezingPoint, isOffset, isDisabled, new NegatableList<>())))
            .flatXmap(BiomeTempData::validate, BiomeTempData::validate));

    private static DataResult<BiomeTempData> validate(BiomeTempData data)
    {
        if (data.min.isPresent() != data.max.isPresent())
        {   return DataResult.error("The low and high temperatures must be used together");
        }
        if (!data.isDisabled && data.min.isEmpty() && data.waterTemp.isEmpty() && data.freezingPoint.isEmpty())
        {   return DataResult.error("No temperatures are set");
        }
        return DataResult.success(data);
    }

    /**
     * Format: {@code ["biome_id", lowTemp, highTemp, *units, *waterTemp, *freezingPoint]} or {@code ["biome_id", "disable"]}<br>
     * The low and high temperatures can both be blank ({@code ""})
     */
    public static Codec<BiomeTempData> tomlCodec(boolean isOffset)
    {
        return TomlCodec.<BiomeTempData>create(instance -> instance.group(
                TomlCodec.element(ConfigHelper.holderListCodec(Registry.BIOME_REGISTRY), "biome_id").forGetter(BiomeTempData::biomes),
                TomlCodec.optionalElement(Codec.either(ExtraCodecs.DOUBLE, Codec.STRING), "low_temp").forGetter(data -> data.isDisabled() ? Optional.of(Either.right("disable")) : data.min().map(Either::left)),
                TomlCodec.optionalElement(ExtraCodecs.DOUBLE, "high_temp").forGetter(data -> data.isDisabled() ? Optional.empty() : data.max()),
                TomlCodec.optionalElement(Temperature.Units.CODEC, "units", Temperature.Units.MC).forGetter(BiomeTempData::units),
                TomlCodec.optionalElement(ExtraCodecs.DOUBLE, "water_temp").forGetter(BiomeTempData::waterTemp),
                TomlCodec.optionalElement(ExtraCodecs.DOUBLE, "freezing_point").forGetter(BiomeTempData::freezingPoint)
        ).apply(instance, (biomes, low, high, units, waterTemp, freezingPoint) ->
        {
            Optional<String> text = low.flatMap(either -> either.right());
            if (text.isPresent())
            {
                if (!text.get().equals("disable"))
                {   throw new IllegalArgumentException("Expected a number or \"disable\", got \"" + text.get() + "\"");
                }
                return new BiomeTempData(biomes, 0, 0, Temperature.Units.MC, Optional.empty(), Optional.empty(), isOffset, true);
            }
            return new BiomeTempData(biomes, low.flatMap(either -> either.left()), high, units, waterTemp, freezingPoint, isOffset, false, new NegatableList<>());
        })).flatXmap(BiomeTempData::validate, BiomeTempData::validate);
    }

    public NegatableList<Either<TagKey<Biome>, OptionalHolder<Biome>>> biomes()
    {   return biomes;
    }
    // Leaves out biomes that aren't in the current world, such as those from missing mods
    public NegatableList<Either<TagKey<Biome>, Biome>> getExistingBiomes()
    {
        return biomes.merge(either -> new NegatableList<>(either.map(tag -> List.of(Either.left(tag)),
                                                                     holder -> holder.value().map(biome -> Either.<TagKey<Biome>, Biome>right(biome.value())).stream().toList())));
    }
    public Optional<Double> min()
    {   return min;
    }
    public Optional<Double> max()
    {   return max;
    }
    public Temperature.Units units()
    {   return units;
    }
    public Optional<Double> waterTemp()
    {   return waterTemp;
    }
    public Optional<Double> freezingPoint()
    {   return freezingPoint;
    }
    public boolean isOffset()
    {   return isOffset;
    }
    public boolean isDisabled()
    {   return isDisabled;
    }

    /**
     * @return The low and high temperatures, in Minecraft units
     */
    public Optional<Pair<Double, Double>> getTemps()
    {   return min.flatMap(low -> max.map(high -> Pair.of(Temperature.convert(low, units, Temperature.Units.MC, !this.isOffset),
                                                          Temperature.convert(high, units, Temperature.Units.MC, !this.isOffset))));
    }
    public Optional<Double> getWaterTemp()
    {   return waterTemp.map(w -> Temperature.convert(w, units, Temperature.Units.MC, !this.isOffset));
    }
    public Optional<Double> getFreezingPoint()
    {   return freezingPoint.map(f -> Temperature.convert(f, units, Temperature.Units.MC, !this.isOffset));
    }

    /**
     * @param configs A biome's configs, ordered by priority
     * @return The value from the first config that has it. Configs after a disabled one aren't used
     */
    public static <T> Optional<T> getFirst(Collection<BiomeTempData> configs, Function<BiomeTempData, Optional<T>> getter)
    {
        for (BiomeTempData config : configs)
        {
            if (config.isDisabled) break;
            Optional<T> value = getter.apply(config);
            if (value.isPresent()) return value;
        }
        return Optional.empty();
    }

    /**
     * @param configs A biome's configs, ordered by priority
     * @return Whether the biome is disabled before any config sets its temperature
     */
    public static boolean isBiomeDisabled(Collection<BiomeTempData> configs)
    {
        for (BiomeTempData config : configs)
        {
            if (config.isDisabled) return true;
            if (config.min.isPresent()) return false;
        }
        return false;
    }

    @Override
    public Codec<BiomeTempData> getCodec()
    {   return CODEC;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        BiomeTempData that = (BiomeTempData) obj;
        return super.equals(obj)
            && min.equals(that.min)
            && max.equals(that.max)
            && isOffset == that.isOffset
            && isDisabled == that.isDisabled
            && waterTemp.equals(that.waterTemp)
            && freezingPoint.equals(that.freezingPoint)
            && biomes.equals(that.biomes)
            && units == that.units;
    }

    @Override
    public BiomeTempData setRegistryName(ResourceLocation name)
    {
        return null;
    }

    @Nullable
    @Override
    public ResourceLocation getRegistryName()
    {
        return null;
    }

    @Override
    public Class<BiomeTempData> getRegistryType()
    {
        return null;
    }
}
