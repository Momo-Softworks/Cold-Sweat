package com.momosoftworks.coldsweat.data.biome_modifier;

import java.util.List;
import net.minecraft.util.random.WeightedList;
import net.minecraft.util.random.Weighted;
import net.minecraft.core.RegistryAccess;
import com.mojang.serialization.MapCodec;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.core.init.ModBiomeModifiers;
import com.momosoftworks.coldsweat.data.codec.util.FunctionalSpawnerData;
import com.momosoftworks.coldsweat.data.codec.configuration.SpawnBiomeData;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;

import java.util.Collection;


public record AddSpawnsBiomeModifier(boolean useConfigs) implements BiomeModifier
{
    @Override
    public void modify(RegistryAccess registries, Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder)
    {
        if (phase == Phase.ADD && useConfigs)
        {
            Collection<SpawnBiomeData> spawns = ConfigSettings.ENTITY_SPAWN_BIOMES.get(RegistryHelper.getRegistryAccess()).get(biome);
            for (SpawnBiomeData spawn : spawns)
            {
                RegistryHelper.mapBuiltinRegistryTagList(BuiltInRegistries.ENTITY_TYPE, spawn.entities())
                .forEach(entityType ->
                {
                    MobSpawnSettings.SpawnerData spawnerData = FunctionalSpawnerData.create(entityType, spawn.count().min(), spawn.count().max(),
                                                                                 (level, structureManager, chunkGenerator, category, data, pos) ->
                                                                                 {
                                                                                     return spawn.location().test(req -> req.test(level, pos));
                                                                                 });
                    WeightedList.Builder<MobSpawnSettings.SpawnerData> spawner = builder.getMobSpawnSettings().getSpawner(spawn.category());
                    if (spawner != null)
                    {   spawner.removeIf(oldData -> oldData.value().type() == entityType);
                    }
                    builder.getMobSpawnSettings().addAllSpawns(spawn.category(), WeightedList.of(List.of(new Weighted<>(spawnerData, spawn.weight()))));
                });
            }
        }
    }

    @Override
    public MapCodec<? extends BiomeModifier> codec()
    {   return ModBiomeModifiers.ADD_SPAWNS_CODEC.value();
    }
}
