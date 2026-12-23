package com.momosoftworks.coldsweat.data.codec.configuration;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.RequirementHolder;
import com.momosoftworks.coldsweat.data.codec.requirement.EntityRequirement;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.registries.IForgeRegistryEntry;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class MountData extends ConfigData implements RequirementHolder, IForgeRegistryEntry<MountData>
{
    final NegatableList<EntityRequirement> entity;
    final NegatableList<EntityRequirement> rider;
    final ValueGetter<Double> coldInsulation;
    final ValueGetter<Double> heatInsulation;
    final Map<ResourceLocation, ValueGetter<Double>> modifierImmunities;

    public MountData(NegatableList<EntityRequirement> entity, NegatableList<EntityRequirement> rider,
                     ValueGetter<Double> coldInsulation, ValueGetter<Double> heatInsulation,
                     Map<ResourceLocation, ValueGetter<Double>> modifierImmunities, NegatableList<String> requiredMods)
    {
        super(requiredMods);
        this.entity = entity;
        this.rider = rider;
        this.coldInsulation = coldInsulation;
        this.heatInsulation = heatInsulation;
        this.modifierImmunities = modifierImmunities;
    }

    public MountData(NegatableList<EntityRequirement> entity, NegatableList<EntityRequirement> rider,
                     ValueGetter<Double> coldInsulation, ValueGetter<Double> heatInsulation,
                     Map<ResourceLocation, ValueGetter<Double>> modifierImmunities)
    {
        this(entity, rider, coldInsulation, heatInsulation, modifierImmunities, new NegatableList<>());
    }

    public static Codec<MountData> CODEC = createCodec(RecordCodecBuilder.mapCodec(instance -> instance.group(
            NegatableList.codec(EntityRequirement.getCodec()).fieldOf("entity").forGetter(MountData::entity),
            NegatableList.codec(EntityRequirement.getCodec()).optionalFieldOf("rider", new NegatableList<>()).forGetter(MountData::rider),
            ValueGetter.optionalFieldCodec("cold_insulation", ExtraCodecs.DOUBLE, 0.0).forGetter(MountData::coldInsulation),
            ValueGetter.optionalFieldCodec("heat_insulation", ExtraCodecs.DOUBLE, 0.0).forGetter(MountData::heatInsulation),
            Codec.unboundedMap(ResourceLocation.CODEC, ValueGetter.codec(ExtraCodecs.DOUBLE, 0.0)).optionalFieldOf("immune_temp_modifiers", new HashMap<>()).forGetter(MountData::modifierImmunities)
    ).apply(instance, MountData::new)));

    /**
     * Format: {@code ["entity_id", coldInsulation, *heatInsulation]}. Heat insulation defaults to the same as cold.
     */
    public static final Codec<MountData> TOML_CODEC = TomlCodec.create(instance -> instance.group(
            TomlCodec.element(ConfigHelper.ENTITY_LIST_CODEC, "entity_id").forGetter(data -> data.entity().merge(EntityRequirement::entities)),
            TomlCodec.element(ValueGetter.codec(ExtraCodecs.DOUBLE, 0.0), "cold_insulation").forGetter(MountData::coldInsulation),
            TomlCodec.optionalElement(ValueGetter.codec(ExtraCodecs.DOUBLE, 0.0), "heat_insulation").forGetter(data -> Optional.of(data.heatInsulation()))
    ).apply(instance, (entities, cold, heat) -> new MountData(new NegatableList<>(new EntityRequirement(entities)), new NegatableList<>(), cold, heat.orElse(cold), Map.of())));

    public NegatableList<EntityRequirement> entity()
    {   return entity;
    }
    public NegatableList<EntityRequirement> rider()
    {   return rider;
    }
    public ValueGetter<Double> coldInsulation()
    {   return coldInsulation;
    }
    public double coldInsulation(Entity entity, Entity rider)
    {   return coldInsulation.get(Map.of("entity", entity, "rider", rider));
    }
    public ValueGetter<Double> heatInsulation()
    {   return heatInsulation;
    }
    public double heatInsulation(Entity entity, Entity rider)
    {   return heatInsulation.get(Map.of("entity", entity, "rider", rider));
    }
    public Map<ResourceLocation, ValueGetter<Double>> modifierImmunities()
    {   return modifierImmunities;
    }
    public Map<ResourceLocation, Double> modifierImmunities(Entity entity, Entity rider)
    {
        Map<ResourceLocation, Double> result = new HashMap<>();
        for (Map.Entry<ResourceLocation, ValueGetter<Double>> entry : modifierImmunities.entrySet())
        {   result.put(entry.getKey(), entry.getValue().get(Map.of("entity", entity, "rider", rider)));
        }
        return result;
    }

    @Override
    public boolean test(Entity entity)
    {   return this.entity.test(rq -> rq.test(entity));
    }

    @Override
    public Codec<MountData> getCodec()
    {   return CODEC;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        MountData that = (MountData) obj;
        return super.equals(obj)
            && entity.equals(that.entity)
            && rider.equals(that.rider)
            && coldInsulation.equals(that.coldInsulation)
            && heatInsulation.equals(that.heatInsulation);
    }

    @Override
    public MountData setRegistryName(ResourceLocation name)
    {
        return null;
    }

    @Override
    public ResourceLocation getRegistryName()
    {
        return null;
    }

    @Override
    public Class<MountData> getRegistryType()
    {
        return MountData.class;
    }
}
