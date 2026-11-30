package com.momosoftworks.coldsweat.data;

import com.google.common.collect.ImmutableMap;
import com.mojang.serialization.Codec;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.data.codec.configuration.*;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class ModRegistries
{
    private static final Map<Identifier, RegistryHolder<? extends ConfigData>> REGISTRIES = new HashMap<>();

    // Item Registries
    public static final RegistryHolder<InsulationTypeData> INSULATION_TYPE_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "item/insulation_type"), InsulationTypeData.CODEC);
    public static final RegistryHolder<InsulatorData> INSULATOR_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "item/insulator"), InsulatorData.CODEC);
    public static final RegistryHolder<FuelData> FUEL_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "item/fuel"), FuelData.CODEC);
    public static final RegistryHolder<FoodData> FOOD_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "item/food"), FoodData.CODEC);
    public static final RegistryHolder<ItemTempData> ITEM_TEMP_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "item/item_temp"), ItemTempData.CODEC);
    public static final RegistryHolder<DryingItemData> DRYING_ITEM_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "item/drying_item"), DryingItemData.CODEC);
    public static final RegistryHolder<ItemInsulationSlotsData> INSULATION_SLOTS_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "item/insulation_slots"), ItemInsulationSlotsData.CODEC);

    // World Registries
    public static final RegistryHolder<BlockTempData> BLOCK_TEMP_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "block/block_temp"), BlockTempData.CODEC);
    public static final RegistryHolder<BiomeTempData> BIOME_TEMP_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "world/biome_temp"), BiomeTempData.CODEC);
    public static final RegistryHolder<DimensionTempData> DIMENSION_TEMP_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "world/dimension_temp"), DimensionTempData.CODEC);
    public static final RegistryHolder<StructureTempData> STRUCTURE_TEMP_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "world/structure_temp"), StructureTempData.CODEC);
    public static final RegistryHolder<DepthTempData> DEPTH_TEMP_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "world/temp_region"), DepthTempData.CODEC);

    // Entity Registries
    public static final RegistryHolder<MountData> MOUNT_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "entity/mount"), MountData.CODEC);
    public static final RegistryHolder<SpawnBiomeData> ENTITY_SPAWN_BIOME_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "entity/spawn_biome"), SpawnBiomeData.CODEC);
    public static final RegistryHolder<EntityTempData> ENTITY_TEMP_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "entity/entity_temp"), EntityTempData.CODEC);
    public static final RegistryHolder<EntityClimateData> ENTITY_CLIMATE_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "entity/climate"), EntityClimateData.CODEC);
    public static final RegistryHolder<TempEffectsData> TEMP_EFFECTS_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "entity/temp_effects"), TempEffectsData.CODEC);

    // Special registries
    public static final RegistryHolder<RegistryModifierData<?>> REGISTRY_MODIFIER_DATA = createRegistry(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "modifier"), RegistryModifierData.CODEC);

    public static <V extends ConfigData> RegistryHolder<V> createRegistry(Identifier registry, Codec<V> codec)
    {
        RegistryHolder<V> registryHolder = new RegistryHolder<>(ResourceKey.createRegistryKey(registry), codec);
        REGISTRIES.put(registry, registryHolder);
        return registryHolder;
    }

    @Deprecated // Class parameter is no longer required
    public static <V extends ConfigData> RegistryHolder<V> createRegistry(Identifier registry, Codec<V> codec, Class<V> type)
    {   return createRegistry(registry, codec);
    }

    public static Map<Identifier, RegistryHolder<?>> getRegistries()
    {   return ImmutableMap.copyOf(REGISTRIES);
    }

    public static ResourceKey<? extends Registry<? extends ConfigData>> getRegistryKey(Identifier name)
    {
        return Optional.ofNullable(REGISTRIES.get(name)).map(RegistryHolder::key)
               .orElseThrow(() -> ColdSweat.LOGGER.throwing(new IllegalArgumentException("Unknown Cold Sweat registry: " + name)));
    }

    public static <T extends ConfigData> RegistryHolder<T> getRegistry(ResourceKey<Registry<T>> key)
    {
        return Optional.ofNullable(REGISTRIES.get(key.identifier())).map(reg -> (RegistryHolder<T>) reg)
                .orElseThrow(() -> ColdSweat.LOGGER.throwing(new IllegalArgumentException("Unknown Cold Sweat registry: " + key.identifier())));
    }

    public static <T extends ConfigData> Codec<T> getCodec(ResourceKey<Registry<T>> registry)
    {
        return (Codec<T>) Optional.of(REGISTRIES.get(registry.identifier())).map(RegistryHolder::codec)
               .orElseThrow(() -> ColdSweat.LOGGER.throwing(new IllegalArgumentException("Unknown Cold Sweat registry: " + registry.identifier().getPath())));
    }
}
