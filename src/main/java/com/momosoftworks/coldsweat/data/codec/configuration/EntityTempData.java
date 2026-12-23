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
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.registries.IForgeRegistryEntry;
import org.jetbrains.annotations.Nullable;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.Optional;

public class EntityTempData extends ConfigData implements RequirementHolder, IForgeRegistryEntry<EntityTempData>
{
    final NegatableList<EntityRequirement> entity;
    final ValueGetter<Double> temperature;
    final ValueGetter<Double> range;
    final Temperature.Units units;
    final NegatableList<EntityRequirement> affectedEntity;
    final ValueGetter<Double> maxEffect;
    final ValueGetter<Double> maxTemp;
    final ValueGetter<Double> minTemp;
    final ValueGetter<Boolean> affectsSelf;

    public EntityTempData(NegatableList<EntityRequirement> entity, ValueGetter<Double> temperature, ValueGetter<Double> range,
                          Temperature.Units units, NegatableList<EntityRequirement> affectedEntity,
                          ValueGetter<Double> maxEffect, ValueGetter<Double> maxTemp, ValueGetter<Double> minTemp,
                          ValueGetter<Boolean> affectsSelf, NegatableList<String> requiredMods)
    {
        super(requiredMods);
        this.entity = entity;
        this.temperature = temperature;
        this.range = range;
        this.units = units;
        this.affectedEntity = affectedEntity;
        this.maxEffect = maxEffect;
        this.maxTemp = maxTemp;
        this.minTemp = minTemp;
        this.affectsSelf = affectsSelf;
    }

    public EntityTempData(NegatableList<EntityRequirement> entity, ValueGetter<Double> temperature, ValueGetter<Double> range,
                          Temperature.Units units, NegatableList<EntityRequirement> affectedEntity,
                          ValueGetter<Double> maxEffect, ValueGetter<Double> maxTemp, ValueGetter<Double> minTemp, ValueGetter<Boolean> affectsSelf)
    {
        this(entity, temperature, range, units, affectedEntity, maxEffect, maxTemp, minTemp, affectsSelf, new NegatableList<>());
    }

    public static final Codec<EntityTempData> CODEC = createCodec(RecordCodecBuilder.mapCodec(instance -> instance.group(
            NegatableList.codec(EntityRequirement.getCodec()).optionalFieldOf("entity", new NegatableList<>()).forGetter(EntityTempData::entity),
            ValueGetter.fieldCodec("temperature", ExtraCodecs.DOUBLE, 0.0).forGetter(EntityTempData::temperature),
            ValueGetter.fieldCodec("range", ExtraCodecs.DOUBLE, 0.0).forGetter(EntityTempData::range),
            Temperature.Units.CODEC.optionalFieldOf("units", Temperature.Units.MC).forGetter(EntityTempData::units),
            NegatableList.codec(EntityRequirement.getCodec()).optionalFieldOf("affected_entity", new NegatableList<>()).forGetter(EntityTempData::affectedEntity),
            ValueGetter.optionalFieldCodec("max_effect", ExtraCodecs.DOUBLE, Double.POSITIVE_INFINITY).forGetter(EntityTempData::maxEffect),
            ValueGetter.optionalFieldCodec("max_temp", ExtraCodecs.DOUBLE, Double.POSITIVE_INFINITY).forGetter(data -> data.maxTemp),
            ValueGetter.optionalFieldCodec("min_temp", ExtraCodecs.DOUBLE, Double.NEGATIVE_INFINITY).forGetter(data -> data.minTemp),
            ValueGetter.optionalFieldCodec("affects_self", Codec.BOOL, false).forGetter(EntityTempData::affectsSelf)
    ).apply(instance, EntityTempData::new)));

    /**
     * Format: {@code ["entity_id", temperature, range, *units, *maxEffect, *tempLimit]}<br>
     * The limit is a maximum for positive temperatures, and a minimum for negative ones.
     */
    public static final Codec<EntityTempData> TOML_CODEC = TomlCodec.create(instance -> instance.group(
            TomlCodec.element(ConfigHelper.ENTITY_LIST_CODEC, "entity_id").forGetter(data -> data.entity().merge(EntityRequirement::entities)),
            TomlCodec.element(ValueGetter.codec(ExtraCodecs.DOUBLE, 0.0), "temperature").forGetter(EntityTempData::temperature),
            TomlCodec.element(ValueGetter.codec(ExtraCodecs.DOUBLE, 0.0), "range").forGetter(EntityTempData::range),
            TomlCodec.optionalElement(Temperature.Units.CODEC, "units", Temperature.Units.MC).forGetter(EntityTempData::units),
            TomlCodec.optionalElement(ValueGetter.codec(ExtraCodecs.DOUBLE, Double.POSITIVE_INFINITY), "max_effect", ValueGetter.constant(Double.POSITIVE_INFINITY)).forGetter(EntityTempData::maxEffect),
            TomlCodec.optionalElement(ValueGetter.codec(ExtraCodecs.DOUBLE, Double.POSITIVE_INFINITY), "temp_limit").forGetter(data ->
            {
                ValueGetter<Double> limit = data.temperature().constantSign() < 0 ? data.minTemp() : data.maxTemp();
                return Optional.of(limit).filter(value -> data.temperature().constantSign() != 0 && !(value.isConstant() && value.get(Map.of()).isInfinite()));
            })
    ).apply(instance, (entities, temperature, range, units, maxEffect, tempLimit) ->
    {
        ValueGetter<Double> maxTemp = tempLimit.filter(limit -> temperature.constantSign() > 0).orElse(ValueGetter.constant(Double.POSITIVE_INFINITY));
        ValueGetter<Double> minTemp = tempLimit.filter(limit -> temperature.constantSign() < 0).orElse(ValueGetter.constant(Double.NEGATIVE_INFINITY));
        return new EntityTempData(new NegatableList<>(new EntityRequirement(entities)), temperature, range, units, new NegatableList<>(),
                                  maxEffect, maxTemp, minTemp, ValueGetter.constant(false));
    }));

    public NegatableList<EntityRequirement> entity()
    {   return entity;
    }
    public ValueGetter<Double> temperature()
    {   return temperature;
    }
    public ValueGetter<Double> range()
    {   return range;
    }
    public Temperature.Units units()
    {   return units;
    }
    public NegatableList<EntityRequirement> affectedEntity()
    {   return affectedEntity;
    }
    public ValueGetter<Double> maxEffect()
    {   return maxEffect;
    }
    public ValueGetter<Double> maxTemp()
    {   return maxTemp;
    }
    public ValueGetter<Double> minTemp()
    {   return minTemp;
    }
    public ValueGetter<Boolean> affectsSelf()
    {   return affectsSelf;
    }

    public double getTemperature(Entity entity, Entity affectedEntity)
    {   return Temperature.convert(temperature.get(Map.of("entity", entity, "target", affectedEntity)), this.units, Temperature.Units.MC, false);
    }
    public double getMaxEffect(Entity entity, Entity affectedEntity)
    {   return Temperature.convert(maxEffect.get(Map.of("entity", entity, "target", affectedEntity)), this.units, Temperature.Units.MC, false);
    }
    public double getMaxTemp(Entity entity, Entity affectedEntity)
    {   return Temperature.convert(maxTemp.get(Map.of("entity", entity, "target", affectedEntity)), this.units, Temperature.Units.MC, true);
    }
    public double getMinTemp(Entity entity, Entity affectedEntity)
    {   return Temperature.convert(minTemp.get(Map.of("entity", entity, "target", affectedEntity)), this.units, Temperature.Units.MC, true);
    }
    public double getRange(Entity entity, Entity affectedEntity)
    {   return range.get(Map.of("entity", entity, "target", affectedEntity));
    }
    public boolean isAffectsSelf(Entity entity, Entity affectedEntity)
    {   return affectsSelf.get(Map.of("entity", entity, "target", affectedEntity));
    }

    @Override
    public boolean test(Entity entity)
    {   return this.entity.test(req -> req.test(entity));
    }

    public boolean test(Entity entity, Entity affectedEntity)
    {
        return (this.isAffectsSelf(entity, affectedEntity) || entity != affectedEntity)
            && entity.distanceTo(affectedEntity) <= getRange(entity, affectedEntity)
            && this.test(entity)
            && this.affectedEntity.test(req -> req.test(affectedEntity));
    }

    public double getTemperatureEffect(Entity entity, Entity affectedPlayer)
    {   return CSMath.blend(0, this.getTemperature(entity, affectedPlayer), entity.distanceTo(affectedPlayer), this.getRange(entity, affectedPlayer), 0);
    }

    @Override
    public Codec<EntityTempData> getCodec()
    {   return CODEC;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        EntityTempData that = (EntityTempData) obj;
        return super.equals(obj)
            && this.temperature.equals(that.temperature)
            && this.range.equals(that.range)
            && this.entity.equals(that.entity)
            && this.units == that.units
            && this.affectedEntity.equals(that.affectedEntity)
            && this.maxEffect.equals(that.maxEffect)
            && this.maxTemp.equals(that.maxTemp)
            && this.minTemp.equals(that.minTemp)
            && this.affectsSelf == that.affectsSelf;
    }

    @Override
    public EntityTempData setRegistryName(ResourceLocation resourceLocation)
    {   return this;
    }

    @Override
    public @Nullable ResourceLocation getRegistryName()
    {   return null;
    }

    @Override
    public Class<EntityTempData> getRegistryType()
    {   return EntityTempData.class;
    }
}
