package com.momosoftworks.coldsweat.data;

import com.google.common.collect.ImmutableMap;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.api.registry.BlockTempRegistry;
import com.momosoftworks.coldsweat.api.temperature.block_temp.ConfiguredBlockTemp;
import com.momosoftworks.coldsweat.config.source.TomlSource;
import com.momosoftworks.coldsweat.config.spec.EntitySettingsConfig;
import com.momosoftworks.coldsweat.config.spec.ItemSettingsConfig;
import com.momosoftworks.coldsweat.config.spec.WorldSettingsConfig;
import com.momosoftworks.coldsweat.data.codec.configuration.*;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.requirement.BlockRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.RegistryList;
import com.momosoftworks.coldsweat.util.registries.ModEntities;
import com.momosoftworks.coldsweat.util.serialization.OptionalHolder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class ModRegistries
{
    // Registries are loaded in the order that they are created
    private static final Map<ResourceLocation, RegistryHolder<? extends ConfigData>> REGISTRIES = new LinkedHashMap<>();

    // Item Registries
    public static final RegistryHolder<InsulationTypeData> INSULATION_TYPE_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "item/insulation_type"), InsulationTypeData.CODEC, InsulationTypeData.class)
            .onLoad(InsulationTypeData::registerTypes);
    public static final RegistryHolder<InsulatorData> INSULATOR_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "item/insulator"), InsulatorData.CODEC, InsulatorData.class)
            .withToml(() -> List.of(new TomlSource<>("item", ItemSettingsConfig.INSULATION_ITEMS, InsulatorData.tomlCodec(Insulation.Slot.ITEM), data -> data.slot() == Insulation.Slot.ITEM),
                                    new TomlSource<>("armor", ItemSettingsConfig.INSULATING_ARMOR, InsulatorData.tomlCodec(Insulation.Slot.ARMOR), data -> data.slot() == Insulation.Slot.ARMOR),
                                    new TomlSource<>("curio", ItemSettingsConfig.INSULATING_CURIOS, InsulatorData.tomlCodec(Insulation.Slot.CURIO), data -> data.slot() == Insulation.Slot.CURIO)))
            .withElements(Registry.ITEM_REGISTRY, data -> RegistryList.merge(data.item(), ItemRequirement::ids))
            .onLoad(InsulatorData::validate)
            .synced();
    public static final RegistryHolder<FuelData> FUEL_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "item/fuel"), FuelData.CODEC, FuelData.class)
            .withToml(() -> List.of(new TomlSource<>("boiler", ItemSettingsConfig.BOILER_FUELS, FuelData.tomlCodec(FuelData.FuelType.BOILER), data -> data.fuelType() == FuelData.FuelType.BOILER),
                                    new TomlSource<>("icebox", ItemSettingsConfig.ICEBOX_FUELS, FuelData.tomlCodec(FuelData.FuelType.ICEBOX), data -> data.fuelType() == FuelData.FuelType.ICEBOX),
                                    new TomlSource<>("hearth", ItemSettingsConfig.HEARTH_FUELS, FuelData.tomlCodec(FuelData.FuelType.HEARTH), data -> data.fuelType() == FuelData.FuelType.HEARTH),
                                    new TomlSource<>("soul_lamp", ItemSettingsConfig.SOULSPRING_LAMP_FUELS, FuelData.tomlCodec(FuelData.FuelType.SOUL_LAMP), data -> data.fuelType() == FuelData.FuelType.SOUL_LAMP)))
            .withElements(Registry.ITEM_REGISTRY, data -> RegistryList.merge(data.item(), ItemRequirement::ids))
            .synced();
    public static final RegistryHolder<FoodData> FOOD_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "item/food"), FoodData.CODEC, FoodData.class)
            .withToml(() -> List.of(new TomlSource<>("food", ItemSettingsConfig.FOOD_TEMPERATURES, FoodData.TOML_CODEC)))
            .withElements(Registry.ITEM_REGISTRY, data -> RegistryList.merge(data.item(), ItemRequirement::ids))
            .synced();
    public static final RegistryHolder<ItemTempData> ITEM_TEMP_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "item/item_temp"), ItemTempData.CODEC, ItemTempData.class)
            .withToml(() -> List.of(new TomlSource<>("item", ItemSettingsConfig.ITEM_TEMPERATURES, ItemTempData.TOML_CODEC)))
            .withElements(Registry.ITEM_REGISTRY, data -> RegistryList.merge(data.item(), ItemRequirement::ids))
            .synced();
    public static final RegistryHolder<DryingItemData> DRYING_ITEM_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "item/drying_item"), DryingItemData.CODEC, DryingItemData.class)
            .withToml(() -> List.of(new TomlSource<>("item", ItemSettingsConfig.DRYING_ITEMS, DryingItemData.TOML_CODEC)))
            .withElements(Registry.ITEM_REGISTRY, data -> RegistryList.merge(data.item(), ItemRequirement::ids))
            .synced();
    public static final RegistryHolder<ItemInsulationSlotsData> INSULATION_SLOTS_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "item/insulation_slots"), ItemInsulationSlotsData.CODEC, ItemInsulationSlotsData.class)
            .withToml(() -> List.of(new TomlSource<>("item", ItemSettingsConfig.INSULATION_SLOT_OVERRIDES, ItemInsulationSlotsData.TOML_CODEC)))
            .withElements(Registry.ITEM_REGISTRY, data -> RegistryList.merge(data.item(), ItemRequirement::ids))
            .synced();

    // World Registries
    public static final RegistryHolder<BlockTempData> BLOCK_TEMP_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "block/block_temp"), BlockTempData.CODEC, BlockTempData.class)
            .withToml(() -> List.of(new TomlSource<>("block", WorldSettingsConfig.BLOCK_TEMPERATURES, BlockTempData.TOML_CODEC)))
            .withElements(Registry.BLOCK_REGISTRY, data -> RegistryList.merge(data.block(), BlockRequirement::ids))
            .onLoad(entries -> entries.forEach(entry -> entry.loaded().ifPresent(data -> BlockTempRegistry.register(data.blockTemp().orElseGet(() -> new ConfiguredBlockTemp(data))))))
            .synced();
    public static final RegistryHolder<BiomeTempData> BIOME_TEMP_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "world/biome_temp"), BiomeTempData.CODEC, BiomeTempData.class)
            .withToml(() -> List.of(new TomlSource<>("temperature", WorldSettingsConfig.BIOME_TEMPERATURES, BiomeTempData.tomlCodec(false), data -> !data.isOffset()),
                                    new TomlSource<>("offset", WorldSettingsConfig.BIOME_TEMP_OFFSETS, BiomeTempData.tomlCodec(true), BiomeTempData::isOffset)))
            .withElements(Registry.BIOME_REGISTRY, data -> OptionalHolder.toIds(data.biomes()))
            .synced();
    public static final RegistryHolder<DimensionTempData> DIMENSION_TEMP_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "world/dimension_temp"), DimensionTempData.CODEC, DimensionTempData.class)
            .withToml(() -> List.of(new TomlSource<>("temperature", WorldSettingsConfig.DIMENSION_TEMPERATURES, DimensionTempData.tomlCodec(false), data -> !data.isOffset()),
                                    new TomlSource<>("offset", WorldSettingsConfig.DIMENSION_TEMP_OFFSETS, DimensionTempData.tomlCodec(true), DimensionTempData::isOffset)))
            .withElements(Registry.DIMENSION_TYPE_REGISTRY, data -> OptionalHolder.toIds(data.dimensions()))
            .synced();
    public static final RegistryHolder<StructureTempData> STRUCTURE_TEMP_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "world/structure_temp"), StructureTempData.CODEC, StructureTempData.class)
            .withToml(() -> List.of(new TomlSource<>("temperature", WorldSettingsConfig.STRUCTURE_TEMPERATURES, StructureTempData.tomlCodec(false), data -> !data.isOffset()),
                                    new TomlSource<>("offset", WorldSettingsConfig.STRUCTURE_TEMP_OFFSETS, StructureTempData.tomlCodec(true), StructureTempData::isOffset)))
            .withElements(Registry.CONFIGURED_STRUCTURE_FEATURE_REGISTRY, data -> OptionalHolder.toIds(data.structures()));
    public static final RegistryHolder<DepthTempData> DEPTH_TEMP_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "world/temp_region"), DepthTempData.CODEC, DepthTempData.class)
            .withElements(Registry.DIMENSION_TYPE_REGISTRY, data -> OptionalHolder.toIds(data.dimensions()));

    // Entity Registries
    public static final RegistryHolder<MountData> MOUNT_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "entity/mount"), MountData.CODEC, MountData.class)
            .withToml(() -> List.of(new TomlSource<>("mount", EntitySettingsConfig.INSULATED_MOUNTS, MountData.TOML_CODEC)));
    public static final RegistryHolder<SpawnBiomeData> ENTITY_SPAWN_BIOME_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "entity/spawn_biome"), SpawnBiomeData.CODEC, SpawnBiomeData.class)
            .withToml(() -> List.of(new TomlSource<>("chameleon", EntitySettingsConfig.CHAMELEON_SPAWN_BIOMES, SpawnBiomeData.tomlCodec(ModEntities.CHAMELEON), data -> data.entities().equals(new NegatableList<>(Either.right(ModEntities.CHAMELEON)))),
                                    new TomlSource<>("goat", EntitySettingsConfig.GOAT_SPAWN_BIOMES, SpawnBiomeData.tomlCodec(EntityType.GOAT), data -> data.entities().equals(new NegatableList<>(Either.right(EntityType.GOAT))))))
            .withElements(Registry.BIOME_REGISTRY, data -> OptionalHolder.toIds(data.biomes()));
    public static final RegistryHolder<EntityTempData> ENTITY_TEMP_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "entity/entity_temp"), EntityTempData.CODEC, EntityTempData.class)
            .withToml(() -> List.of(new TomlSource<>("entity", EntitySettingsConfig.ENTITY_TEMPERATURES, EntityTempData.TOML_CODEC)));
    public static final RegistryHolder<EntityClimateData> ENTITY_CLIMATE_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "entity/climate"), EntityClimateData.CODEC, EntityClimateData.class)
            .withToml(() -> List.of(new TomlSource<>("entity", EntitySettingsConfig.ENTITY_CLIMATES, EntityClimateData.TOML_CODEC)))
            .synced();
    public static final RegistryHolder<TempEffectsData> TEMP_EFFECTS_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "entity/temp_effects"), TempEffectsData.CODEC, TempEffectsData.class)
            .synced();

    // Special registries
    public static final RegistryHolder<RegistryModifierData<?>> REGISTRY_MODIFIER_DATA = createRegistry(new ResourceLocation(ColdSweat.MOD_ID, "modifier"), (Codec) RegistryModifierData.CODEC, RegistryModifierData.class);

    public static <V extends ConfigData> RegistryHolder<V> createRegistry(ResourceLocation registry, Codec<V> codec, Class<V> type)
    {
        RegistryHolder<V> registryHolder = new RegistryHolder<>(ResourceKey.createRegistryKey(registry), codec, type);
        REGISTRIES.put(registry, registryHolder);
        return registryHolder;
    }

    public static Map<ResourceLocation, RegistryHolder<?>> getRegistries()
    {   return ImmutableMap.copyOf(REGISTRIES);
    }

    public static ResourceKey<? extends Registry<? extends ConfigData>> getRegistryKey(ResourceLocation name)
    {
        return Optional.ofNullable(REGISTRIES.get(name)).map(RegistryHolder::key)
               .orElseThrow(() -> ColdSweat.LOGGER.throwing(new IllegalArgumentException("Unknown Cold Sweat registry: " + name)));
    }

    public static <T extends ConfigData> RegistryHolder<T> getRegistry(ResourceKey<Registry<T>> key)
    {
        return Optional.ofNullable(REGISTRIES.get(key.location())).map(reg -> (RegistryHolder<T>) reg)
                .orElseThrow(() -> ColdSweat.LOGGER.throwing(new IllegalArgumentException("Unknown Cold Sweat registry: " + key.location())));
    }

    public static <T extends ConfigData> Codec<T> getCodec(ResourceKey<Registry<T>> registry)
    {
        return (Codec<T>) Optional.of(REGISTRIES.get(registry.location())).map(RegistryHolder::codec)
               .orElseThrow(() -> ColdSweat.LOGGER.throwing(new IllegalArgumentException("Unknown Cold Sweat registry: " + registry.location().getPath())));
    }
}
