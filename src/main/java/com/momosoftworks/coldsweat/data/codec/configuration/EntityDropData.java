package com.momosoftworks.coldsweat.data.codec.configuration;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;

public record EntityDropData(int interval, int cooldown, double chance)
{
    public static final Codec<EntityDropData> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.INT.fieldOf("interval").forGetter(EntityDropData::interval),
            Codec.INT.fieldOf("cooldown").forGetter(EntityDropData::cooldown),
            ExtraCodecs.DOUBLE.fieldOf("chance").forGetter(EntityDropData::chance)
    ).apply(builder, EntityDropData::new));

    /**
     * Format: {@code [interval, cooldown, chance]}
     */
    public static final Codec<EntityDropData> TOML_CODEC = TomlCodec.create(instance -> instance.group(
            TomlCodec.element(Codec.INT, "interval").forGetter(EntityDropData::interval),
            TomlCodec.element(Codec.INT, "cooldown").forGetter(EntityDropData::cooldown),
            TomlCodec.element(ExtraCodecs.DOUBLE, "chance").forGetter(EntityDropData::chance)
    ).apply(instance, EntityDropData::new));
}
