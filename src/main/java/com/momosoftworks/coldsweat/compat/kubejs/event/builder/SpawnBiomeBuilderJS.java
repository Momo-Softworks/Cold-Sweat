package com.momosoftworks.coldsweat.compat.kubejs.event.builder;

import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.data.codec.configuration.SpawnBiomeData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.requirement.LocationRequirement;
import com.momosoftworks.coldsweat.data.codec.util.BlockInWorld;
import com.momosoftworks.coldsweat.data.codec.util.IntegerBounds;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import com.momosoftworks.coldsweat.util.serialization.OptionalHolder;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.entity.EntityClassification;
import net.minecraft.entity.EntityType;
import net.minecraft.tags.ITag;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.biome.Biome;

import java.util.function.Predicate;

public class SpawnBiomeBuilderJS
{
    public final NegatableList<OptionalHolder<Biome>> biomes = new NegatableList<>();
    public EntityClassification category = EntityClassification.CREATURE;
    public int weight;
    public final NegatableList<Either<ITag<EntityType<?>>, EntityType<?>>> entities = new NegatableList<>();
    public IntegerBounds count = new IntegerBounds(1, 1);
    public NegatableList<LocationRequirement> locationPredicate = new NegatableList<>();

    public SpawnBiomeBuilderJS()
    {}

    public SpawnBiomeBuilderJS biomes(String... biomes)
    {
        DynamicRegistries registryAccess = RegistryHelper.getDynamicRegistries();
        if (registryAccess == null)
        {   ColdSweat.LOGGER.error("Could not parse biomes for addSpawnBiomes(), as registries are not built yet.");
            return this;
        }
        NegatableList<Biome> biomesList = ConfigHelper.parseRegistryItems(Registry.BIOME_REGISTRY, registryAccess, biomes);
        RegistryHelper.getHolders(Registry.BIOME_REGISTRY, biomesList).forEach(biome -> this.biomes.add(biome, false), biome -> this.biomes.add(biome, true));
        return this;
    }

    public SpawnBiomeBuilderJS category(String category)
    {
        for (EntityClassification mobCategory : EntityClassification.values())
        {
            if (mobCategory.getName().equals(category))
            {
                this.category = mobCategory;
                return this;
            }
        }
        return this;
    }

    public SpawnBiomeBuilderJS weight(int weight)
    {
        this.weight = weight;
        return this;
    }

    public SpawnBiomeBuilderJS entities(String... entities)
    {
        ConfigHelper.getEntityTypes(entities).forEach(entity -> this.entities.add(entity, false), entity -> this.entities.add(entity, true));
        return this;
    }

    public SpawnBiomeBuilderJS count(int min, int max)
    {
        this.count = new IntegerBounds(min, max);
        return this;
    }

    public SpawnBiomeBuilderJS locationPredicate(Predicate<BlockInWorld> locationPredicate)
    {
        this.locationPredicate.add(new LocationRequirement(locationPredicate), false);
        return this;
    }

    public SpawnBiomeData build()
    {
        SpawnBiomeData data = new SpawnBiomeData(biomes, entities, category, weight, count, locationPredicate);
        data.setConfigType(ConfigData.Type.KUBEJS);
        return data;
    }
}
