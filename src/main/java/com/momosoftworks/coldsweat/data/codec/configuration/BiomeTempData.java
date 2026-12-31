package com.momosoftworks.coldsweat.data.codec.configuration;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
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

import java.util.List;
import java.util.Optional;

public class BiomeTempData extends ConfigData implements IForgeRegistryEntry<BiomeTempData>
{
    final NegatableList<Either<TagKey<Biome>, OptionalHolder<Biome>>> biomes;
    final double min;
    final double max;
    final Temperature.Units units;
    final Optional<Double> waterTemp;
    final Optional<Double> freezingPoint;
    final boolean isOffset;
    final boolean isDisabled;

    public BiomeTempData(NegatableList<Either<TagKey<Biome>, OptionalHolder<Biome>>> biomes, double min, double max,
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
        this(biomes, min, max, units, waterTemp, freezingPoint, isOffset, isDisabled, new NegatableList<>());
    }

    public BiomeTempData(OptionalHolder<Biome> biome, double min, double max, Temperature.Units units, Optional<Double> waterTemp, Optional<Double> freezingPoint, boolean isOffset, boolean isDisabled)
    {   this(new NegatableList<>(Either.right(biome)), min, max, units, waterTemp, freezingPoint, isOffset, isDisabled);
    }

    public static final Codec<BiomeTempData> CODEC = createCodec(RecordCodecBuilder.create(instance -> instance.group(
            NegatableList.listCodec(ConfigHelper.tagOrHolderCodec(Registry.BIOME_REGISTRY)).fieldOf("biomes").forGetter(BiomeTempData::biomes),
            Codec.mapEither(ExtraCodecs.DOUBLE.fieldOf("temperature"),
                            ExtraCodecs.DOUBLE.fieldOf("min_temp"))
                 .xmap(either -> either.map(left -> left, right -> right), Either::right)
                 .forGetter(BiomeTempData::min),
            Codec.mapEither(ExtraCodecs.DOUBLE.fieldOf("temperature"),
                            ExtraCodecs.DOUBLE.fieldOf("max_temp"))
                 .xmap(either -> either.map(left -> left, right -> right), Either::right)
                 .forGetter(BiomeTempData::max),
            Temperature.Units.CODEC.optionalFieldOf("units", Temperature.Units.MC).forGetter(BiomeTempData::units),
            ExtraCodecs.DOUBLE.optionalFieldOf("water_temp").forGetter(BiomeTempData::waterTemp),
            ExtraCodecs.DOUBLE.optionalFieldOf("freezing_point").forGetter(BiomeTempData::freezingPoint),
            Codec.BOOL.optionalFieldOf("is_offset", false).forGetter(BiomeTempData::isOffset),
            Codec.BOOL.optionalFieldOf("disable", false).forGetter(BiomeTempData::isDisabled)
    ).apply(instance, BiomeTempData::new)));

    /**
     * Format: {@code ["biome_id", lowTemp, highTemp, *units, *waterTemp, *freezingPoint]} or {@code ["biome_id", "disable"]}
     */
    public static Codec<BiomeTempData> tomlCodec(boolean isOffset)
    {
        return TomlCodec.create(instance -> instance.group(
                TomlCodec.element(ConfigHelper.holderListCodec(Registry.BIOME_REGISTRY), "biome_id").forGetter(BiomeTempData::biomes),
                TomlCodec.element(Codec.either(ExtraCodecs.DOUBLE, Codec.STRING), "low_temp").forGetter(data -> data.isDisabled() ? Either.right("disable") : Either.left(data.min())),
                TomlCodec.optionalElement(ExtraCodecs.DOUBLE, "high_temp").forGetter(data -> data.isDisabled() ? Optional.empty() : Optional.of(data.max())),
                TomlCodec.optionalElement(Temperature.Units.CODEC, "units", Temperature.Units.MC).forGetter(BiomeTempData::units),
                TomlCodec.optionalElement(ExtraCodecs.DOUBLE, "water_temp").forGetter(BiomeTempData::waterTemp),
                TomlCodec.optionalElement(ExtraCodecs.DOUBLE, "freezing_point").forGetter(BiomeTempData::freezingPoint)
        ).apply(instance, (biomes, low, high, units, waterTemp, freezingPoint) ->
        {
            if (low.right().isPresent())
            {
                if (!low.right().get().equals("disable"))
                {   throw new IllegalArgumentException("Expected a number or \"disable\", got \"" + low.right().get() + "\"");
                }
                return new BiomeTempData(biomes, 0, 0, Temperature.Units.MC, Optional.empty(), Optional.empty(), isOffset, true);
            }
            double max = high.orElseThrow(() -> new IllegalArgumentException("Missing \"high_temp\""));
            return new BiomeTempData(biomes, low.left().get(), max, units, waterTemp, freezingPoint, isOffset, false);
        }));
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
    public double min()
    {   return min;
    }
    public double max()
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

    public double getMinTemp()
    {   return Temperature.convert(min, units, Temperature.Units.MC, !this.isOffset);
    }
    public double getMaxTemp()
    {   return Temperature.convert(max, units, Temperature.Units.MC, !this.isOffset);
    }
    public Optional<Double> getWaterTemp()
    {   return waterTemp.map(w -> Temperature.convert(w, units, Temperature.Units.MC, !this.isOffset));
    }
    public Optional<Double> getFreezingPoint()
    {   return freezingPoint.map(f -> Temperature.convert(f, units, Temperature.Units.MC, !this.isOffset));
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
            && Double.compare(that.min, min) == 0
            && Double.compare(that.max, max) == 0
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
