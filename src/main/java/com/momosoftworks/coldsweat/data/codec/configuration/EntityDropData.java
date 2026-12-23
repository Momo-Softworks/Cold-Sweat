package com.momosoftworks.coldsweat.data.codec.configuration;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;

import java.util.Objects;

public class EntityDropData
{
    private final int interval;
    private final int cooldown;
    private final double chance;

    public EntityDropData(int interval, int cooldown, double chance)
    {
        this.interval = interval;
        this.cooldown = cooldown;
        this.chance = chance;
    }
    public int interval()
    {   return interval;
    }
    public int cooldown()
    {   return cooldown;
    }
    public double chance()
    {   return chance;
    }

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

    @Override
    public boolean equals(Object other)
    {
        if (this == other) return true;
        if (!(other instanceof EntityDropData)) return false;
        EntityDropData that = (EntityDropData) other;
        return interval == that.interval && cooldown == that.cooldown && chance == that.chance;
    }

    @Override
    public int hashCode()
    {   return Objects.hash(interval, cooldown, chance);
    }
}
