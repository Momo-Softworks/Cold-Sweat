package com.momosoftworks.coldsweat.config;

import com.google.common.collect.BiMap;
import com.google.common.collect.HashBiMap;
import com.google.common.collect.Multimap;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.api.insulation.slot.ScalingFormula;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.common.entity.data.Preference;
import com.momosoftworks.coldsweat.compat.CompatManager;
import com.momosoftworks.coldsweat.config.enums.GraceMode;
import com.momosoftworks.coldsweat.config.enums.InsulationVisibility;
import com.momosoftworks.coldsweat.config.enums.WaterEffectSetting;
import com.momosoftworks.coldsweat.config.spec.*;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.configuration.*;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;
import com.momosoftworks.coldsweat.data.codec.util.IntegerBounds;
import com.momosoftworks.coldsweat.data.tag.ModBlockTags;
import com.momosoftworks.coldsweat.data.tag.ModDimensionTags;
import com.momosoftworks.coldsweat.data.tag.ModEffectTags;
import com.momosoftworks.coldsweat.data.tag.ModItemTags;
import com.momosoftworks.coldsweat.util.math.RegistryMultiMap;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import com.momosoftworks.coldsweat.util.serialization.DynamicHolder;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.util.thread.EffectiveSide;
import org.apache.logging.log4j.util.TriConsumer;
import org.joml.Vector2i;

import javax.annotation.Nullable;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static com.momosoftworks.coldsweat.util.serialization.DynamicHolder.SyncType;

/**
 * Holds almost all configs for Cold Sweat in memory for easy access.
 * Handles syncing configs between the client/server.
 */
public class ConfigSettings
{
    public static final BiMap<ResourceLocation, DynamicHolder<?>> CONFIG_SETTINGS = HashBiMap.create();
    // Settings that are filled from a registry's entries
    public static final Map<DynamicHolder<?>, RegistryHolder<?>> REGISTRY_SETTINGS = new HashMap<>();
    public static final BiMap<ResourceLocation, DynamicHolder<?>> CLIENT_SETTINGS = HashBiMap.create();

    public static Difficulty DEFAULT_DIFFICULTY = Difficulty.NORMAL;

    // Settings visible in the config screen
    public static final DynamicHolder<Difficulty> DIFFICULTY;
    public static final DynamicHolder<Double> MAX_TEMP;
    public static final DynamicHolder<Double> MIN_TEMP;
    public static final DynamicHolder<Double> TEMP_RATE;
    public static final DynamicHolder<Double> TEMP_DAMAGE;
    public static final DynamicHolder<Integer> TEMPERATURE_HURT_INTERVAL;
    public static final DynamicHolder<Boolean> FIRE_RESISTANCE_ENABLED;
    public static final DynamicHolder<Boolean> ICE_RESISTANCE_ENABLED;
    public static final DynamicHolder<Boolean> USE_PEACEFUL_MODE;
    public static final DynamicHolder<Boolean> REQUIRE_THERMOMETER;
    public static final DynamicHolder<Integer> GRACE_LENGTH;
    public static final DynamicHolder<GraceMode> GRACE_SETTING;
    public static final DynamicHolder<Boolean> SHOW_GRACE;

    // Other Difficulty Settings
    public static final DynamicHolder<Double> HEARTS_FREEZING_PERCENTAGE;
    public static final DynamicHolder<Double> COLD_MINING_IMPAIRMENT;
    public static final DynamicHolder<Double> COLD_MOVEMENT_SLOWDOWN;
    public static final DynamicHolder<Double> COLD_KNOCKBACK_REDUCTION;
    public static final DynamicHolder<Double> HEATSTROKE_FOG_DISTANCE;
    public static final DynamicHolder<Double> HEAT_HUNGER_DRAIN;

    // World Settings
    public static final DynamicHolder<Integer> HOTTEST_TIME;
    public static final DynamicHolder<Integer> COLDEST_TIME;
    public static final DynamicHolder<Multimap<Holder<Biome>, BiomeTempData>> BIOME_TEMPS;
    public static final DynamicHolder<Multimap<Holder<Biome>, BiomeTempData>> BIOME_OFFSETS;
    public static final DynamicHolder<Map<Holder<DimensionType>, DimensionTempData>> DIMENSION_TEMPS;
    public static final DynamicHolder<Map<Holder<DimensionType>, DimensionTempData>> DIMENSION_OFFSETS;
    public static final DynamicHolder<Map<Holder<Structure>, StructureTempData>> STRUCTURE_TEMPS;
    public static final DynamicHolder<Map<Holder<Structure>, StructureTempData>> STRUCTURE_OFFSETS;
    public static final DynamicHolder<Multimap<DimensionType, DepthTempData>> DEPTH_REGIONS;
    public static final DynamicHolder<Boolean> CHECK_SLEEP_CONDITIONS;
    public static final DynamicHolder<SeasonalTempData> SUMMER_TEMPS;
    public static final DynamicHolder<SeasonalTempData> AUTUMN_TEMPS;
    public static final DynamicHolder<SeasonalTempData> WINTER_TEMPS;
    public static final DynamicHolder<SeasonalTempData> SPRING_TEMPS;
    public static final DynamicHolder<Double> SHADE_TEMP_OFFSET;

    // Block settings
    public static final DynamicHolder<Integer> BLOCK_RANGE;
    public static final DynamicHolder<Boolean> COLD_SOUL_FIRE;
    public static final DynamicHolder<Set<Block>> THERMAL_SOURCE_SPREAD_WHITELIST;
    public static final DynamicHolder<Set<Block>> THERMAL_SOURCE_SPREAD_BLACKLIST;
    public static final DynamicHolder<Double> THERMAL_SOURCE_STRENGTH;

    public static final DynamicHolder<Boolean> SMART_HEARTH;
    public static final DynamicHolder<Integer> HEARTH_MAX_RANGE;
    public static final DynamicHolder<Integer> HEARTH_RANGE;
    public static final DynamicHolder<Integer> HEARTH_MAX_VOLUME;
    public static final DynamicHolder<Integer> HEARTH_WARM_UP_TIME;
    public static final DynamicHolder<Integer> HEARTH_MAX_INSULATION;
    public static final DynamicHolder<Integer> HEARTH_FUEL_INTERVAL;

    public static final DynamicHolder<Boolean> SMART_BOILER;
    public static final DynamicHolder<Integer> BOILER_MAX_RANGE;
    public static final DynamicHolder<Integer> BOILER_RANGE;
    public static final DynamicHolder<Integer> BOILER_MAX_VOLUME;
    public static final DynamicHolder<Integer> BOILER_WARM_UP_TIME;
    public static final DynamicHolder<Integer> BOILER_MAX_INSULATION;
    public static final DynamicHolder<Integer> BOILER_FUEL_INTERVAL;

    public static final DynamicHolder<Boolean> SMART_ICEBOX;
    public static final DynamicHolder<Integer> ICEBOX_MAX_RANGE;
    public static final DynamicHolder<Integer> ICEBOX_RANGE;
    public static final DynamicHolder<Integer> ICEBOX_MAX_VOLUME;
    public static final DynamicHolder<Integer> ICEBOX_WARM_UP_TIME;
    public static final DynamicHolder<Integer> ICEBOX_MAX_INSULATION;
    public static final DynamicHolder<Integer> ICEBOX_FUEL_INTERVAL;

    public static final DynamicHolder<Integer> THERMOREGULATOR_INSULATION;

    public static final DynamicHolder<List<Block>> SLEEP_CHECK_IGNORE_BLOCKS;
    public static final DynamicHolder<Boolean> USE_CUSTOM_WATER_FREEZE_BEHAVIOR;
    public static final DynamicHolder<Boolean> USE_CUSTOM_ICE_DROPS;

    // Item settings
    public static final DynamicHolder<Map<ResourceLocation, InsulationTypeData>> INSULATION_TYPES;
    public static final DynamicHolder<Multimap<Item, InsulatorData>> INSULATION_ITEMS;
    public static final DynamicHolder<Multimap<Item, InsulatorData>> INSULATING_ARMORS;
    public static final DynamicHolder<Multimap<Item, InsulatorData>> INSULATING_CURIOS;
    public static final DynamicHolder<ScalingFormula> INSULATION_SLOTS;
    public static final DynamicHolder<Multimap<Item, ItemInsulationSlotsData>> INSULATION_SLOT_OVERRIDES;
    public static final DynamicHolder<List<Item>> INSULATION_BLACKLIST;
    public static final DynamicHolder<Multimap<Item, DryingItemData>> DRYING_ITEMS;

    public static final DynamicHolder<Multimap<Item, FoodData>> FOOD_TEMPERATURES;

    public static final DynamicHolder<Multimap<Item, ItemTempData>> ITEM_TEMPERATURES;

    public static final DynamicHolder<Integer> WATERSKIN_CONSUME_STRENGTH;
    public static final DynamicHolder<Double> WATERSKIN_NEUTRALIZE_SPEED;
    public static final DynamicHolder<Integer> WATERSKIN_USES;
    public static final DynamicHolder<Double> SOULSPRING_LAMP_STRENGTH;

    public static final DynamicHolder<List<Holder<DimensionType>>> LAMP_DIMENSIONS;

    public static final DynamicHolder<Multimap<Item, FuelData>> BOILER_FUEL;
    public static final DynamicHolder<Multimap<Item, FuelData>> ICEBOX_FUEL;
    public static final DynamicHolder<Multimap<Item, FuelData>> HEARTH_FUEL;
    public static final DynamicHolder<Multimap<Item, FuelData>> SOULSPRING_LAMP_FUEL;

    public static final DynamicHolder<Boolean> HEARTH_POTIONS_ENABLED;
    public static final DynamicHolder<List<Holder<MobEffect>>> HEARTH_POTION_BLACKLIST;

    public static final DynamicHolder<Boolean> HEAT_DRAINS_BACKTANK;
    public static final DynamicHolder<Boolean> COLD_DRAINS_BACKTANK;

    // Entity Settings
    public static final DynamicHolder<EntityDropData> FUR_TIMINGS;
    public static final DynamicHolder<EntityDropData> SHED_TIMINGS;
    public static final DynamicHolder<Boolean> CHAMELEON_SHED_AUTOMATICALLY;
    public static final DynamicHolder<Integer> CHAMELEON_SHED_TIME_LIMIT;
    public static final DynamicHolder<Multimap<Holder<Biome>, SpawnBiomeData>> ENTITY_SPAWN_BIOMES;
    public static final DynamicHolder<Multimap<EntityType<?>, MountData>> INSULATED_MOUNTS;
    public static final DynamicHolder<Multimap<EntityType<?>, EntityTempData>> ENTITY_TEMPERATURES;
    public static final DynamicHolder<Multimap<EntityType<?>, EntityClimateData>> ENTITY_CLIMATES;
    public static final DynamicHolder<Multimap<EntityType<?>, TempEffectsData>> ENTITY_TEMP_EFFECTS;
    public static final DynamicHolder<Boolean> ENABLE_ENTITY_CLIMATES;
    public static final DynamicHolder<Boolean> ADVANCED_ENTITY_TEMPERATURE;

    // Misc Settings
    public static final DynamicHolder<List<ResourceLocation>> DISABLED_MODIFIERS;
    public static final DynamicHolder<Double> MODIFIER_TICK_RATE;
    public static final DynamicHolder<Double> DRYOFF_SPEED;
    public static final DynamicHolder<Double> WATER_SOAK_SPEED;
    public static final DynamicHolder<Double> RAIN_SOAK_SPEED;
    public static final DynamicHolder<Double> MAX_RAIN_SOAK;
    public static final DynamicHolder<Double> ACCLIMATION_SPEED;
    public static final DynamicHolder<Pair<Double, Double>> MIN_ACCLIMATION_RANGE;
    public static final DynamicHolder<Pair<Double, Double>> MAX_ACCLIMATION_RANGE;
    public static final DynamicHolder<List<String>> DISABLED_MOD_COMPAT;

    // Client Settings
    /* NULL ON THE SERVER */
    public static final DynamicHolder<Temperature.Units> UNITS;
    public static final DynamicHolder<Integer> TEMP_OFFSET;
    public static final DynamicHolder<Double> TEMP_SMOOTHING;

    public static final DynamicHolder<Vector2i> BODY_ICON_POS;
    public static final DynamicHolder<Boolean> BODY_ICON_ENABLED;
    public static final DynamicHolder<Boolean> MOVE_BODY_ICON_WHEN_ADVANCED;

    public static final DynamicHolder<Vector2i> BODY_READOUT_POS;
    public static final DynamicHolder<Boolean> BODY_READOUT_ENABLED;

    public static final DynamicHolder<Vector2i> WORLD_GAUGE_POS;
    public static final DynamicHolder<Boolean> WORLD_GAUGE_ENABLED;

    public static final DynamicHolder<Vector2i> FOOD_EFFECTS_POS;
    public static final DynamicHolder<Boolean> FOOD_EFFECTS_ENABLED;

    public static final DynamicHolder<Boolean> CUSTOM_HOTBAR_LAYOUT;
    public static final DynamicHolder<Boolean> ICON_BOBBING;

    public static final DynamicHolder<Boolean> HEARTH_DEBUG;

    public static final DynamicHolder<Boolean> SHOW_CONFIG_BUTTON;
    public static final DynamicHolder<Vector2i> CONFIG_BUTTON_POS;

    public static final DynamicHolder<Boolean> DISTORTION_EFFECTS;
    public static final DynamicHolder<Boolean> HIGH_CONTRAST;

    public static final DynamicHolder<Boolean> SHOW_CREATIVE_WARNING;
    public static final DynamicHolder<InsulationVisibility> INSULATION_VISIBILITY;
    public static final DynamicHolder<Boolean> EXPAND_TOOLTIPS;
    public static final DynamicHolder<Boolean> ENABLE_HINTS;

    public static final DynamicHolder<WaterEffectSetting> WATER_EFFECT_SETTING;
    public static final DynamicHolder<Double> WATER_DROPLET_OPACITY;
    public static final DynamicHolder<IntegerBounds> WATER_DROPLET_SCALE;

    public static final DynamicHolder<Boolean> ANIMATED_SOULSPRING_LAMP_MODEL;
    public static final DynamicHolder<Boolean> POSE_SOULSPRING_LAMP;

    public static final DynamicHolder<Preference.WaterskinAction> WATERSKIN_USE_PRIMARY;
    public static final DynamicHolder<Preference.WaterskinAction> WATERSKIN_USE_SECONDARY;

    public static final DynamicHolder<Boolean> SHOW_FROZEN_HEALTH;
    public static final DynamicHolder<Double> FREEZING_OVERLAY_OPACITY;
    public static final DynamicHolder<Double> SHIVER_INTENSITY;
    public static final DynamicHolder<Double> HEATSTROKE_BORDER_OPACITY;
    public static final DynamicHolder<Double> HEATSTROKE_BLUR_AMOUNT;
    public static final DynamicHolder<Double> HEATSTROKE_SWAY_AMOUNT;
    public static final DynamicHolder<Double> HEATSTROKE_SWAY_SPEED;


    // Makes the settings instantiation collapsible & easier to read
    static
    {
        DIFFICULTY = addSyncedSetting(ColdSweat.createKey("difficulty"), () -> Difficulty.NORMAL, holder -> holder.set(Difficulty.byId(MainSettingsConfig.DIFFICULTY.get())),
        Difficulty.CODEC,
        (difficulty) -> MainSettingsConfig.DIFFICULTY.set(difficulty.getId()),
        SyncType.BOTH_WAYS);

        MAX_TEMP = addSyncedSetting(ColdSweat.createKey("max_temp"), () -> 1.7, holder -> holder.set(MainSettingsConfig.MAX_HABITABLE_TEMPERATURE.get()),
        ExtraCodecs.DOUBLE,
        (temp) -> MainSettingsConfig.MAX_HABITABLE_TEMPERATURE.set(temp),
        SyncType.BOTH_WAYS);

        MIN_TEMP = addSyncedSetting(ColdSweat.createKey("min_temp"), () -> 0.5, holder -> holder.set(MainSettingsConfig.MIN_HABITABLE_TEMPERATURE.get()),
        ExtraCodecs.DOUBLE,
        (temp) -> MainSettingsConfig.MIN_HABITABLE_TEMPERATURE.set(temp),
        SyncType.BOTH_WAYS);

        TEMP_RATE = addSyncedSetting(ColdSweat.createKey("temp_rate"), () -> 1d, holder -> holder.set(MainSettingsConfig.TEMP_RATE_MULTIPLIER.get()),
        ExtraCodecs.DOUBLE,
        (rate) -> MainSettingsConfig.TEMP_RATE_MULTIPLIER.set(rate),
        SyncType.BOTH_WAYS);

        TEMP_DAMAGE = addSyncedSetting(ColdSweat.createKey("temp_damage"), () -> 2d, holder -> holder.set(MainSettingsConfig.TEMP_DAMAGE.get()),
        ExtraCodecs.DOUBLE,
        (damage) -> MainSettingsConfig.TEMP_DAMAGE.set(damage),
        SyncType.BOTH_WAYS);

        TEMPERATURE_HURT_INTERVAL = addSyncedSetting(ColdSweat.createKey("temperature_hurt_interval"), () -> 40, holder -> holder.set(MainSettingsConfig.TEMPERATURE_HURT_INTERVAL.get()),
        Codec.INT,
        (interval) -> MainSettingsConfig.TEMPERATURE_HURT_INTERVAL.set(interval),
        SyncType.BOTH_WAYS);

        FIRE_RESISTANCE_ENABLED = addSyncedSetting(ColdSweat.createKey("fire_resistance_enabled"), () -> true, holder -> holder.set(ItemSettingsConfig.FIRE_RESISTANCE_BLOCKS_OVERHEATING.get()),
        Codec.BOOL,
        (enabled) -> ItemSettingsConfig.FIRE_RESISTANCE_BLOCKS_OVERHEATING.set(enabled),
        SyncType.BOTH_WAYS);

        ICE_RESISTANCE_ENABLED = addSyncedSetting(ColdSweat.createKey("ice_resistance_enabled"), () -> true, holder -> holder.set(ItemSettingsConfig.ICE_RESISTANCE_BLOCKS_FREEZING.get()),
        Codec.BOOL,
        (enabled) -> ItemSettingsConfig.ICE_RESISTANCE_BLOCKS_FREEZING.set(enabled),
        SyncType.BOTH_WAYS);

        USE_PEACEFUL_MODE = addSyncedSetting(ColdSweat.createKey("use_peaceful"), () -> true, holder -> holder.set(MainSettingsConfig.NULLIFY_IN_PEACEFUL.get()),
        Codec.BOOL,
        (usePeaceful) -> MainSettingsConfig.NULLIFY_IN_PEACEFUL.set(usePeaceful),
        SyncType.BOTH_WAYS);

        REQUIRE_THERMOMETER = addSyncedSetting(ColdSweat.createKey("require_thermometer"), () -> true, holder -> holder.set(ItemSettingsConfig.REQUIRE_THERMOMETER.get()),
        Codec.BOOL,
        (requireThermometer) -> ItemSettingsConfig.REQUIRE_THERMOMETER.set(requireThermometer),
        SyncType.BOTH_WAYS);

        GRACE_LENGTH = addSyncedSetting(ColdSweat.createKey("grace_length"), () -> 6000, holder -> holder.set(MainSettingsConfig.GRACE_PERIOD_LENGTH.get()),
        Codec.INT,
        (length) -> MainSettingsConfig.GRACE_PERIOD_LENGTH.set(length),
        SyncType.BOTH_WAYS);

        GRACE_SETTING = addSyncedSetting(ColdSweat.createKey("grace_setting"), () -> GraceMode.JOIN_OR_RESPAWN, holder -> holder.set(GraceMode.byName(MainSettingsConfig.GRACE_PERIOD_MODE.get())),
        GraceMode.CODEC,
        (setting) -> MainSettingsConfig.GRACE_PERIOD_MODE.set(setting.getSerializedName()),
        SyncType.BOTH_WAYS);

        SHOW_GRACE = addSyncedSetting(ColdSweat.createKey("show_grace"), () -> true, holder -> holder.set(MainSettingsConfig.SHOW_GRACE_EFFECT.get()),
        Codec.BOOL,
        (show) -> MainSettingsConfig.SHOW_GRACE_EFFECT.set(show),
        SyncType.BOTH_WAYS);


        HEARTS_FREEZING_PERCENTAGE = addSyncedSetting(ColdSweat.createKey("hearts_freezing_percentage"), () -> 0.5, holder -> holder.set(MainSettingsConfig.FREEZING_HEARTS.get()),
        ExtraCodecs.DOUBLE,
        (percentage) -> MainSettingsConfig.FREEZING_HEARTS.set(percentage),
        SyncType.BOTH_WAYS);

        COLD_MINING_IMPAIRMENT = addSyncedSetting(ColdSweat.createKey("cold_mining_slowdown"), () -> 0.5, holder -> holder.set(MainSettingsConfig.COLD_MINING.get()),
        ExtraCodecs.DOUBLE,
        (slowdown) -> MainSettingsConfig.COLD_MINING.set(slowdown),
        SyncType.BOTH_WAYS);

        COLD_MOVEMENT_SLOWDOWN = addSyncedSetting(ColdSweat.createKey("cold_movement_slowdown"), () -> 0.5, holder -> holder.set(MainSettingsConfig.COLD_MOVEMENT.get()),
        ExtraCodecs.DOUBLE,
        (slowdown) -> MainSettingsConfig.COLD_MOVEMENT.set(slowdown),
        SyncType.BOTH_WAYS);

        COLD_KNOCKBACK_REDUCTION = addSyncedSetting(ColdSweat.createKey("cold_knockback_reduction"), () -> 0.5, holder -> holder.set(MainSettingsConfig.COLD_KNOCKBACK.get()),
        ExtraCodecs.DOUBLE,
        (reduction) -> MainSettingsConfig.COLD_KNOCKBACK.set(reduction),
        SyncType.BOTH_WAYS);

        HEAT_HUNGER_DRAIN = addSyncedSetting(ColdSweat.createKey("heat_hunger_drain"), () -> 1.0, holder -> holder.set(MainSettingsConfig.HEAT_HUNGER.get()),
        ExtraCodecs.DOUBLE,
        (drain) -> MainSettingsConfig.HEAT_HUNGER.set(drain),
        SyncType.BOTH_WAYS);

        HEATSTROKE_FOG_DISTANCE = addSyncedSetting(ColdSweat.createKey("heatstroke_fog_distance"), () -> 6d, holder -> holder.set(MainSettingsConfig.HEATSTROKE_FOG.get()),
        ExtraCodecs.DOUBLE,
        (distance) -> MainSettingsConfig.HEATSTROKE_FOG.set(distance),
        SyncType.BOTH_WAYS);


        HOTTEST_TIME = addSyncedSetting(ColdSweat.createKey("hottest_time"), () -> 6000, holder -> holder.set(WorldSettingsConfig.HOTTEST_TIME.get()),
        Codec.INT,
        (time) -> WorldSettingsConfig.HOTTEST_TIME.set(time),
        SyncType.BOTH_WAYS);

        COLDEST_TIME = addSyncedSetting(ColdSweat.createKey("coldest_time"), () -> 18000, holder -> holder.set(WorldSettingsConfig.COLDEST_TIME.get()),
        Codec.INT,
        (time) -> WorldSettingsConfig.COLDEST_TIME.set(time),
        SyncType.BOTH_WAYS);

        BIOME_TEMPS = addOrderedRegistryMultimap(ColdSweat.createKey("biome_temps"), ModRegistries.BIOME_TEMP_DATA, data -> !data.isOffset(),
                                                 (data, registryAccess) -> RegistryHelper.getHolders(Registries.BIOME, data.biomes(), registryAccess),
                                                 ExtraCodecs.registryMultimapCodec(Registries.BIOME, BiomeTempData.CODEC));

        BIOME_OFFSETS = addOrderedRegistryMultimap(ColdSweat.createKey("biome_offsets"), ModRegistries.BIOME_TEMP_DATA, BiomeTempData::isOffset,
                                                   (data, registryAccess) -> RegistryHelper.getHolders(Registries.BIOME, data.biomes(), registryAccess),
                                                   ExtraCodecs.registryMultimapCodec(Registries.BIOME, BiomeTempData.CODEC));

        DIMENSION_TEMPS = addRegistryMap(ColdSweat.createKey("dimension_temps"), ModRegistries.DIMENSION_TEMP_DATA, data -> !data.isOffset(),
                                         (data, registryAccess) -> RegistryHelper.getHolders(Registries.DIMENSION_TYPE, data.dimensions(), registryAccess),
                                         ExtraCodecs.registryMapCodec(Registries.DIMENSION_TYPE, DimensionTempData.CODEC));

        DIMENSION_OFFSETS = addRegistryMap(ColdSweat.createKey("dimension_offsets"), ModRegistries.DIMENSION_TEMP_DATA, DimensionTempData::isOffset,
                                           (data, registryAccess) -> RegistryHelper.getHolders(Registries.DIMENSION_TYPE, data.dimensions(), registryAccess),
                                           ExtraCodecs.registryMapCodec(Registries.DIMENSION_TYPE, DimensionTempData.CODEC));

        STRUCTURE_TEMPS = addRegistryMap(ColdSweat.createKey("structure_temperatures"), ModRegistries.STRUCTURE_TEMP_DATA, data -> !data.isOffset(),
                                         (data, registryAccess) -> RegistryHelper.getHolders(Registries.STRUCTURE, data.structures(), registryAccess),
                                         null);

        STRUCTURE_OFFSETS = addRegistryMap(ColdSweat.createKey("structure_offsets"), ModRegistries.STRUCTURE_TEMP_DATA, StructureTempData::isOffset,
                                           (data, registryAccess) -> RegistryHelper.getHolders(Registries.STRUCTURE, data.structures(), registryAccess),
                                           null);

        SHADE_TEMP_OFFSET = addSetting(ColdSweat.createKey("overcast_temp_offset"), () -> 0.35, holder ->
        {
            Codec<Double> codec = TomlCodec.create(instance -> instance.group(
                    TomlCodec.element(ExtraCodecs.DOUBLE, "offset").forGetter(offset -> offset),
                    TomlCodec.optionalElement(Temperature.Units.CODEC, "units", Temperature.Units.MC).forGetter(offset -> Temperature.Units.MC)
            ).apply(instance, (offset, units) -> Temperature.convert(offset, units, Temperature.Units.MC, false)));
            ConfigHelper.loadToml(WorldSettingsConfig.SHADE_TEMP_OFFSET, codec, holder);
        });

        BiConsumer<CSConfigSpec.ConfigValue<List<?>>, DynamicHolder<SeasonalTempData>> seasonLoader = (config, holder) ->
        {   if (!CompatManager.getSeasonsMods().isEmpty()) ConfigHelper.loadToml(config, SeasonalTempData.TOML_CODEC, holder);
        };
        SUMMER_TEMPS = addSetting(ColdSweat.createKey("summer_temps"), SeasonalTempData::new, holder -> seasonLoader.accept(WorldSettingsConfig.SUMMER_TEMPERATURES, holder));
        AUTUMN_TEMPS = addSetting(ColdSweat.createKey("autumn_temps"), SeasonalTempData::new, holder -> seasonLoader.accept(WorldSettingsConfig.AUTUMN_TEMPERATURES, holder));
        WINTER_TEMPS = addSetting(ColdSweat.createKey("winter_temps"), SeasonalTempData::new, holder -> seasonLoader.accept(WorldSettingsConfig.WINTER_TEMPERATURES, holder));
        SPRING_TEMPS = addSetting(ColdSweat.createKey("spring_temps"), SeasonalTempData::new, holder -> seasonLoader.accept(WorldSettingsConfig.SPRING_TEMPERATURES, holder));

        DEPTH_REGIONS = addRegistryMultimap(ColdSweat.createKey("depth_regions"), ModRegistries.DEPTH_TEMP_DATA, data -> true,
                                            (data, registryAccess) -> RegistryHelper.getHolders(Registries.DIMENSION_TYPE, data.dimensions(), registryAccess).stream().map(Holder::value).toList(),
                                            null, false);

        BOILER_FUEL = addRegistryMultimap(ColdSweat.createKey("boiler_fuel_items"), ModRegistries.FUEL_DATA, data -> data.fuelType() == FuelData.FuelType.BOILER,
                                          (data, registryAccess) -> RegistryHelper.getItems(data.item()),
                                          null, false);
        ICEBOX_FUEL = addRegistryMultimap(ColdSweat.createKey("icebox_fuel_items"), ModRegistries.FUEL_DATA, data -> data.fuelType() == FuelData.FuelType.ICEBOX,
                                          (data, registryAccess) -> RegistryHelper.getItems(data.item()),
                                          null, false);
        HEARTH_FUEL = addRegistryMultimap(ColdSweat.createKey("hearth_fuel_items"), ModRegistries.FUEL_DATA, data -> data.fuelType() == FuelData.FuelType.HEARTH,
                                          (data, registryAccess) -> RegistryHelper.getItems(data.item()),
                                          null, false);

        SOULSPRING_LAMP_FUEL = addRegistryMultimap(ColdSweat.createKey("lamp_fuel_items"), ModRegistries.FUEL_DATA, data -> data.fuelType() == FuelData.FuelType.SOUL_LAMP,
                                                   (data, registryAccess) -> RegistryHelper.getItems(data.item()),
                                                   ExtraCodecs.builtinMultimapCodec(BuiltInRegistries.ITEM, FuelData.CODEC), false);

        HEARTH_POTIONS_ENABLED = addSetting(ColdSweat.createKey("hearth_potions_enabled"), () -> true, holder -> holder.set(ItemSettingsConfig.ALLOW_POTIONS_IN_HEARTH.get()));
        HEARTH_POTION_BLACKLIST = addSetting(ColdSweat.createKey("hearth_potion_blacklist"), ArrayList::new, holder ->
        {
            holder.get().addAll(ItemSettingsConfig.HEARTH_POTION_BLACKLIST.get().stream().flatMap(entry -> BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(entry)).stream()).toList());
            holder.get().addAll(getTagged(BuiltInRegistries.MOB_EFFECT, ModEffectTags.HEARTH_BLACKLISTED, "hearth potion blacklist").stream().map(BuiltInRegistries.MOB_EFFECT::wrapAsHolder).toList());
        });

        INSULATION_TYPES = addSyncedSetting(ColdSweat.createKey("insulation_types"), HashMap::new, holder -> {},
        Codec.unboundedMap(ResourceLocation.CODEC, InsulationTypeData.CODEC),
        (saver) -> {},
        SyncType.ONE_WAY);

        INSULATION_ITEMS = addRegistryMultimap(ColdSweat.createKey("insulation_items"), ModRegistries.INSULATOR_DATA, data -> data.slot() == Insulation.Slot.ITEM,
                                               (data, registryAccess) -> RegistryHelper.getItems(data.item()),
                                               ExtraCodecs.builtinMultimapCodec(BuiltInRegistries.ITEM, InsulatorData.CODEC), false);

        INSULATING_ARMORS = addRegistryMultimap(ColdSweat.createKey("insulating_armors"), ModRegistries.INSULATOR_DATA, data -> data.slot() == Insulation.Slot.ARMOR,
                                                (data, registryAccess) -> RegistryHelper.getItems(data.item()),
                                                ExtraCodecs.builtinMultimapCodec(BuiltInRegistries.ITEM, InsulatorData.CODEC), false);

        INSULATING_CURIOS = addRegistryMultimap(ColdSweat.createKey("insulating_curios"), ModRegistries.INSULATOR_DATA, data -> data.slot() == Insulation.Slot.CURIO && CompatManager.isCuriosLoaded(),
                                                (data, registryAccess) -> RegistryHelper.getItems(data.item()),
                                                ExtraCodecs.builtinMultimapCodec(BuiltInRegistries.ITEM, InsulatorData.CODEC), false);

        INSULATION_SLOTS = addSyncedSetting(ColdSweat.createKey("insulation_slots"), () -> new ScalingFormula.Static(0, 0, 0, 0),
        holder -> ConfigHelper.loadToml(ItemSettingsConfig.INSULATION_SLOTS, ScalingFormula.tomlCodec(), holder),
        ScalingFormula.getCodec(),
        (saver) -> ConfigHelper.saveToml(ItemSettingsConfig.INSULATION_SLOTS, ScalingFormula.tomlCodec(), saver),
        SyncType.BOTH_WAYS);

        INSULATION_SLOT_OVERRIDES = addRegistryMultimap(ColdSweat.createKey("insulation_slot_overrides"), ModRegistries.INSULATION_SLOTS_DATA, data -> true,
                                                        (data, registryAccess) -> RegistryHelper.getItems(data.item()),
                                                        ExtraCodecs.builtinMultimapCodec(BuiltInRegistries.ITEM, ItemInsulationSlotsData.CODEC), false);

        INSULATION_BLACKLIST = addSetting(ColdSweat.createKey("insulation_blacklist"), ArrayList::new, holder ->
        {
            holder.get().addAll(ItemSettingsConfig.INSULATION_BLACKLIST.get().stream().map(entry -> BuiltInRegistries.ITEM.get(ResourceLocation.parse(entry))).toList());
            holder.get().addAll(getTagged(BuiltInRegistries.ITEM, ModItemTags.NOT_INSULATABLE, "insulation blacklist"));
        });

        DRYING_ITEMS = addRegistryMultimap(ColdSweat.createKey("drying_items"), ModRegistries.DRYING_ITEM_DATA, data -> true,
                                           (data, registryAccess) -> RegistryHelper.getItems(data.item()),
                                           ExtraCodecs.builtinMultimapCodec(BuiltInRegistries.ITEM, DryingItemData.CODEC), false);

        CHECK_SLEEP_CONDITIONS = addSyncedSetting(ColdSweat.createKey("check_sleep_conditions"), () -> true, holder -> holder.set(WorldSettingsConfig.SHOULD_CHECK_SLEEP.get()),
        Codec.BOOL,
        (saver) -> WorldSettingsConfig.SHOULD_CHECK_SLEEP.set(saver),
        SyncType.BOTH_WAYS);

        SLEEP_CHECK_IGNORE_BLOCKS = addSyncedSetting(ColdSweat.createKey("sleep_check_override_blocks"), ArrayList::new, holder ->
        {
            var blocks = ConfigHelper.getBlocks(WorldSettingsConfig.SLEEPING_OVERRIDE_BLOCKS.get().toArray(new String[0]));
            holder.get().addAll(RegistryHelper.mapRegistryTagList(BuiltInRegistries.BLOCK, blocks));
            holder.get().addAll(getTagged(BuiltInRegistries.BLOCK, ModBlockTags.IGNORE_SLEEP_CHECK, "sleep check override blocks"));
        },
        BuiltInRegistries.BLOCK.byNameCodec().listOf(),
        (saver) -> {},
        SyncType.ONE_WAY);

        USE_CUSTOM_WATER_FREEZE_BEHAVIOR = addSetting(ColdSweat.createKey("custom_freeze_check"), () -> true, holder -> holder.set(WorldSettingsConfig.CUSTOM_WATER_FREEZE_BEHAVIOR.get()));

        USE_CUSTOM_ICE_DROPS = addSetting(ColdSweat.createKey("custom_ice_drops"), () -> true, holder -> holder.set(WorldSettingsConfig.CUSTOM_ICE_DROPS.get()));

        FOOD_TEMPERATURES = addRegistryMultimap(ColdSweat.createKey("food_temperatures"), ModRegistries.FOOD_DATA, data -> true,
                                                (data, registryAccess) -> RegistryHelper.getItems(data.item()),
                                                ExtraCodecs.builtinMultimapCodec(BuiltInRegistries.ITEM, FoodData.CODEC), false);

        ITEM_TEMPERATURES = addRegistryMultimap(ColdSweat.createKey("item_temperatures"), ModRegistries.ITEM_TEMP_DATA, data -> true,
                                                (data, registryAccess) -> RegistryHelper.getItems(data.item()),
                                                ExtraCodecs.builtinMultimapCodec(BuiltInRegistries.ITEM, ItemTempData.CODEC), false);

        WATERSKIN_CONSUME_STRENGTH = addSyncedSetting(ColdSweat.createKey("waterskin_consume_strength"), () -> 50, holder -> holder.set(ItemSettingsConfig.WATERSKIN_CONSUME_STRENGTH.get()),
        Codec.INT,
        (saver) -> ItemSettingsConfig.WATERSKIN_CONSUME_STRENGTH.set(saver),
        SyncType.BOTH_WAYS);

        WATERSKIN_NEUTRALIZE_SPEED = addSyncedSetting(ColdSweat.createKey("waterskin_neutralize_speed"), () -> 1.0, holder -> holder.set(ItemSettingsConfig.WATERSKIN_NEUTRALIZE_SPEED.get()),
        ExtraCodecs.DOUBLE,
        (saver) -> ItemSettingsConfig.WATERSKIN_NEUTRALIZE_SPEED.set(saver),
        SyncType.BOTH_WAYS);

        WATERSKIN_USES = addSyncedSetting(ColdSweat.createKey("waterskin_uses"), () -> 4, holder -> holder.set(ItemSettingsConfig.WATERSKIN_USES.get()),
        Codec.INT,
        (saver) -> ItemSettingsConfig.WATERSKIN_USES.set(saver),
        SyncType.BOTH_WAYS);

        SOULSPRING_LAMP_STRENGTH = addSetting(ColdSweat.createKey("soulspring_lamp_strength"), () -> 0.6d, holder -> holder.set(ItemSettingsConfig.SOULSPRING_LAMP_STRENGTH.get()));

        LAMP_DIMENSIONS = addSettingWithRegistries(ColdSweat.createKey("valid_lamp_dimensions"), ArrayList::new, (holder, registryAccess) ->
        {
            Registry<DimensionType> dimensions = registryAccess.registryOrThrow(Registries.DIMENSION_TYPE);
            holder.get(registryAccess).addAll(ItemSettingsConfig.SOULSPRING_LAMP_DIMENSIONS.get().stream().<Holder<DimensionType>>flatMap(entry -> dimensions.getHolder(ResourceLocation.parse(entry)).stream()).toList());
            dimensions.getTagOrEmpty(ModDimensionTags.SOUL_LAMP_VALID).forEach(dimension ->
            {   ColdSweat.LOGGER.info("Adding {} to valid soulspring lamp dimensions", dimension.unwrapKey().get().location());
                holder.get(registryAccess).add(dimension);
            });
        });

        HEAT_DRAINS_BACKTANK = addSetting(ColdSweat.createKey("heat_drains_backtank"), () -> true, holder ->
        {   if (CompatManager.isCreateLoaded()) holder.set(ItemSettingsConfig.HEAT_DRAINS_BACKTANK.get());
        });
        COLD_DRAINS_BACKTANK = addSetting(ColdSweat.createKey("cold_drains_backtank"), () -> false, holder ->
        {   if (CompatManager.isCreateLoaded()) holder.set(ItemSettingsConfig.COLD_DRAINS_BACKTANK.get());
        });

        FUR_TIMINGS = addSyncedSetting(ColdSweat.createKey("fur_timings"), () -> new EntityDropData(0, 0, 0d),
        holder -> ConfigHelper.loadToml(EntitySettingsConfig.GOAT_FUR_GROWTH_STATS, EntityDropData.TOML_CODEC, holder),
        EntityDropData.CODEC,
        (saver) -> ConfigHelper.saveToml(EntitySettingsConfig.GOAT_FUR_GROWTH_STATS, EntityDropData.TOML_CODEC, saver),
        SyncType.BOTH_WAYS);

        SHED_TIMINGS = addSyncedSetting(ColdSweat.createKey("shed_timings"), () -> new EntityDropData(0, 0, 0d),
        holder -> ConfigHelper.loadToml(EntitySettingsConfig.CHAMELEON_SHED_STATS, EntityDropData.TOML_CODEC, holder),
        EntityDropData.CODEC,
        (saver) -> ConfigHelper.saveToml(EntitySettingsConfig.CHAMELEON_SHED_STATS, EntityDropData.TOML_CODEC, saver),
        SyncType.BOTH_WAYS);

        CHAMELEON_SHED_AUTOMATICALLY = addSyncedSetting(ColdSweat.createKey("chameleon_sheds_automatically"), () -> false, holder -> holder.set(EntitySettingsConfig.CHAMELEON_SHED_AUTOMATICALLY.get()),
        Codec.BOOL,
        (saver) -> EntitySettingsConfig.CHAMELEON_SHED_AUTOMATICALLY.set(saver),
        SyncType.BOTH_WAYS);

        CHAMELEON_SHED_TIME_LIMIT = addSyncedSetting(ColdSweat.createKey("chameleon_shed_time_limit"), () -> 9600, holder -> holder.set(EntitySettingsConfig.CHAMELEON_SHED_TIME_LIMIT.get()),
        Codec.INT,
        (saver) -> EntitySettingsConfig.CHAMELEON_SHED_TIME_LIMIT.set(saver),
        SyncType.BOTH_WAYS);

        ENTITY_SPAWN_BIOMES = addRegistryMultimap(ColdSweat.createKey("entity_spawn_biomes"), ModRegistries.ENTITY_SPAWN_BIOME_DATA, data -> true,
                                                  (data, registryAccess) -> RegistryHelper.getHolders(Registries.BIOME, data.biomes(), registryAccess),
                                                  null, true);

        INSULATED_MOUNTS = addRegistryMultimap(ColdSweat.createKey("insulated_entities"), ModRegistries.MOUNT_DATA, data -> true,
                                               (data, registryAccess) -> RegistryHelper.getEntities(data.entity()),
                                               null, false);

        ENTITY_TEMPERATURES = addRegistryMultimap(ColdSweat.createKey("entity_temperatures"), ModRegistries.ENTITY_TEMP_DATA, data -> true,
                                                  (data, registryAccess) -> RegistryHelper.getEntities(data.entity()),
                                                  null, false);

        ENTITY_CLIMATES = addRegistryMultimap(ColdSweat.createKey("entity_climates"), ModRegistries.ENTITY_CLIMATE_DATA, data -> true,
                                              (data, registryAccess) -> RegistryHelper.getEntities(data.entity()),
                                              ExtraCodecs.builtinMultimapCodec(BuiltInRegistries.ENTITY_TYPE, EntityClimateData.CODEC), false);

        ENTITY_TEMP_EFFECTS = addRegistryMultimap(ColdSweat.createKey("temp_effects"), ModRegistries.TEMP_EFFECTS_DATA, data -> true,
                                                  (data, registryAccess) -> RegistryHelper.getEntities(data.entity()),
                                                  ExtraCodecs.builtinMultimapCodec(BuiltInRegistries.ENTITY_TYPE, TempEffectsData.CODEC), false);

        ENABLE_ENTITY_CLIMATES = addSyncedSetting(ColdSweat.createKey("enable_entity_climates"), () -> true, holder -> holder.set(EntitySettingsConfig.ENABLE_ENTITY_CLIMATES.get()),
        Codec.BOOL,
        (enabled) -> EntitySettingsConfig.ENABLE_ENTITY_CLIMATES.set(enabled),
        SyncType.BOTH_WAYS);

        ADVANCED_ENTITY_TEMPERATURE = addSyncedSetting(ColdSweat.createKey("advanced_entity_temperature"), () -> true, holder -> holder.set(EntitySettingsConfig.ADVANCED_ENTITY_TEMPERATURE.get()),
        Codec.BOOL,
        (enabled) -> EntitySettingsConfig.ADVANCED_ENTITY_TEMPERATURE.set(enabled),
        SyncType.BOTH_WAYS);

        BLOCK_RANGE = addSyncedSetting(ColdSweat.createKey("block_range"), () -> 7, holder -> holder.set(WorldSettingsConfig.MAX_BLOCK_TEMP_RANGE.get()),
        Codec.INT,
        (range) -> WorldSettingsConfig.MAX_BLOCK_TEMP_RANGE.set(range),
        SyncType.BOTH_WAYS);

        COLD_SOUL_FIRE = addSetting(ColdSweat.createKey("cold_soul_fire"), () -> true, holder -> holder.set(WorldSettingsConfig.IS_SOUL_FIRE_COLD.get()));

        THERMAL_SOURCE_SPREAD_WHITELIST = addSyncedSetting(ColdSweat.createKey("hearth_spread_whitelist"), HashSet::new, holder ->
        {
            var blocks = ConfigHelper.getBlocks(WorldSettingsConfig.SOURCE_SPREAD_WHITELIST.get().toArray(new String[0]));
            holder.get().addAll(RegistryHelper.mapRegistryTagList(BuiltInRegistries.BLOCK, blocks));
            holder.get().addAll(getTagged(BuiltInRegistries.BLOCK, ModBlockTags.HEARTH_SPREAD_WHITELIST, "hearth spread whitelist"));
        },
        ExtraCodecs.setOf(BuiltInRegistries.BLOCK.byNameCodec()),
        saver -> {},
        SyncType.ONE_WAY);

        THERMAL_SOURCE_SPREAD_BLACKLIST = addSyncedSetting(ColdSweat.createKey("hearth_spread_blacklist"), HashSet::new, holder ->
        {
            var blocks = ConfigHelper.getBlocks(WorldSettingsConfig.SOURCE_SPREAD_BLACKLIST.get().toArray(new String[0]));
            holder.get().addAll(RegistryHelper.mapRegistryTagList(BuiltInRegistries.BLOCK, blocks));
            holder.get().addAll(getTagged(BuiltInRegistries.BLOCK, ModBlockTags.HEARTH_SPREAD_BLACKLIST, "hearth spread blacklist"));
        },
        ExtraCodecs.setOf(BuiltInRegistries.BLOCK.byNameCodec()),
        saver -> {},
        SyncType.ONE_WAY);

        THERMAL_SOURCE_STRENGTH = addSetting(ColdSweat.createKey("hearth_effect"), () -> 0.75, holder -> holder.set(WorldSettingsConfig.SOURCE_EFFECT_STRENGTH.get()));

        SMART_HEARTH = addSyncedSetting(ColdSweat.createKey("smart_hearth"), () -> false, holder -> holder.set(WorldSettingsConfig.ENABLE_SMART_HEARTH.get()),
        Codec.BOOL,
        (saver) -> WorldSettingsConfig.ENABLE_SMART_HEARTH.set(saver),
        SyncType.BOTH_WAYS);

        SMART_BOILER = addSyncedSetting(ColdSweat.createKey("smart_boiler"), () -> false, holder -> holder.set(WorldSettingsConfig.ENABLE_SMART_BOILER.get()),
        Codec.BOOL,
        (saver) -> WorldSettingsConfig.ENABLE_SMART_BOILER.set(saver),
        SyncType.BOTH_WAYS);

        SMART_ICEBOX = addSyncedSetting(ColdSweat.createKey("smart_icebox"), () -> false, holder -> holder.set(WorldSettingsConfig.ENABLE_SMART_ICEBOX.get()),
        Codec.BOOL,
        (saver) -> WorldSettingsConfig.ENABLE_SMART_ICEBOX.set(saver),
        SyncType.BOTH_WAYS);

        HEARTH_MAX_RANGE = addSyncedSetting(ColdSweat.createKey("hearth_max_range"), () -> 16, holder -> holder.set(WorldSettingsConfig.HEARTH_MAX_RANGE.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.HEARTH_MAX_RANGE.set(saver),
        SyncType.BOTH_WAYS);

        HEARTH_RANGE = addSyncedSetting(ColdSweat.createKey("hearth_range"), () -> 8, holder -> holder.set(WorldSettingsConfig.HEARTH_RANGE.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.HEARTH_RANGE.set(saver),
        SyncType.BOTH_WAYS);

        HEARTH_MAX_VOLUME = addSyncedSetting(ColdSweat.createKey("hearth_max_volume"), () -> 1000, holder -> holder.set(WorldSettingsConfig.HEARTH_MAX_VOLUME.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.HEARTH_MAX_VOLUME.set(saver),
        SyncType.BOTH_WAYS);

        HEARTH_WARM_UP_TIME = addSyncedSetting(ColdSweat.createKey("hearth_warm_up_time"), () -> 20, holder -> holder.set(WorldSettingsConfig.HEARTH_WARM_UP_TIME.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.HEARTH_WARM_UP_TIME.set(saver),
        SyncType.BOTH_WAYS);

        HEARTH_MAX_INSULATION = addSyncedSetting(ColdSweat.createKey("hearth_max_insulation"), () -> 1, holder -> holder.set(WorldSettingsConfig.HEARTH_MAX_INSULATION.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.HEARTH_MAX_INSULATION.set(saver),
        SyncType.BOTH_WAYS);

        HEARTH_FUEL_INTERVAL = addSyncedSetting(ColdSweat.createKey("hearth_fuel_rate"), () -> 1, holder -> holder.set(WorldSettingsConfig.HEARTH_FUEL_INTERVAL.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.HEARTH_FUEL_INTERVAL.set(saver),
        SyncType.BOTH_WAYS);

        BOILER_MAX_RANGE = addSyncedSetting(ColdSweat.createKey("boiler_max_range"), () -> 16, holder -> holder.set(WorldSettingsConfig.BOILER_MAX_RANGE.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.BOILER_MAX_RANGE.set(saver),
        SyncType.BOTH_WAYS);

        BOILER_RANGE = addSyncedSetting(ColdSweat.createKey("boiler_range"), () -> 8, holder -> holder.set(WorldSettingsConfig.BOILER_RANGE.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.BOILER_RANGE.set(saver),
        SyncType.BOTH_WAYS);

        BOILER_MAX_VOLUME = addSyncedSetting(ColdSweat.createKey("boiler_max_volume"), () -> 1000, holder -> holder.set(WorldSettingsConfig.BOILER_MAX_VOLUME.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.BOILER_MAX_VOLUME.set(saver),
        SyncType.BOTH_WAYS);

        BOILER_WARM_UP_TIME = addSyncedSetting(ColdSweat.createKey("boiler_warm_up_time"), () -> 20, holder -> holder.set(WorldSettingsConfig.BOILER_WARM_UP_TIME.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.BOILER_WARM_UP_TIME.set(saver),
        SyncType.BOTH_WAYS);

        BOILER_MAX_INSULATION = addSyncedSetting(ColdSweat.createKey("boiler_max_insulation"), () -> 1, holder -> holder.set(WorldSettingsConfig.BOILER_MAX_INSULATION.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.BOILER_MAX_INSULATION.set(saver),
        SyncType.BOTH_WAYS);

        BOILER_FUEL_INTERVAL = addSyncedSetting(ColdSweat.createKey("boiler_fuel_rate"), () -> 1, holder -> holder.set(WorldSettingsConfig.BOILER_FUEL_INTERVAL.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.BOILER_FUEL_INTERVAL.set(saver),
        SyncType.BOTH_WAYS);

        ICEBOX_MAX_RANGE = addSyncedSetting(ColdSweat.createKey("icebox_max_range"), () -> 16, holder -> holder.set(WorldSettingsConfig.ICEBOX_MAX_RANGE.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.ICEBOX_MAX_RANGE.set(saver),
        SyncType.BOTH_WAYS);

        ICEBOX_RANGE = addSyncedSetting(ColdSweat.createKey("icebox_range"), () -> 8, holder -> holder.set(WorldSettingsConfig.ICEBOX_RANGE.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.ICEBOX_RANGE.set(saver),
        SyncType.BOTH_WAYS);

        ICEBOX_MAX_VOLUME = addSyncedSetting(ColdSweat.createKey("icebox_max_volume"), () -> 1000, holder -> holder.set(WorldSettingsConfig.ICEBOX_MAX_VOLUME.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.ICEBOX_MAX_VOLUME.set(saver),
         SyncType.BOTH_WAYS);

        ICEBOX_WARM_UP_TIME = addSyncedSetting(ColdSweat.createKey("icebox_warm_up_time"), () -> 20, holder -> holder.set(WorldSettingsConfig.ICEBOX_WARM_UP_TIME.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.ICEBOX_WARM_UP_TIME.set(saver),
        SyncType.BOTH_WAYS);

        ICEBOX_MAX_INSULATION = addSyncedSetting(ColdSweat.createKey("icebox_max_insulation"), () -> 1, holder -> holder.set(WorldSettingsConfig.ICEBOX_MAX_INSULATION.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.ICEBOX_MAX_INSULATION.set(saver),
        SyncType.BOTH_WAYS);

        ICEBOX_FUEL_INTERVAL = addSyncedSetting(ColdSweat.createKey("icebox_fuel_rate"), () -> 1, holder -> holder.set(WorldSettingsConfig.ICEBOX_FUEL_INTERVAL.get()),
        Codec.INT,
        (saver) -> WorldSettingsConfig.ICEBOX_FUEL_INTERVAL.set(saver),
        SyncType.BOTH_WAYS);

        THERMOREGULATOR_INSULATION = addSyncedSetting(ColdSweat.createKey("thermoregulator_insulation"), () -> 1, holder ->
        {   if (CompatManager.isToughAsNailsLoaded())
            {   holder.set(WorldSettingsConfig.THERMOREGULATOR_INSULATION.get());
            }
        },
        Codec.INT,
        (saver) ->
        {   if (CompatManager.isToughAsNailsLoaded())
            {   WorldSettingsConfig.THERMOREGULATOR_INSULATION.set(saver);
            }
        },
        SyncType.BOTH_WAYS);

        DISABLED_MODIFIERS = addSetting(ColdSweat.createKey("disabled_modifiers"), ArrayList::new, holder -> holder.get().addAll(MainSettingsConfig.DISABLED_TEMP_MODIFIERS.get().stream().map(ResourceLocation::parse).toList()));

        MODIFIER_TICK_RATE = addSyncedSetting(ColdSweat.createKey("modifier_tick_rate"), () -> 1.0, holder -> holder.set(MainSettingsConfig.MODIFIER_TICK_RATE.get()),
        ExtraCodecs.DOUBLE,
        (saver) -> MainSettingsConfig.MODIFIER_TICK_RATE.set(saver),
        SyncType.BOTH_WAYS);

        DRYOFF_SPEED = addSyncedSetting(ColdSweat.createKey("dryoff_speed"), () -> 0.0015, holder -> holder.set(WorldSettingsConfig.DRYOFF_SPEED.get()),
        ExtraCodecs.DOUBLE,
        (saver) -> WorldSettingsConfig.DRYOFF_SPEED.set(saver),
        SyncType.BOTH_WAYS);

        WATER_SOAK_SPEED = addSyncedSetting(ColdSweat.createKey("water_soak_speed"), () -> 0.1, holder -> holder.set(WorldSettingsConfig.WATER_SOAK_SPEED.get()),
        ExtraCodecs.DOUBLE,
        (saver) -> WorldSettingsConfig.WATER_SOAK_SPEED.set(saver),
        SyncType.BOTH_WAYS);

        RAIN_SOAK_SPEED = addSyncedSetting(ColdSweat.createKey("rain_soak_speed"), () -> 0.0125, holder -> holder.set(WorldSettingsConfig.RAIN_SOAK_SPEED.get()),
        ExtraCodecs.DOUBLE,
        (saver) -> WorldSettingsConfig.RAIN_SOAK_SPEED.set(saver),
        SyncType.BOTH_WAYS);

        MAX_RAIN_SOAK = addSyncedSetting(ColdSweat.createKey("max_rain_soak"), () -> 1.0, holder -> holder.set(WorldSettingsConfig.MAX_RAIN_SOAK.get()),
        ExtraCodecs.DOUBLE,
        (saver) -> WorldSettingsConfig.MAX_RAIN_SOAK.set(saver),
        SyncType.BOTH_WAYS);

        ACCLIMATION_SPEED = addSyncedSetting(ColdSweat.createKey("acclimation_speed"), () -> 1.0, holder -> holder.set(MainSettingsConfig.ACCLIMATION_SPEED.get()),
        ExtraCodecs.DOUBLE,
        (saver) -> MainSettingsConfig.ACCLIMATION_SPEED.set(saver),
        SyncType.BOTH_WAYS);

        MIN_ACCLIMATION_RANGE = addSyncedSetting(ColdSweat.createKey("min_acclimation_range"), () -> Pair.of(0.0, 0.0),
        holder -> ConfigHelper.loadToml(MainSettingsConfig.MIN_ACCLIMATION_RANGE, TomlCodec.pair(ExtraCodecs.DOUBLE, ExtraCodecs.DOUBLE), holder),
        ExtraCodecs.pair(ExtraCodecs.DOUBLE, ExtraCodecs.DOUBLE),
        (saver) -> ConfigHelper.saveToml(MainSettingsConfig.MIN_ACCLIMATION_RANGE, TomlCodec.pair(ExtraCodecs.DOUBLE, ExtraCodecs.DOUBLE), saver),
        SyncType.BOTH_WAYS);

        MAX_ACCLIMATION_RANGE = addSyncedSetting(ColdSweat.createKey("max_acclimation_range"), () -> Pair.of(0.0, 0.0),
        holder -> ConfigHelper.loadToml(MainSettingsConfig.MAX_ACCLIMATION_RANGE, TomlCodec.pair(ExtraCodecs.DOUBLE, ExtraCodecs.DOUBLE), holder),
        ExtraCodecs.pair(ExtraCodecs.DOUBLE, ExtraCodecs.DOUBLE),
        (saver) -> ConfigHelper.saveToml(MainSettingsConfig.MAX_ACCLIMATION_RANGE, TomlCodec.pair(ExtraCodecs.DOUBLE, ExtraCodecs.DOUBLE), saver),
        SyncType.BOTH_WAYS);

        DISABLED_MOD_COMPAT = addSetting(ColdSweat.createKey("disabled_mod_compat"), ArrayList::new, holder ->
        {
            File disabledModsFile = FMLPaths.CONFIGDIR.get().resolve("coldsweat").resolve("disabled_mods.txt").toFile();
            // Create file if it doesn't exist
            if (!disabledModsFile.exists())
            {
                try
                {   Files.createDirectories(disabledModsFile.getParentFile().toPath());
                    Files.createFile(disabledModsFile.toPath());

                    try (BufferedWriter writer = new BufferedWriter(new FileWriter(disabledModsFile)))
                    {   writer.write("""
                                            # Cold Sweat will not enable extra compatibility features for mods listed here.
                                            # List one mod ID per line, no spaces or punctuation (including quotes).""");
                    }
                }
                catch (IOException e)
                {   ColdSweat.LOGGER.error("Failed to create disabled mods file", e);
                }
            }
            // Read disabled mods from file
            try (BufferedReader reader = new BufferedReader(new FileReader(disabledModsFile)))
            {
                String line;
                while ((line = reader.readLine()) != null)
                {   if (!line.isBlank() && !line.startsWith("#"))
                    {   holder.get().add(line.trim());
                    }
                }
            }
            catch (IOException e)
            {   ColdSweat.LOGGER.error("Failed to read disabled mods file", e);
            }
        });


        // Client

        UNITS = addClientSetting(ColdSweat.createKey("celsius"), () -> Temperature.Units.F, holder -> holder.set(ClientSettingsConfig.USE_CELSIUS.get() ? Temperature.Units.C : Temperature.Units.F),
                                 (saver) -> ClientSettingsConfig.USE_CELSIUS.set(saver == Temperature.Units.C));

        TEMP_OFFSET = addClientSetting(ColdSweat.createKey("temp_offset"), () -> 0, holder -> holder.set(ClientSettingsConfig.TEMPERATURE_OFFSET.get()),
            (saver) -> ClientSettingsConfig.TEMPERATURE_OFFSET.set(saver));

        TEMP_SMOOTHING = addClientSetting(ColdSweat.createKey("temp_smoothing"), () -> 10d, holder -> holder.set(ClientSettingsConfig.TEMPERATURE_SMOOTHING.get()),
            (saver) -> ClientSettingsConfig.TEMPERATURE_SMOOTHING.set(saver));

        BODY_ICON_POS = addClientSetting(ColdSweat.createKey("body_icon_pos"), Vector2i::new, holder -> holder.set(ClientSettingsConfig.getBodyIconPos()),
            (saver) -> ClientSettingsConfig.setBodyIconPos(saver));
        BODY_ICON_ENABLED = addClientSetting(ColdSweat.createKey("body_icon_enabled"), () -> true, holder -> holder.set(ClientSettingsConfig.SHOW_BODY_TEMP_ICON.get()),
            (saver) -> ClientSettingsConfig.SHOW_BODY_TEMP_ICON.set(saver));

        MOVE_BODY_ICON_WHEN_ADVANCED = addClientSetting(ColdSweat.createKey("move_body_icon_for_advanced"), () -> true, holder -> holder.set(ClientSettingsConfig.MOVE_BODY_TEMP_ICON_ADVANCED.get()),
            (saver) -> ClientSettingsConfig.MOVE_BODY_TEMP_ICON_ADVANCED.set(saver));

        BODY_READOUT_POS = addClientSetting(ColdSweat.createKey("body_readout_pos"), Vector2i::new, holder -> holder.set(ClientSettingsConfig.getBodyReadoutPos()),
            (saver) -> ClientSettingsConfig.setBodyReadoutPos(saver));
        BODY_READOUT_ENABLED = addClientSetting(ColdSweat.createKey("body_readout_enabled"), () -> true, holder -> holder.set(ClientSettingsConfig.SHOW_BODY_TEMP_READOUT.get()),
            (saver) -> ClientSettingsConfig.SHOW_BODY_TEMP_READOUT.set(saver));

        WORLD_GAUGE_POS = addClientSetting(ColdSweat.createKey("world_gauge_pos"), Vector2i::new, holder -> holder.set(ClientSettingsConfig.getWorldGaugePos()),
            (saver) -> ClientSettingsConfig.setWorldGaugePos(saver));
        WORLD_GAUGE_ENABLED = addClientSetting(ColdSweat.createKey("world_gauge_enabled"), () -> true, holder -> holder.set(ClientSettingsConfig.SHOW_WORLD_TEMP_GAUGE.get()),
            (saver) -> ClientSettingsConfig.SHOW_WORLD_TEMP_GAUGE.set(saver));

        FOOD_EFFECTS_POS = addClientSetting(ColdSweat.createKey("food_effects_pos"), Vector2i::new, holder -> holder.set(ClientSettingsConfig.getFoodEffectsPos()),
            (saver) -> ClientSettingsConfig.setFoodEffectsPos(saver));
        FOOD_EFFECTS_ENABLED = addClientSetting(ColdSweat.createKey("food_effects_enabled"), () -> true, holder -> holder.set(ClientSettingsConfig.SHOW_FOOD_EFFECTS.get()),
            (saver) -> ClientSettingsConfig.SHOW_FOOD_EFFECTS.set(saver));

        CUSTOM_HOTBAR_LAYOUT = addClientSetting(ColdSweat.createKey("custom_hotbar_layout"), () -> true, holder -> holder.set(ClientSettingsConfig.USE_CUSTOM_HOTBAR_LAYOUT.get()),
            (saver) -> ClientSettingsConfig.USE_CUSTOM_HOTBAR_LAYOUT.set(saver));
        ICON_BOBBING = addClientSetting(ColdSweat.createKey("icon_bobbing"), () -> true, holder -> holder.set(ClientSettingsConfig.ENABLE_ICON_BOBBING.get()),
            (saver) -> ClientSettingsConfig.ENABLE_ICON_BOBBING.set(saver));

        HEARTH_DEBUG = addClientSetting(ColdSweat.createKey("hearth_debug"), () -> true, holder -> holder.set(ClientSettingsConfig.SHOW_HEARTH_DEBUG_VISUALS.get()),
            (saver) -> ClientSettingsConfig.SHOW_HEARTH_DEBUG_VISUALS.set(saver));

        SHOW_CONFIG_BUTTON = addClientSetting(ColdSweat.createKey("show_config_button"), () -> true, holder -> holder.set(ClientSettingsConfig.SHOW_CONFIG_BUTTON.get()),
            (saver) -> ClientSettingsConfig.SHOW_CONFIG_BUTTON.set(saver));
        CONFIG_BUTTON_POS = addClientSetting(ColdSweat.createKey("config_button_pos"), Vector2i::new, holder -> holder.set(ClientSettingsConfig.getConfigButtonPos()),
            (saver) -> ClientSettingsConfig.setConfigButtonPos(saver));

        DISTORTION_EFFECTS = addClientSetting(ColdSweat.createKey("distortion_effects"), () -> true, holder -> holder.set(ClientSettingsConfig.SHOW_SCREEN_DISTORTIONS.get()),
            (saver) -> ClientSettingsConfig.SHOW_SCREEN_DISTORTIONS.set(saver));

        HIGH_CONTRAST = addClientSetting(ColdSweat.createKey("high_contrast"), () -> false, holder -> holder.set(ClientSettingsConfig.HIGH_CONTRAST_MODE.get()),
            (saver) -> ClientSettingsConfig.HIGH_CONTRAST_MODE.set(saver));

        SHOW_CREATIVE_WARNING = addClientSetting(ColdSweat.createKey("show_creative_warning"), () -> true, holder -> holder.set(ClientSettingsConfig.ENABLE_CREATIVE_WARNING.get()),
            (saver) -> ClientSettingsConfig.ENABLE_CREATIVE_WARNING.set(saver));

        INSULATION_VISIBILITY = addClientSetting(ColdSweat.createKey("insulation_visibility"), () -> InsulationVisibility.IF_PRESENT, holder -> holder.set(InsulationVisibility.byName(ClientSettingsConfig.INSULATION_VISIBILITY.get())),
            (saver) -> ClientSettingsConfig.INSULATION_VISIBILITY.set(saver.getSerializedName()));
        EXPAND_TOOLTIPS = addClientSetting(ColdSweat.createKey("expand_tooltips"), () -> true, holder -> holder.set(ClientSettingsConfig.EXPAND_TOOLTIPS.get()),
            (saver) -> ClientSettingsConfig.EXPAND_TOOLTIPS.set(saver));
        ENABLE_HINTS = addClientSetting(ColdSweat.createKey("enable_hints"), () -> true, holder -> holder.set(ClientSettingsConfig.ENABLE_HINTS.get()),
            (saver) -> ClientSettingsConfig.ENABLE_HINTS.set(saver));

        WATER_EFFECT_SETTING = addClientSetting(ColdSweat.createKey("water_effect_setting"), () -> WaterEffectSetting.ALL, holder -> holder.set(WaterEffectSetting.values()[ClientSettingsConfig.WATER_EFFECT_SETTING.get()]),
            (saver) -> ClientSettingsConfig.WATER_EFFECT_SETTING.set(saver.ordinal()));
        WATER_DROPLET_OPACITY = addClientSetting(ColdSweat.createKey("water_droplet_opacity"), () -> 0.5, holder -> holder.set(ClientSettingsConfig.WATER_DROPLET_OPACITY.get()),
            (saver) -> ClientSettingsConfig.WATER_DROPLET_OPACITY.set(saver));
        WATER_DROPLET_SCALE = addClientSetting(ColdSweat.createKey("water_droplet_scale"), () -> new IntegerBounds(40, 48), holder -> holder.set(new IntegerBounds(ClientSettingsConfig.WATER_DROPLET_SCALE.get().toArray(Integer[]::new))),
            (saver) -> ClientSettingsConfig.WATER_DROPLET_SCALE.set(List.of(saver.min(), saver.max())));

        SHOW_FROZEN_HEALTH = addClientSetting(ColdSweat.createKey("show_frozen_health"), () -> true, holder -> holder.set(ClientSettingsConfig.SHOW_FROZEN_HEALTH.get()),
            (saver) -> ClientSettingsConfig.SHOW_FROZEN_HEALTH.set(saver));
        FREEZING_OVERLAY_OPACITY = addClientSetting(ColdSweat.createKey("freezing_overlay_opacity"), () -> 0.5, holder -> holder.set(ClientSettingsConfig.FREEZING_OVERLAY_OPACITY.get()),
            (saver) -> ClientSettingsConfig.FREEZING_OVERLAY_OPACITY.set(saver));
        SHIVER_INTENSITY = addClientSetting(ColdSweat.createKey("shiver_intensity"), () -> 1.0, holder -> holder.set(ClientSettingsConfig.SHIVER_INTENSITY.get()),
            (saver) -> ClientSettingsConfig.SHIVER_INTENSITY.set(saver));
        HEATSTROKE_BORDER_OPACITY = addClientSetting(ColdSweat.createKey("heatstroke_border_opacity"), () -> 0.5, holder -> holder.set(ClientSettingsConfig.HEATSTROKE_BORDER_OPACITY.get()),
            (saver) -> ClientSettingsConfig.HEATSTROKE_BORDER_OPACITY.set(saver));
        HEATSTROKE_BLUR_AMOUNT = addClientSetting(ColdSweat.createKey("heatstroke_blur_amount"), () -> 1.0, holder -> holder.set(ClientSettingsConfig.HEATSTROKE_BLUR.get()),
            (saver) -> ClientSettingsConfig.HEATSTROKE_BLUR.set(saver));
        HEATSTROKE_SWAY_AMOUNT = addClientSetting(ColdSweat.createKey("heatstroke_sway_amount"), () -> 1.0, holder -> holder.set(ClientSettingsConfig.HEATSTROKE_SWAY_AMOUNT.get()),
            (saver) -> ClientSettingsConfig.HEATSTROKE_SWAY_AMOUNT.set(saver));
        HEATSTROKE_SWAY_SPEED = addClientSetting(ColdSweat.createKey("heatstroke_sway_speed"), () -> 1.0, holder -> holder.set(ClientSettingsConfig.HEATSTROKE_SWAY_SPEED.get()),
            (saver) -> ClientSettingsConfig.HEATSTROKE_SWAY_SPEED.set(saver));

        ANIMATED_SOULSPRING_LAMP_MODEL = addClientSetting(ColdSweat.createKey("animated_soulspring_lamp_model"), () -> true, holder -> holder.set(ClientSettingsConfig.ANIMATED_SOULSPRING_LAMP.get()),
            (saver) -> ClientSettingsConfig.ANIMATED_SOULSPRING_LAMP.set(saver));
        POSE_SOULSPRING_LAMP = addClientSetting(ColdSweat.createKey("pose_soulspring_lamp"), () -> true, holder -> holder.set(ClientSettingsConfig.POSE_SOULSPRING_LAMP.get()),
            (saver) -> ClientSettingsConfig.POSE_SOULSPRING_LAMP.set(saver));

        WATERSKIN_USE_PRIMARY = addClientSetting(ColdSweat.createKey("waterskin_primary_action"), () -> Preference.WaterskinAction.POUR,
            (holder) -> holder.set(Preference.WaterskinAction.byName(ClientSettingsConfig.WATERSKIN_DRINK_PRIMARY.get())),
            (saver) -> ClientSettingsConfig.WATERSKIN_DRINK_PRIMARY.set(saver.getSerializedName()));
        WATERSKIN_USE_SECONDARY = addClientSetting(ColdSweat.createKey("waterskin_secondary_action"), () -> Preference.WaterskinAction.DRINK,
            (holder) -> holder.set(Preference.WaterskinAction.byName(ClientSettingsConfig.WATERSKIN_DRINK_SECONDARY.get())),
            (saver) -> ClientSettingsConfig.WATERSKIN_DRINK_SECONDARY.set(saver.getSerializedName()));
    }

    public static ResourceLocation getKey(DynamicHolder<?> setting)
    {   return CONFIG_SETTINGS.inverse().get(setting);
    }

    public static DynamicHolder<?> getSetting(ResourceLocation key)
    {   return CONFIG_SETTINGS.get(key);
    }

    public enum Difficulty implements StringRepresentable
    {
        SUPER_EASY("super_easy", () -> Map.of(
            getKey(MIN_TEMP), () -> Temperature.convert(40, Temperature.Units.F, Temperature.Units.MC, true),
            getKey(MAX_TEMP), () -> Temperature.convert(120, Temperature.Units.F, Temperature.Units.MC, true),
            getKey(TEMP_RATE), () -> 0.5,
            getKey(REQUIRE_THERMOMETER), () -> false,
            getKey(FIRE_RESISTANCE_ENABLED), () -> true,
            getKey(ICE_RESISTANCE_ENABLED), () -> true
        )),

        EASY("easy", () -> Map.of(
            getKey(MIN_TEMP), () -> Temperature.convert(45, Temperature.Units.F, Temperature.Units.MC, true),
            getKey(MAX_TEMP), () -> Temperature.convert(110, Temperature.Units.F, Temperature.Units.MC, true),
            getKey(TEMP_RATE), () -> 0.75,
            getKey(REQUIRE_THERMOMETER), () -> false,
            getKey(FIRE_RESISTANCE_ENABLED), () -> true,
            getKey(ICE_RESISTANCE_ENABLED), () -> true
        )),

        NORMAL("normal", () -> Map.of(
            getKey(MIN_TEMP), () -> Temperature.convert(50, Temperature.Units.F, Temperature.Units.MC, true),
            getKey(MAX_TEMP), () -> Temperature.convert(100, Temperature.Units.F, Temperature.Units.MC, true),
            getKey(TEMP_RATE), () -> 1.0,
            getKey(REQUIRE_THERMOMETER), () -> true,
            getKey(FIRE_RESISTANCE_ENABLED), () -> true,
            getKey(ICE_RESISTANCE_ENABLED), () -> true
        )),

        HARD("hard", () -> Map.of(
            getKey(MIN_TEMP), () -> Temperature.convert(55, Temperature.Units.F, Temperature.Units.MC, true),
            getKey(MAX_TEMP), () -> Temperature.convert(90, Temperature.Units.F, Temperature.Units.MC, true),
            getKey(TEMP_RATE), () -> 1.25,
            getKey(REQUIRE_THERMOMETER), () -> true,
            getKey(FIRE_RESISTANCE_ENABLED), () -> false,
            getKey(ICE_RESISTANCE_ENABLED), () -> false
        )),

        CUSTOM("custom", () -> Map.of());

        public static final Codec<Difficulty> CODEC = ExtraCodecs.enumIgnoreCase(values());

        private final Supplier<Map<ResourceLocation, Supplier<?>>> settingsSupplier;
        private Map<ResourceLocation, Supplier<?>> settings;
        String name;

        Difficulty(String name, Supplier<Map<ResourceLocation, Supplier<?>>> settings)
        {   this.settingsSupplier = settings;
            this.name = name;
        }

        private void ensureSettingsGenerated()
        {   if (settings == null) settings = settingsSupplier.get();
        }

        public <T> T getSetting(ResourceLocation id)
        {
            this.ensureSettingsGenerated();
            return (T) settings.get(id).get();
        }

        public <T> T getSetting(DynamicHolder<T> config)
        {
            this.ensureSettingsGenerated();
            return (T) settings.get(getKey(config)).get();
        }

        public <T> T getOrDefault(ResourceLocation id, T defaultValue)
        {
            this.ensureSettingsGenerated();
            return (T) settings.getOrDefault(id, () -> defaultValue).get();
        }

        public <T> T getOrDefault(DynamicHolder<T> config, T defaultValue)
        {
            this.ensureSettingsGenerated();
            return (T) settings.getOrDefault(getKey(config), () -> defaultValue).get();
        }

        public void load()
        {
            this.ensureSettingsGenerated();
            settings.forEach((id, loader) -> ConfigSettings.getSetting(id).setUnsafe(loader.get()));
        }

        public String getId()
        {   return this.name;
        }

        @Nullable
        public static Difficulty byId(String id)
        {
            for (Difficulty difficulty : values())
            {   if (difficulty.name.equals(id))
                {   return difficulty;
                }
            }
            return null;
        }

        @Override
        public String getSerializedName()
        {   return name;
        }

        public static Component getFormattedName(Difficulty difficulty)
        {
            return switch (difficulty)
            {   case SUPER_EASY  -> Component.translatable("cold_sweat.config.difficulty.super_easy.name");
                case EASY  -> Component.translatable("cold_sweat.config.difficulty.easy.name");
                case NORMAL  -> Component.translatable("cold_sweat.config.difficulty.normal.name");
                case HARD  -> Component.translatable("cold_sweat.config.difficulty.hard.name");
                default -> Component.translatable("cold_sweat.config.difficulty.custom.name");
            };
        }
    }

    public static <T> DynamicHolder<T> addSetting(ResourceLocation id, Supplier<T> defaultVal, Consumer<DynamicHolder<T>> loader)
    {   DynamicHolder<T> holder = DynamicHolder.create(id, defaultVal, loader);
        CONFIG_SETTINGS.put(id, holder);
        return holder;
    }

    public static <T> DynamicHolder<T> addSettingWithRegistries(ResourceLocation id, Supplier<T> defaultVal, DynamicHolder.Loader<T> loader)
    {   DynamicHolder<T> holder = DynamicHolder.createWithRegistries(id, defaultVal, loader);
        CONFIG_SETTINGS.put(id, holder);
        return holder;
    }

    public static <T> DynamicHolder<T> addSyncedSetting(ResourceLocation id, Supplier<T> defaultVal, Consumer<DynamicHolder<T>> loader, Codec<T> codec, Consumer<T> saver, SyncType syncType)
    {   DynamicHolder<T> holder = DynamicHolder.createSynced(id, defaultVal, loader, codec, saver, syncType);
        CONFIG_SETTINGS.put(id, holder);
        return holder;
    }

    public static <T> DynamicHolder<T> addSyncedSettingWithRegistries(ResourceLocation id, Supplier<T> defaultVal, DynamicHolder.Loader<T> loader, Codec<T> codec,
                                                                      DynamicHolder.Saver<T> saver, SyncType syncType)
    {   DynamicHolder<T> holder = DynamicHolder.createSyncedWithRegistries(id, defaultVal, loader, codec, saver, syncType);
        CONFIG_SETTINGS.put(id, holder);
        return holder;
    }

    /**
     * Adds a setting that is filled from a registry's entries, where each key can have multiple values.
     * @param filter Chooses which entries are used
     * @param keyGetter The keys that each entry is assigned to
     * @param codec Only used to display the setting. May be null
     * @param requireRegistries Whether the setting can only be accessed with a {@link RegistryAccess}
     */
    public static <K, V extends ConfigData> DynamicHolder<Multimap<K, V>> addRegistryMultimap(ResourceLocation id, RegistryHolder<V> registry, Predicate<V> filter,
                                                                                              BiFunction<V, RegistryAccess, ? extends Collection<K>> keyGetter,
                                                                                              @Nullable Codec<Multimap<K, V>> codec, boolean requireRegistries)
    {   return addRegistrySetting(id, RegistryMultiMap::new, registry, filter, keyGetter, Multimap::put, codec, requireRegistries);
    }

    /**
     * Adds a setting that is filled from a registry's entries, where each key has the value with the highest priority:<br>
     * The config folder, then datapacks, then "default" datapack entries, then scripts and events, then TOML.
     * @param filter Chooses which entries are used
     * @param keyGetter The keys that each entry is assigned to
     * @param codec Only used to display the setting. May be null
     */
    public static <K, V extends ConfigData> DynamicHolder<Map<K, V>> addRegistryMap(ResourceLocation id, RegistryHolder<V> registry, Predicate<V> filter,
                                                                                    BiFunction<V, RegistryAccess, ? extends Collection<K>> keyGetter,
                                                                                    @Nullable Codec<Map<K, V>> codec)
    {
        return addRegistrySetting(id, HashMap::new, registry, filter, keyGetter,
                                  // Entries are ordered by priority, but later entries in a TOML list replace earlier ones
                                  (map, key, data) -> map.merge(key, data, (current, added) -> current.source() == ConfigData.Source.TOML && added.source() == ConfigData.Source.TOML ? added : current),
                                  codec, true);
    }

    /**
     * Adds a setting like {@link #addRegistryMap}, but keeps every value for each key, so values can be combined when they are used.<br>
     * Each key's values are ordered by priority.
     * @param filter Chooses which entries are used
     * @param keyGetter The keys that each entry is assigned to
     * @param codec Only used to display the setting. May be null
     */
    public static <K, V extends ConfigData> DynamicHolder<Multimap<K, V>> addOrderedRegistryMultimap(ResourceLocation id, RegistryHolder<V> registry, Predicate<V> filter,
                                                                                                     BiFunction<V, RegistryAccess, ? extends Collection<K>> keyGetter,
                                                                                                     @Nullable Codec<Multimap<K, V>> codec)
    {
        return addRegistrySetting(id, RegistryMultiMap::new, registry, filter, keyGetter, (map, key, data) ->
        {
            // Entries are ordered by priority, but later entries in a TOML list come before earlier ones
            List<V> values = new ArrayList<>(map.get(key));
            int index = 0;
            while (index < values.size() && (data.source() != ConfigData.Source.TOML || values.get(index).source() != ConfigData.Source.TOML)) index++;
            values.add(index, data);
            map.replaceValues(key, values);
        }, codec, true);
    }

    private static <T, K, V extends ConfigData> DynamicHolder<T> addRegistrySetting(ResourceLocation id, Supplier<T> defaultVal, RegistryHolder<V> registry, Predicate<V> filter,
                                                                                    BiFunction<V, RegistryAccess, ? extends Collection<K>> keyGetter, TriConsumer<T, K, V> adder,
                                                                                    @Nullable Codec<T> codec, boolean requireRegistries)
    {
        DynamicHolder<T> holder = DynamicHolder.createFromRegistry(id, defaultVal, (setting, registryAccess) ->
        {
            T value = setting.get(registryAccess);
            for (V data : registry.getLoaded(registryAccess))
            {   if (filter.test(data)) keyGetter.apply(data, registryAccess).forEach(key -> adder.accept(value, key, data));
            }
        }, codec, requireRegistries);
        CONFIG_SETTINGS.put(id, holder);
        REGISTRY_SETTINGS.put(holder, registry);
        return holder;
    }

    // Tags are empty until a world is loaded
    private static <T> List<T> getTagged(Registry<T> registry, TagKey<T> tag, String description)
    {
        List<T> elements = registry.getTag(tag).map(holders -> holders.stream().map(Holder::value).toList()).orElse(List.of());
        elements.forEach(element -> ColdSweat.LOGGER.info("Adding {} to {}", registry.getKey(element), description));
        return elements;
    }

    public static <T> DynamicHolder<T> addClientSetting(ResourceLocation id, Supplier<T> defaultVal, Consumer<DynamicHolder<T>> loader, Consumer<T> saver)
    {
        if (EffectiveSide.get().isClient())
        {
            DynamicHolder<T> holder = DynamicHolder.create(id, defaultVal, loader, saver);
            CLIENT_SETTINGS.put(id, holder);
            return holder;
        }
        else return DynamicHolder.create(id, () -> null, (value) -> {});
    }

    public static CompoundTag encode(RegistryAccess registryAccess)
    {
        CompoundTag map = new CompoundTag();
        CONFIG_SETTINGS.forEach((key, value) ->
        {
            if (value.getSyncType().canSend())
            {   Tag encoded = value.encode(registryAccess);
                map.put(value.getName().toString(), encoded);
            }
        });
        return map;
    }

    public static void decode(CompoundTag tag)
    {
        for (DynamicHolder<?> config : CONFIG_SETTINGS.values())
        {
            if (config.getSyncType().canReceive())
            {
                Tag encoded = tag.get(config.getName().toString());
                if (encoded == null) continue;
                config.decode(encoded);
            }
        }
    }

    public static void saveValues(RegistryAccess registryAccess)
    {
        CONFIG_SETTINGS.values().forEach(value ->
        {   if (value.isSynced())
            {   value.save(registryAccess);
            }
        });
    }

    /**
     * Loads settings from TOML and registries
     */
    public static void load(RegistryAccess registryAccess, boolean replace)
    {
        if (registryAccess != null)
        {
            CONFIG_SETTINGS.values().forEach(dynamicHolder ->
            {   dynamicHolder.load(registryAccess, replace);
            });
        }
        else
        {
            ColdSweat.LOGGER.warn("Loading Cold Sweat config settings without registry access. This is normal during startup.");
            CONFIG_SETTINGS.values().forEach(dynamicHolder ->
            {
                if (!dynamicHolder.requiresRegistries())
                {   dynamicHolder.load(replace);
                }
            });
        }
    }

    public static void clear()
    {
        for (Map.Entry<ResourceLocation, DynamicHolder<?>> entry : CONFIG_SETTINGS.entrySet())
        {   entry.getValue().reset();
        }
    }
}
