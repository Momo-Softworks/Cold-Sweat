package com.momosoftworks.coldsweat.data.codec.configuration;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;


public record SeasonalTempData(double start, double middle, double end, Temperature.Units units)
{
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
}
