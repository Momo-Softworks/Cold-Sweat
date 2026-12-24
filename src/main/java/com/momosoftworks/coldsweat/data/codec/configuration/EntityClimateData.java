package com.momosoftworks.coldsweat.data.codec.configuration;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.RequirementHolder;
import com.momosoftworks.coldsweat.data.codec.requirement.EntityRequirement;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.world.entity.Entity;

import java.util.Objects;

public class EntityClimateData extends ConfigData implements RequirementHolder
{
    final NegatableList<EntityRequirement> entity;
    final double minTemp;
    final double maxTemp;
    final double rate;
    final Temperature.Units units;

    public EntityClimateData(NegatableList<EntityRequirement> entity, double minTemp, double maxTemp, double rate, Temperature.Units units, NegatableList<String> requiredMods)
    {
        super(requiredMods);
        this.entity = entity;
        this.minTemp = minTemp;
        this.maxTemp = maxTemp;
        this.rate = rate;
        this.units = units;
    }

    public EntityClimateData(NegatableList<EntityRequirement> entity, double minTemp, double maxTemp, double rate, Temperature.Units units)
    {   this(entity, minTemp, maxTemp, rate, units, new NegatableList<>());
    }

    public static final Codec<EntityClimateData> CODEC = createCodec(RecordCodecBuilder.create(instance -> instance.group(
            NegatableList.codec(EntityRequirement.getCodec()).optionalFieldOf("entity", new NegatableList<>()).forGetter(EntityClimateData::entity),
            ExtraCodecs.DOUBLE.fieldOf("min_temp_offset").forGetter(EntityClimateData::minTempOffset),
            ExtraCodecs.DOUBLE.fieldOf("max_temp_offset").forGetter(EntityClimateData::maxTempOffset),
            ExtraCodecs.DOUBLE.optionalFieldOf("rate", 1.0).forGetter(EntityClimateData::rate),
            Temperature.Units.CODEC.optionalFieldOf("units", Temperature.Units.MC).forGetter(EntityClimateData::units)
    ).apply(instance, EntityClimateData::new)));

    /**
     * Format: {@code ["entity_id", minTemp, maxTemp, *rate, *units]}
     */
    public static final Codec<EntityClimateData> TOML_CODEC = TomlCodec.create(instance -> instance.group(
            TomlCodec.element(ConfigHelper.ENTITY_LIST_CODEC, "entity_id").forGetter(data -> data.entity().merge(EntityRequirement::entities)),
            TomlCodec.element(ExtraCodecs.DOUBLE, "min_temp").forGetter(EntityClimateData::minTempOffset),
            TomlCodec.element(ExtraCodecs.DOUBLE, "max_temp").forGetter(EntityClimateData::maxTempOffset),
            TomlCodec.optionalElement(ExtraCodecs.DOUBLE, "rate", 1.0).forGetter(EntityClimateData::rate),
            TomlCodec.optionalElement(Temperature.Units.CODEC, "units", Temperature.Units.MC).forGetter(EntityClimateData::units)
    ).apply(instance, (entities, minTemp, maxTemp, rate, units) -> new EntityClimateData(new NegatableList<>(new EntityRequirement(entities)), minTemp, maxTemp, rate, units)));

    public NegatableList<EntityRequirement> entity()
    {   return entity;
    }
    public double minTempOffset()
    {   return minTemp;
    }
    public double maxTempOffset()
    {   return maxTemp;
    }
    public double rate()
    {   return rate;
    }
    public Temperature.Units units()
    {   return units;
    }

    public double getMinOffset()
    {   return Temperature.convert(minTemp, units, Temperature.Units.MC, false);
    }
    public double getMaxOffset()
    {   return Temperature.convert(maxTemp, units, Temperature.Units.MC, false);
    }

    @Override
    public boolean test(Entity entity)
    {   return this.entity.test(req -> req.test(entity));
    }

    @Override
    public Codec<EntityClimateData> getCodec()
    {   return CODEC;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        EntityClimateData that = (EntityClimateData) obj;
        return super.equals(obj)
            && entity.equals(that.entity)
            && Double.compare(that.minTemp, minTemp) == 0
            && Double.compare(that.maxTemp, maxTemp) == 0
            && Double.compare(that.rate, rate) == 0
            && units == that.units;
    }
}
