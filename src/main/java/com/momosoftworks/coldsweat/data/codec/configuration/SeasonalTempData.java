package com.momosoftworks.coldsweat.data.codec.configuration;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;

import java.util.Objects;

public class SeasonalTempData
{
    private final double start;
    private final double middle;
    private final double end;
    private final Temperature.Units units;

    public SeasonalTempData(double start, double middle, double end, Temperature.Units units)
    {
        this.start = start;
        this.middle = middle;
        this.end = end;
        this.units = units;
    }

    public double start()
    {   return start;
    }
    public double middle()
    {   return middle;
    }
    public double end()
    {   return end;
    }
    public Temperature.Units units()
    {   return units;
    }

    public static final Codec<SeasonalTempData> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            ExtraCodecs.DOUBLE.fieldOf("start").forGetter(SeasonalTempData::start),
            ExtraCodecs.DOUBLE.fieldOf("middle").forGetter(SeasonalTempData::middle),
            ExtraCodecs.DOUBLE.fieldOf("end").forGetter(SeasonalTempData::end),
            Temperature.Units.CODEC.fieldOf("units").forGetter(SeasonalTempData::units)
    ).apply(builder, SeasonalTempData::new));

    /**
     * Format: {@code [start, middle, end, *units]}
     */
    public static final Codec<SeasonalTempData> TOML_CODEC = TomlCodec.create(instance -> instance.group(
            TomlCodec.element(ExtraCodecs.DOUBLE, "start").forGetter(SeasonalTempData::start),
            TomlCodec.element(ExtraCodecs.DOUBLE, "middle").forGetter(SeasonalTempData::middle),
            TomlCodec.element(ExtraCodecs.DOUBLE, "end").forGetter(SeasonalTempData::end),
            TomlCodec.optionalElement(Temperature.Units.CODEC, "units", Temperature.Units.MC).forGetter(SeasonalTempData::units)
    ).apply(instance, SeasonalTempData::new));

    public SeasonalTempData()
    {   this(0, 0, 0, Temperature.Units.MC);
    }

    public double getStartTemp()
    {   return Temperature.convert(start, units, Temperature.Units.MC, false);
    }

    public double getMiddleTemp()
    {   return Temperature.convert(middle, units, Temperature.Units.MC, false);
    }

    public double getEndTemp()
    {   return Temperature.convert(end, units, Temperature.Units.MC, false);
    }

    @Override
    public boolean equals(Object other)
    {
        if (this == other) return true;
        if (!(other instanceof SeasonalTempData)) return false;
        SeasonalTempData that = (SeasonalTempData) other;
        return start == that.start && middle == that.middle && end == that.end && Objects.equals(units, that.units);
    }

    @Override
    public int hashCode()
    {   return Objects.hash(start, middle, end, units);
    }
}
