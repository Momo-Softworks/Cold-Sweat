package com.momosoftworks.coldsweat.compat.kubejs.event;

import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.event.core.registry.LoadRegistriesEvent;
import com.momosoftworks.coldsweat.api.registry.TempModifierRegistry;
import com.momosoftworks.coldsweat.api.temperature.block_temp.BlockTemp;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.compat.kubejs.event.builder.*;
import com.momosoftworks.coldsweat.compat.kubejs.util.ConfigIdJS;
import com.momosoftworks.coldsweat.compat.kubejs.util.TempModifierDataJS;
import com.momosoftworks.coldsweat.compat.kubejs.util.TempModifierJS;
import com.momosoftworks.coldsweat.compat.kubejs.util.UnitsJS;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.configuration.*;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.requirement.EntityRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.LocationRequirement;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import com.momosoftworks.coldsweat.util.serialization.OptionalHolder;
import dev.latvian.mods.kubejs.event.KubeStartupEvent;
import dev.latvian.mods.kubejs.level.CachedLevelBlock;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Number parameters use {@link Double}, as KubeJS can't tell methods apart if strings can be used as numbers.<br>
 * Methods with varargs can't be told apart by their strings either, so optional parameters are part of the varargs
 */
public class ModRegistriesEventJS implements KubeStartupEvent
{
    // For entries from deprecated methods
    private static final ConfigIdJS NO_ID = null;

    private final LoadRegistriesEvent.Pre event;
    private int itemTempCount = 0;

    public ModRegistriesEventJS(LoadRegistriesEvent.Pre event)
    {
        this.event = event;
    }

    private <V extends ConfigData> void addEntry(RegistryHolder<V> registry, @Nullable ConfigIdJS id, V data)
    {
        if (!data.areRequiredModsLoaded()) return;
        if (id == null)
        {   this.event.addRegistryEntry(registry, data);
            return;
        }
        if (id.id().getNamespace().equals("minecraft"))
        {   ColdSweat.LOGGER.error("KubeJS: Non-Minecraft namespace required for config IDs (i.e. mymod:my_config): {}", id.id());
            return;
        }
        this.event.addRegistryEntry(registry, id.id(), data);
    }

    /*
     Block Temperature
     */

    /**
     * @param temperature The temperature in the builder's units, or 0 if it isn't fixed
     */
    private void addBlockTemperature(ConfigIdJS id, double temperature, Consumer<BlockTempBuilderJS> builder, BlockTempBuilderJS.Function function)
    {
        BlockTempBuilderJS blockTempJS = new BlockTempBuilderJS();
        builder.accept(blockTempJS);
        BlockTemp blockTemp = blockTempJS.build(function);
        if (blockTemp.getAffectedBlocks().isEmpty()) return;

        NegatableList<LocationRequirement> location = new NegatableList<>();
        if (blockTempJS.predicate != null)
        {   location.add(new LocationRequirement(block -> blockTempJS.predicate.test(new CachedLevelBlock((Level) block.getLevel(), block.getPos()))), false);
        }
        BlockTempData blockTempData = new BlockTempData(blockTemp, blockTempJS.blocks, location,
                                                        Temperature.convert(temperature, blockTempJS.units, Temperature.Units.MC, false));
        blockTempData.setConfigType(ConfigData.Type.KUBEJS);
        this.addEntry(ModRegistries.BLOCK_TEMP_DATA, id, blockTempData);
        ColdSweat.LOGGER.info("Registered KubeJS block temperature for blocks: {}", blockTemp.getAffectedBlocks());
    }

    public void addBlockTemperature(ConfigIdJS id, Consumer<BlockTempBuilderJS> builder, BlockTempBuilderJS.Function function)
    {   addBlockTemperature(id, 0, builder, function);
    }

    public void addBlockTemperature(ConfigIdJS id, Double temperature, String units, Consumer<BlockTempBuilderJS> builder)
    {
        builder = ((Consumer<BlockTempBuilderJS>) blockTemp -> blockTemp.units(Temperature.Units.fromID(units))).andThen(builder);
        addBlockTemperature(id, temperature, builder, (level, entity, state, pos, distance) -> temperature);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addBlockTemperature(Consumer<BlockTempBuilderJS> builder, BlockTempBuilderJS.Function function)
    {   addBlockTemperature(NO_ID, builder, function);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addBlockTemperature(Double temperature, String units, Consumer<BlockTempBuilderJS> builder)
    {   addBlockTemperature(NO_ID, temperature, units, builder);
    }

    /*
     Insulator
     */

    public void addInsulator(ConfigIdJS id, Consumer<InsulatorBuilderJS> builder)
    {
        InsulatorBuilderJS insulatorJS = new InsulatorBuilderJS();
        builder.accept(insulatorJS);
        if (insulatorJS.itemPredicate.isEmpty())
        {   insulatorJS.itemPredicate.add(new ItemRequirement(Collections.singleton(null), null), false);
        }

        InsulatorData insulatorDate = insulatorJS.build();
        this.addEntry(ModRegistries.INSULATOR_DATA, id, insulatorDate);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addInsulator(Consumer<InsulatorBuilderJS> builder)
    {   addInsulator(NO_ID, builder);
    }

    /*
     Food Temperature
     */

    public void addFoodTemperature(ConfigIdJS id, Consumer<FoodBuilderJS> builder)
    {
        FoodBuilderJS foodJS = new FoodBuilderJS();
        builder.accept(foodJS);
        if (foodJS.itemPredicate.isEmpty())
        {   foodJS.itemPredicate.add(new ItemRequirement(Collections.singleton(null), null), false);
        }

        FoodData foodData = foodJS.build();
        this.addEntry(ModRegistries.FOOD_DATA, id, foodData);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addFoodTemperature(Consumer<FoodBuilderJS> builder)
    {   addFoodTemperature(NO_ID, builder);
    }

    /*
     Fuel
     */

    private void addFuel(ConfigIdJS id, Consumer<FuelBuilderJS> builder, FuelData.FuelType fuelType)
    {
        FuelBuilderJS fuelJS = new FuelBuilderJS();
        builder.accept(fuelJS);
        if (fuelJS.itemPredicate.isEmpty())
        {   fuelJS.itemPredicate.add(new ItemRequirement(Collections.singleton(null), null), false);
        }

        FuelData fuelData = fuelJS.build(fuelType);
        this.addEntry(ModRegistries.FUEL_DATA, id, fuelData);
    }

    public void addHearthFuel(ConfigIdJS id, Consumer<FuelBuilderJS> builder)
    {   addFuel(id, builder, FuelData.FuelType.HEARTH);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addHearthFuel(Consumer<FuelBuilderJS> builder)
    {   addHearthFuel(NO_ID, builder);
    }

    public void addBoilerFuel(ConfigIdJS id, Consumer<FuelBuilderJS> builder)
    {   addFuel(id, builder, FuelData.FuelType.BOILER);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addBoilerFuel(Consumer<FuelBuilderJS> builder)
    {   addBoilerFuel(NO_ID, builder);
    }

    public void addIceboxFuel(ConfigIdJS id, Consumer<FuelBuilderJS> builder)
    {   addFuel(id, builder, FuelData.FuelType.ICEBOX);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addIceboxFuel(Consumer<FuelBuilderJS> builder)
    {   addIceboxFuel(NO_ID, builder);
    }

    public void addSoulspringLampFuel(ConfigIdJS id, Consumer<FuelBuilderJS> builder)
    {   addFuel(id, builder, FuelData.FuelType.SOUL_LAMP);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addSoulspringLampFuel(Consumer<FuelBuilderJS> builder)
    {   addSoulspringLampFuel(NO_ID, builder);
    }

    /*
     Item Temperature
     */

    public void addItemTemperature(ConfigIdJS id, Consumer<ItemTempBuilderJS> builder)
    {
        ItemTempBuilderJS itemTempJS = new ItemTempBuilderJS(itemTempCount++);
        builder.accept(itemTempJS);
        if (itemTempJS.itemPredicate.isEmpty())
        {   itemTempJS.itemPredicate.add(new ItemRequirement(Collections.singleton(null), null), false);
        }

        ItemTempData itemData = itemTempJS.build();
        this.addEntry(ModRegistries.ITEM_TEMP_DATA, id, itemData);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addItemTemperature(Consumer<ItemTempBuilderJS> builder)
    {   addItemTemperature(NO_ID, builder);
    }

    /*
     Drying Item
     */

    public void addDryingItem(ConfigIdJS id, Consumer<DryingItemBuilderJS> builder)
    {
        DryingItemBuilderJS dryingItemJS = new DryingItemBuilderJS();
        builder.accept(dryingItemJS);
        if (dryingItemJS.itemPredicate.isEmpty())
        {   dryingItemJS.itemPredicate.add(new ItemRequirement(Collections.singleton(null), null), false);
        }

        DryingItemData dryingData = dryingItemJS.build();
        this.addEntry(ModRegistries.DRYING_ITEM_DATA, id, dryingData);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addDryingItem(Consumer<DryingItemBuilderJS> builder)
    {   addDryingItem(NO_ID, builder);
    }

    private <K, V extends ConfigData> void addRegistryConfig(ConfigIdJS id, ResourceKey<Registry<K>> keyRegistry,
                                                             RegistryHolder<V> modRegistry,
                                                             String[] rawKeys,
                                                             Function<NegatableList<Either<TagKey<K>, OptionalHolder<K>>>, V> constructor)
    {
        NegatableList<Either<TagKey<K>, OptionalHolder<K>>> parsed = ConfigHelper.parseRegistryItems(keyRegistry, this.event.getRegistryAccess(), rawKeys);
        if (parsed.isEmpty())
        {   ColdSweat.LOGGER.error("Failed to find any {} in: {}", keyRegistry.location().getPath(), Arrays.toString(rawKeys));
            return;
        }
        V configData = constructor.apply(parsed);
        configData.setConfigType(ConfigData.Type.KUBEJS);
        this.addEntry(modRegistry, id, configData);
    }

    /*
     Biome Temperature
     */

    /**
     * @param biomes The IDs of the biomes, which can be followed by the water temperature and freezing point
     */
    public void addBiomeTemperature(ConfigIdJS id, Double minTemp, Double maxTemp, String units, Object... biomes)
    {   this.addBiomeConfig(id, minTemp, maxTemp, units, biomes, false);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addBiomeTemperature(Double minTemp, Double maxTemp, String units, Object... biomes)
    {   addBiomeTemperature(NO_ID, minTemp, maxTemp, units, biomes);
    }

    /**
     * @param biomes The IDs of the biomes, which can be followed by the water temperature and freezing point
     */
    public void addBiomeOffset(ConfigIdJS id, Double minTemp, Double maxTemp, String units, Object... biomes)
    {   this.addBiomeConfig(id, minTemp, maxTemp, units, biomes, true);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addBiomeOffset(Double minTemp, Double maxTemp, String units, Object... biomes)
    {   addBiomeOffset(NO_ID, minTemp, maxTemp, units, biomes);
    }

    private void addBiomeConfig(@Nullable ConfigIdJS id, double minTemp, double maxTemp, String units, Object[] args, boolean isOffset)
    {
        List<String> biomes = new ArrayList<>();
        List<Double> waterTemps = new ArrayList<>();
        flatten(args).forEach(arg ->
        {
            if (arg instanceof Number number) waterTemps.add(number.doubleValue());
            else biomes.add(arg.toString());
        });
        this.addRegistryConfig(id, Registries.BIOME, ModRegistries.BIOME_TEMP_DATA, biomes.toArray(new String[0]),
                               parsedBiomes -> new BiomeTempData(parsedBiomes, minTemp, maxTemp, Temperature.Units.fromID(units),
                                                                 waterTemps.stream().findFirst(), waterTemps.stream().skip(1).findFirst(), isOffset, false));
    }

    private static Stream<Object> flatten(Object arg)
    {
        if (arg instanceof Object[] array) return Arrays.stream(array).flatMap(ModRegistriesEventJS::flatten);
        if (arg instanceof Collection<?> collection) return collection.stream().flatMap(ModRegistriesEventJS::flatten);
        return Stream.of(arg);
    }

    /*
     Dimension Temperature
     */

    public void addDimensionTemperature(ConfigIdJS id, Double min, Double max, String units, String... dimensions)
    {
        this.addRegistryConfig(id, Registries.DIMENSION_TYPE, ModRegistries.DIMENSION_TEMP_DATA, dimensions,
                               parsedDimensions -> new DimensionTempData(parsedDimensions, min, max, Temperature.Units.fromID(units), false));
    }
    public void addDimensionTemperature(ConfigIdJS id, Double temperature, UnitsJS units, String... dimensions)
    {   addDimensionTemperature(id, temperature, temperature, units.units().getSerializedName(), dimensions);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addDimensionTemperature(Double min, Double max, String units, String... dimensions)
    {   addDimensionTemperature(NO_ID, min, max, units, dimensions);
    }
    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addDimensionTemperature(Double temperature, UnitsJS units, String... dimensions)
    {   addDimensionTemperature(NO_ID, temperature, units, dimensions);
    }

    public void addDimensionOffset(ConfigIdJS id, Double min, Double max, String units, String... dimensions)
    {
        this.addRegistryConfig(id, Registries.DIMENSION_TYPE, ModRegistries.DIMENSION_TEMP_DATA, dimensions,
                               parsedDimensions -> new DimensionTempData(parsedDimensions, min, max, Temperature.Units.fromID(units), true));
    }
    public void addDimensionOffset(ConfigIdJS id, Double temperature, UnitsJS units, String... dimensions)
    {   addDimensionOffset(id, temperature, temperature, units.units().getSerializedName(), dimensions);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addDimensionOffset(Double min, Double max, String units, String... dimensions)
    {   addDimensionOffset(NO_ID, min, max, units, dimensions);
    }
    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addDimensionOffset(Double temperature, UnitsJS units, String... dimensions)
    {   addDimensionOffset(NO_ID, temperature, units, dimensions);
    }

    /*
     Structure Temperature
     */

    /**
     * @param structures The IDs of the structures. The units of the temperature can be put before them, and are MC by default
     */
    public void addStructureTemperature(ConfigIdJS id, Double temperature, String... structures)
    {   this.addStructureConfig(id, temperature, structures, false);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addStructureTemperature(Double temperature, String... structures)
    {   addStructureTemperature(NO_ID, temperature, structures);
    }

    /**
     * @param structures The IDs of the structures. The units of the temperature can be put before them, and are MC by default
     */
    public void addStructureOffset(ConfigIdJS id, Double temperature, String... structures)
    {   this.addStructureConfig(id, temperature, structures, true);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addStructureOffset(Double temperature, String... structures)
    {   addStructureOffset(NO_ID, temperature, structures);
    }

    private void addStructureConfig(@Nullable ConfigIdJS id, double temperature, String[] args, boolean isOffset)
    {
        boolean hasUnits = args.length > 0 && UnitsJS.isUnits(args[0]);
        Temperature.Units units = hasUnits ? Temperature.Units.fromID(args[0]) : Temperature.Units.MC;
        String[] structures = hasUnits ? Arrays.copyOfRange(args, 1, args.length) : args;
        this.addRegistryConfig(id, Registries.STRUCTURE, ModRegistries.STRUCTURE_TEMP_DATA, structures,
                               parsedStructures -> new StructureTempData(parsedStructures, temperature, units, isOffset));
    }

    /*
     Entity Temperature
     */

    public void addEntityTemperature(ConfigIdJS id, Consumer<EntityTempBuilderJS> builder)
    {
        EntityTempBuilderJS entityTempJS = new EntityTempBuilderJS();
        builder.accept(entityTempJS);
        if (entityTempJS.entityPredicate.isEmpty())
        {   entityTempJS.entityPredicate.add(new EntityRequirement(Collections.singleton(null), null), false);
        }

        EntityTempData entityTempData = entityTempJS.build();
        this.addEntry(ModRegistries.ENTITY_TEMP_DATA, id, entityTempData);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addEntityTemperature(Consumer<EntityTempBuilderJS> builder)
    {   addEntityTemperature(NO_ID, builder);
    }

    /*
     Entity Climate
     */

    public void addEntityClimate(ConfigIdJS id, Consumer<EntityClimateBuilderJS> builder)
    {
        EntityClimateBuilderJS entityClimateJS = new EntityClimateBuilderJS();
        builder.accept(entityClimateJS);
        if (entityClimateJS.entityPredicate.isEmpty())
        {   entityClimateJS.entityPredicate.add(new EntityRequirement(Collections.singleton(null), null), false);
        }

        EntityClimateData entityClimateData = entityClimateJS.build();
        this.addEntry(ModRegistries.ENTITY_CLIMATE_DATA, id, entityClimateData);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addEntityClimate(Consumer<EntityClimateBuilderJS> builder)
    {   addEntityClimate(NO_ID, builder);
    }

    /*
     Insulating Mounts
     */

    public void addInsulatingMount(ConfigIdJS id, Consumer<InsulatingMountBuilderJS> builder)
    {
        InsulatingMountBuilderJS insulatingMountJS = new InsulatingMountBuilderJS();
        builder.accept(insulatingMountJS);
        if (insulatingMountJS.entityPredicate.isEmpty())
        {   insulatingMountJS.entityPredicate.add(new EntityRequirement(Collections.singleton(null), null), false);
        }

        MountData mountData = insulatingMountJS.build();
        this.addEntry(ModRegistries.MOUNT_DATA, id, mountData);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addInsulatingMount(Consumer<InsulatingMountBuilderJS> builder)
    {   addInsulatingMount(NO_ID, builder);
    }

    /*
     Spawn Biomes
     */

    public void addSpawnBiomes(ConfigIdJS id, Consumer<SpawnBiomeBuilderJS> builder)
    {
        SpawnBiomeBuilderJS spawnBiomeJS = new SpawnBiomeBuilderJS();
        builder.accept(spawnBiomeJS);
        SpawnBiomeData spawnBiomeData = spawnBiomeJS.build();
        this.addEntry(ModRegistries.ENTITY_SPAWN_BIOME_DATA, id, spawnBiomeData);
    }

    /**
     * @deprecated Use the version with an ID instead
     */
    @Deprecated
    public void addSpawnBiomes(Consumer<SpawnBiomeBuilderJS> builder)
    {   addSpawnBiomes(NO_ID, builder);
    }

    /*
     TempModifier
     */

    /**
     * @deprecated Use the {@code ColdSweatEvents.registerTempModifiers} event instead.
     */
    @Deprecated
    public void addTempModifier(String id, Function<TempModifierDataJS, Function<Double, Double>> constructor)
    {
        ResourceLocation key = ResourceLocation.parse(id);
        if (key.getNamespace().equals("minecraft"))
        {   ColdSweat.LOGGER.error("KubeJS: Non-Minecraft namespace required for TempModifier IDs (i.e. mymod:my_modifier)");
            return;
        }
        ColdSweat.LOGGER.warn("KubeJS: Registering TempModifier {} through ColdSweatEvents.registries is deprecated. Use ColdSweatEvents.registerTempModifiers instead.", key);
        TempModifierRegistry.register(key, () -> new TempModifierJS(key, constructor));
    }
}
