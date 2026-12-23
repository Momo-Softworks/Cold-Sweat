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
import net.minecraft.util.registry.Registry;
import net.minecraft.world.DimensionType;


public class DimensionTempData extends ConfigData
{
    final NegatableList<DimensionType> dimensions;
    final double min;
    final double max;
    final Temperature.Units units;
    final boolean isOffset;

    public DimensionTempData(NegatableList<DimensionType> dimensions,
                             double min, double max, Temperature.Units units, boolean isOffset,
                             NegatableList<String> requiredMods)
    {
        super(requiredMods);
        this.dimensions = dimensions;
        this.min = min;
        this.max = max;
        this.units = units;
        this.isOffset = isOffset;
    }

    public DimensionTempData(NegatableList<DimensionType> dimensions,
                             double min, double max, Temperature.Units units, boolean isOffset)
    {
        this(dimensions, min, max, units, isOffset, new NegatableList<>());
    }

    public DimensionTempData(DimensionType dimension, double min, double max, Temperature.Units units, boolean isOffset)
    {   this(new NegatableList<>(dimension), min, max, units, isOffset);
    }

    public static final Codec<DimensionTempData> CODEC = createCodec(RecordCodecBuilder.mapCodec(instance -> instance.group(
            ConfigHelper.dynamicListCodec(Registry.DIMENSION_TYPE_REGISTRY).fieldOf("dimensions").forGetter(DimensionTempData::dimensions),
            Codec.mapEither(ExtraCodecs.DOUBLE.fieldOf("temperature"),
                            ExtraCodecs.DOUBLE.fieldOf("min_temp"))
                 .xmap(either -> either.map(left -> left, right -> right), Either::right)
                 .forGetter(DimensionTempData::min),
            Codec.mapEither(ExtraCodecs.DOUBLE.fieldOf("temperature"),
                            ExtraCodecs.DOUBLE.fieldOf("max_temp"))
                 .xmap(either -> either.map(left -> left, right -> right), Either::right)
                 .forGetter(DimensionTempData::max),
            Temperature.Units.CODEC.optionalFieldOf("units", Temperature.Units.MC).forGetter(DimensionTempData::units),
            Codec.BOOL.optionalFieldOf("is_offset", false).forGetter(DimensionTempData::isOffset)
    ).apply(instance, DimensionTempData::new)));

    /**
     * Format: {@code ["dimension_id", temperature, *units]}
     */
    public static Codec<DimensionTempData> tomlCodec(boolean isOffset)
    {
        return TomlCodec.create(instance -> instance.group(
                TomlCodec.element(ConfigHelper.dynamicIdListCodec(Registry.DIMENSION_TYPE_REGISTRY), "dimension_id").forGetter(DimensionTempData::dimensions),
                TomlCodec.element(ExtraCodecs.DOUBLE, "temperature").forGetter(data -> (data.min() + data.max()) / 2),
                TomlCodec.optionalElement(Temperature.Units.CODEC, "units", Temperature.Units.MC).forGetter(DimensionTempData::units)
        ).apply(instance, (dimensions, temperature, units) -> new DimensionTempData(dimensions, temperature, temperature, units, isOffset)));
    }

    public NegatableList<DimensionType> dimensions()
    {   return dimensions;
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
    public boolean isOffset()
    {   return isOffset;
    }

    public double getMinTemp()
    {   return Temperature.convert(min, units, Temperature.Units.MC, !isOffset);
    }
    public double getMaxTemp()
    {   return Temperature.convert(max, units, Temperature.Units.MC, !isOffset);
    }

    @Override
    public Codec<DimensionTempData> getCodec()
    {   return CODEC;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        DimensionTempData that = (DimensionTempData) obj;
        return super.equals(obj)
            && Double.compare(that.min, min) == 0
            && Double.compare(that.max, max) == 0
            && isOffset == that.isOffset
            && dimensions.equals(that.dimensions)
            && units == that.units;
    }
}
