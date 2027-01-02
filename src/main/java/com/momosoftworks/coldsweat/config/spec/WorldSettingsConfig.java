package com.momosoftworks.coldsweat.config.spec;

import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.compat.CompatManager;
import com.momosoftworks.coldsweat.util.serialization.ListBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Collectors;

public class WorldSettingsConfig
{
    private static final CSConfigSpec SPEC;
    private static final CSConfigSpec.Builder BUILDER = new CSConfigSpec.Builder();

    public static final CSConfigSpec.IntValue HOTTEST_TIME;
    public static final CSConfigSpec.IntValue COLDEST_TIME;

    public static final CSConfigSpec.ConfigValue<List<? extends List<?>>> BIOME_TEMP_OFFSETS;
    public static final CSConfigSpec.ConfigValue<List<? extends List<?>>> BIOME_TEMPERATURES;
    public static final CSConfigSpec.ConfigValue<List<? extends List<?>>> DIMENSION_TEMP_OFFSETS;
    public static final CSConfigSpec.ConfigValue<List<? extends List<?>>> DIMENSION_TEMPERATURES;
    public static final CSConfigSpec.ConfigValue<List<? extends List<?>>> STRUCTURE_TEMP_OFFSETS;
    public static final CSConfigSpec.ConfigValue<List<? extends List<?>>> STRUCTURE_TEMPERATURES;

    public static final CSConfigSpec.ConfigValue<List<? extends List<?>>> BLOCK_TEMPERATURES;
    public static final CSConfigSpec.IntValue MAX_BLOCK_TEMP_RANGE;

    public static final CSConfigSpec.ConfigValue<Boolean> IS_SOUL_FIRE_COLD;

    public static CSConfigSpec.ConfigValue<List<?>> SUMMER_TEMPERATURES;
    public static CSConfigSpec.ConfigValue<List<?>> AUTUMN_TEMPERATURES;
    public static CSConfigSpec.ConfigValue<List<?>> WINTER_TEMPERATURES;
    public static CSConfigSpec.ConfigValue<List<?>> SPRING_TEMPERATURES;

    public static final CSConfigSpec.ConfigValue<Boolean> ENABLE_SMART_HEARTH;
    public static final CSConfigSpec.ConfigValue<Boolean> ENABLE_SMART_BOILER;
    public static final CSConfigSpec.ConfigValue<Boolean> ENABLE_SMART_ICEBOX;
    public static final CSConfigSpec.ConfigValue<Double> SOURCE_EFFECT_STRENGTH;
    public static final CSConfigSpec.ConfigValue<List<? extends String>> SOURCE_SPREAD_WHITELIST;
    public static final CSConfigSpec.ConfigValue<List<? extends String>> SOURCE_SPREAD_BLACKLIST;

    public static final CSConfigSpec.ConfigValue<Integer> HEARTH_RANGE;
    public static final CSConfigSpec.ConfigValue<Integer> HEARTH_MAX_RANGE;
    public static final CSConfigSpec.ConfigValue<Integer> HEARTH_MAX_VOLUME;
    public static final CSConfigSpec.ConfigValue<Integer> HEARTH_WARM_UP_TIME;
    public static final CSConfigSpec.ConfigValue<Integer> HEARTH_MAX_INSULATION;
    public static final CSConfigSpec.ConfigValue<Integer> HEARTH_FUEL_INTERVAL;

    public static final CSConfigSpec.ConfigValue<Integer> BOILER_RANGE;
    public static final CSConfigSpec.ConfigValue<Integer> BOILER_MAX_RANGE;
    public static final CSConfigSpec.ConfigValue<Integer> BOILER_MAX_VOLUME;
    public static final CSConfigSpec.ConfigValue<Integer> BOILER_WARM_UP_TIME;
    public static final CSConfigSpec.ConfigValue<Integer> BOILER_MAX_INSULATION;
    public static final CSConfigSpec.ConfigValue<Integer> BOILER_FUEL_INTERVAL;

    public static final CSConfigSpec.ConfigValue<Integer> ICEBOX_RANGE;
    public static final CSConfigSpec.ConfigValue<Integer> ICEBOX_MAX_RANGE;
    public static final CSConfigSpec.ConfigValue<Integer> ICEBOX_MAX_VOLUME;
    public static final CSConfigSpec.ConfigValue<Integer> ICEBOX_WARM_UP_TIME;
    public static final CSConfigSpec.ConfigValue<Integer> ICEBOX_MAX_INSULATION;
    public static final CSConfigSpec.ConfigValue<Integer> ICEBOX_FUEL_INTERVAL;

    public static final CSConfigSpec.ConfigValue<List<? extends String>> SLEEPING_OVERRIDE_BLOCKS;
    public static final CSConfigSpec.ConfigValue<Boolean> SHOULD_CHECK_SLEEP;

    public static final CSConfigSpec.ConfigValue<Boolean> CUSTOM_WATER_FREEZE_BEHAVIOR;
    public static final CSConfigSpec.ConfigValue<Boolean> CUSTOM_ICE_DROPS;

    public static final CSConfigSpec.ConfigValue<List<?>> SHADE_TEMP_OFFSET;

    public static final CSConfigSpec.DoubleValue DRYOFF_SPEED;
    public static final CSConfigSpec.DoubleValue WATER_SOAK_SPEED;
    public static final CSConfigSpec.DoubleValue RAIN_SOAK_SPEED;
    public static final CSConfigSpec.ConfigValue<List<?>> DEFAULT_WATER_TEMP;
    public static final CSConfigSpec.DoubleValue MAX_RAIN_SOAK;

    /* Compat */
    public static final CSConfigSpec.ConfigValue<Integer> THERMOREGULATOR_INSULATION;

    static
    {
        BUILDER.comment("─────────────────────────────────────────────────────────────────────────",
                        " Anywhere that uses IDs, such as blocks, biomes, dimensions, and structures, also supports:",
                        " • Tags (e.g. \"#minecraft:is_underground\")",
                        " • Comma-separated lists (e.g. \"minecraft:desert,#minecraft:is_badlands\")",
                        "     Applies the setting to all listed IDs. Can use tags, regular IDs, and negation interchangeably",
                        " • Negation (e.g. \"!minecraft:jungle_leaves\")",
                        "     Useful with lists/tags. Excludes the listed IDs from the setting",
                        "     i.e. \"#minecraft:leaves,!minecraft:jungle_leaves\" (all leaves EXCEPT jungle leaves)",
                        " If multiple entries apply to the same thing, the first one is used, unless they were reordered in the config menu",
                        " Settings with \"//v\" will list elements vertically. Removing \"//v\" will list elements in one line",
                        "─────────────────────────────────────────────────────────────────────────");

        /*
         General
         */
        BUILDER.push("General");
            HOTTEST_TIME = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────//v",
                         " The time of day when the world is at its hottest, in ticks",
                         " └── 0 = sunrise, 6000 = noon, 12000 = sunset, 18000 = midnight")
                .defineInRange("Hottest Time", 6000, 0, 24000);
            COLDEST_TIME = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────//v",
                         " The time of day when the world is at its coldest, in ticks",
                         " └── 0 = sunrise, 6000 = noon, 12000 = sunset, 18000 = midnight")
                .defineInRange("Coldest Time", 18000, 0, 24000);
        BUILDER.pop();
        /*
         Dimensions
         */
        BUILDER.push("Dimensions");

            DIMENSION_TEMP_OFFSETS = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────//v",
                         " Applies an offset to the world's temperature across an entire dimension",
                         " ├── Format: [[\"dimension_id\", temperature, *units], [...], etc]",
                         " └── [* = optional]",
                         " • dimension_id: The ID of the dimension (e.g. \"minecraft:the_nether\")",
                         " • temperature: The temperature offset to apply to the dimension",
                         " • *units: The units of the temperature (\"f\", \"c\", or \"mc\"). Defaults to Minecraft units (mc))")
            .defineListAllowEmpty(List.of("Dimension Temperature Offsets"), () -> ListBuilder.begin(
                    List.of("minecraft:the_nether", 32, "f"),
                    List.of("minecraft:the_end", -5, "f"))
                .addIf(CompatManager.isTwilightForestLoaded(), () -> List.of("twilightforest:twilight_forest_type", 10, "f"))
                .addIf(CompatManager.isAetherLoaded(), () -> List.of("aether:the_aether", 32, "f"))
                .build(),
            List::of,
            it -> it instanceof List<?>);

            DIMENSION_TEMPERATURES = BUILDER
            .comment("─────────────────────────────────────────────────────────────────────────//v",
                     " Defines the temperature of a dimension, overriding biome and elevation temperature",
                     " ├── Format: [[\"dimension_id\", temperature, *units], [...], etc]",
                     " └── [* = optional]",
                     " • dimension_id: The ID of the dimension (e.g. \"minecraft:the_nether\")",
                     " • temperature: The temperature of the dimension",
                     " • *units: The units of the temperature (\"f\", \"c\", or \"mc\"). Defaults to Minecraft units (mc))")
            .defineListAllowEmpty(List.of("Dimension Temperatures"), () -> List.of(
                    // No default values
            ),
            List::of,
            it -> it instanceof List<?>);

        BUILDER.pop();

        /*
         Biomes
         */
        BUILDER.push("Biomes");

        BIOME_TEMP_OFFSETS = BUILDER
            .comment("─────────────────────────────────────────────────────────────────────────//v",
                     " Applies an offset to the temperature of a biome",
                     " ├── Format: [[\"biome_id\", lowTemp, highTemp, *units, *waterTemp, *freezingPoint], [...], etc]",
                     " └── [* = optional]",
                     " • biome_id: The ID of the biome (e.g. \"minecraft:desert\")",
                     " • lowTemp: The temperature offset at midnight",
                     " • highTemp: The temperature offset at noon",
                     " • *units: The units of the temperature (\"f\", \"c\", or \"mc\"). Defaults to Minecraft units (mc))",
                     " • *waterTemp: Offsets the temperature of water in the biome",
                     " • *freezingPoint: Offsets the temperature at which water freezes in the biome",
                     " • Use \"\" for both lowTemp and highTemp to leave them unchanged. If a biome is listed more than once, each value is taken from the first entry that has it")
            .defineListAllowEmpty(List.of("Biome Temperature Offsets"), () -> List.of(),
                it -> it instanceof List<?>);

        BIOME_TEMPERATURES = BUILDER
            .comment("─────────────────────────────────────────────────────────────────────────//v",
                     " Defines the temperature of a biome, overriding the biome's default temperature",
                     " ├── Format: [[\"biome_id\", lowTemp, highTemp, *units, *waterTemp, *freezingPoint], [...], etc]",
                     " └── [* = optional]",
                     " • biome_id: The ID of the biome (e.g. \"minecraft:desert\")",
                     " • lowTemp: The temperature of the biome at midnight",
                     " • highTemp: The temperature of the biome at noon",
                     " • *units: The units of the temperature (\"f\", \"c\", or \"mc\"). Defaults to Minecraft units (mc))",
                     " • *waterTemp: The temperature of water in the biome",
                     " • *freezingPoint: The temperature at which water freezes in the biome",
                     " • Use \"\" for both lowTemp and highTemp to leave them unchanged. If a biome is listed more than once, each value is taken from the first entry that has it")
            .defineListAllowEmpty(List.of("Biome Temperatures"), () -> ListBuilder.begin(
                            List.of("minecraft:badlands", 84, 120, "F", 90),
                            List.of("minecraft:bamboo_jungle", 76, 87, "F"),
                            List.of("minecraft:beach", 52, 84, "F"),
                            List.of("minecraft:birch_forest", 47, 77, "F"),
                            List.of("minecraft:cherry_grove", 42, 67, "F"),
                            List.of("minecraft:cold_ocean", 39, 70, "F"),
                            List.of("minecraft:dark_forest", 53, 80, "F"),
                            List.of("minecraft:deep_cold_ocean", 39, 70, "F"),
                            List.of("minecraft:deep_dark", 63, 63, "F"),
                            List.of("minecraft:deep_frozen_ocean", 8, 31, "F"),
                            List.of("minecraft:deep_lukewarm_ocean", 39, 70, "F"),
                            List.of("minecraft:deep_ocean", 39, 70, "F"),
                            List.of("minecraft:desert", 48, 115, "F"),
                            List.of("minecraft:dripstone_caves", "disable"),
                            List.of("minecraft:eroded_badlands", 88, 120, "F", 90),
                            List.of("minecraft:flower_forest", 51, 76, "F"),
                            List.of("minecraft:forest", 51, 76, "F"),
                            List.of("minecraft:frozen_ocean", 15, 31, "F"),
                            List.of("minecraft:frozen_peaks", 8, 31, "F"),
                            List.of("minecraft:frozen_river", 15, 31, "F"),
                            List.of("minecraft:grove", 10, 36, "F"),
                            List.of("minecraft:ice_spikes", 17, 47, "F"),
                            List.of("minecraft:jagged_peaks", -11, 12, "F"),
                            List.of("minecraft:jungle", 76, 89, "F"),
                            List.of("minecraft:lukewarm_ocean", 39, 70, "F"),
                            List.of("minecraft:lush_caves", 39, 70, "F"),
                            List.of("minecraft:mangrove_swamp", 56, 80, "F"),
                            List.of("minecraft:meadow", 42, 67, "F"),
                            List.of("minecraft:mushroom_fields", 61, 84, "F"),
                            List.of("minecraft:ocean", 39, 70, "F"),
                            List.of("minecraft:old_growth_birch_forest", 58, 72, "F"),
                            List.of("minecraft:old_growth_pine_taiga", 48, 62, "F"),
                            List.of("minecraft:old_growth_spruce_taiga", 48, 62, "F"),
                            List.of("minecraft:plains", 52, 84, "F"),
                            List.of("minecraft:river", "disable"),
                            List.of("minecraft:savanna", 70, 95, "F"),
                            List.of("minecraft:savanna_plateau", 76, 98, "F"),
                            List.of("minecraft:small_end_islands", 39, 70, "F"),
                            List.of("minecraft:snowy_beach", 8, 30, "F"),
                            List.of("minecraft:snowy_plains", 8, 30, "F"),
                            List.of("minecraft:snowy_slopes", 24, 32, "F"),
                            List.of("minecraft:snowy_taiga", 8, 30, "F"),
                            List.of("minecraft:soul_sand_valley", 53, 53, "F"),
                            List.of("minecraft:sparse_jungle", 62, 87, "F"),
                            List.of("minecraft:stony_peaks", 60, 94, "F"),
                            List.of("minecraft:stony_shore", 50, 64, "F"),
                            List.of("minecraft:sunflower_plains", 52, 84, "F"),
                            List.of("minecraft:swamp", 72, 84, "F", 78),
                            List.of("minecraft:taiga", 44, 62, "F"),
                            List.of("minecraft:warm_ocean", 67, 76, "F", 82),
                            List.of("minecraft:windswept_forest", 48, 66, "F"),
                            List.of("minecraft:windswept_gravelly_hills", 24, 58, "F"),
                            List.of("minecraft:windswept_hills", 24, 58, "F"),
                            List.of("minecraft:windswept_savanna", 67, 90, "F"),
                            List.of("minecraft:wooded_badlands", 80, 108, "F", 90))
                     .addIf(CompatManager.isBiomesOPlentyLoaded(),
                            () -> List.of("biomesoplenty:bog", 41, 58, "F"),
                            () -> List.of("biomesoplenty:cold_desert", 0, 40, "F"),
                            () -> List.of("biomesoplenty:floodplain", 68, 89, "F"),
                            () -> List.of("biomesoplenty:marsh", 70, 84, "F", 78),
                            () -> List.of("biomesoplenty:crag", 62, 80, "F"),
                            () -> List.of("biomesoplenty:wetland", 63, 83, "F", 74),
                            () -> List.of("biomesoplenty:field", 58, 85, "F"),
                            () -> List.of("biomesoplenty:hot_springs", 26, 54, "F", 85),
                            () -> List.of("biomesoplenty:seasonal_forest", 48, 64, "F"),
                            () -> List.of("biomesoplenty:dune_beach", 67, 78, "F"),
                            () -> List.of("biomesoplenty:forested_field", 58, 78, "F"),
                            () -> List.of("biomesoplenty:muskeg", 10, 32, "F"),
                            () -> List.of("biomesoplenty:lush_desert", 72, 94, "F"),
                            () -> List.of("biomesoplenty:dryland", 67, 97, "F"),
                            () -> List.of("biomesoplenty:maple_woods", 58, 68, "F"),
                            () -> List.of("biomesoplenty:origin_valley", 65, 80, "F"),
                            () -> List.of("biomesoplenty:snowy_maple_woods", 32, 48, "F"),
                            () -> List.of("biomesoplenty:spider_nest", 75, 75, "F"),
                            () -> List.of("biomesoplenty:subtropics", 66, 84, "F"),
                            () -> List.of("biomesoplenty:tundra", 8, 30, "F"),
                            () -> List.of("biomesoplenty:volcanic_plains", 82, 95, "F"),
                            () -> List.of("biomesoplenty:volcano", 94, 120, "F"),
                            () -> List.of("biomesoplenty:wasteland", 78, 105, "F"),
                            () -> List.of("biomesoplenty:wasteland_steppe", 78, 95, "F"))
                    .addIf(CompatManager.isBiomesWeveGoneLoaded(),
                            () -> List.of("biomeswevegone:jacaranda_jungle", 76, 87, "F"),
                            () -> List.of("biomeswevegone:araucaria_savanna", 70, 92, "F"),
                            () -> List.of("biomeswevegone:windswept_desert", 60, 108, "F"),
                            () -> List.of("biomeswevegone:atacama_outback", 60, 108, "F"),
                            () -> List.of("biomeswevegone:baobab_savanna", 70, 95, "F"),
                            () -> List.of("biomeswevegone:ironwood_gour", 69, 90, "F"),
                            () -> List.of("biomeswevegone:bayou", 67, 86, "F", 67),
                            () -> List.of("biomeswevegone:weeping_witch_forest", 56, 73, "F"),
                            () -> List.of("biomeswevegone:zelkova_forest", 44, 61, "F"),
                            () -> List.of("biomeswevegone:maple_taiga", 59, 64, "F", 41),
                            () -> List.of("biomeswevegone:pumpkin_valley", 57, 78, "F"),
                            () -> List.of("biomeswevegone:coniferous_forest", 44, 58, "F"),
                            () -> List.of("biomeswevegone:frosted_coniferous_forest", 10, 31, "F"),
                            () -> List.of("biomeswevegone:crimson_tundra", 20, 38, "F"),
                            () -> List.of("biomeswevegone:dacite_ridges", 40, 65, "F"),
                            () -> List.of("biomeswevegone:skyris_vale", 42, 68, "F"),
                            () -> List.of("biomeswevegone:firecracker_chaparral", 72, 105, "F"),
                            () -> List.of("biomeswevegone:fragment_jungle", 76, 87, "F"),
                            () -> List.of("biomeswevegone:frosted_taiga", 19, 48, "F"),
                            () -> List.of("biomeswevegone:howling_peaks", 15, 33, "F"),
                            () -> List.of("biomeswevegone:mojave_desert", 60, 105, "F"),
                            () -> List.of("biomeswevegone:red_rock_valley", 84, 120, "F", 90),
                            () -> List.of("biomeswevegone:rugged_badlands", 72, 100, "F", 90),
                            () -> List.of("biomeswevegone:white_mangrove_marshes", 70, 86, "F", 78),
                            () -> List.of("biomeswevegone:dead_sea", 72, 82, "F"))
                    .addIf(CompatManager.isAtmosphericLoaded(),
                            () -> List.of("atmospheric:dunes", 78, 115, "F"),
                            () -> List.of("atmospheric:flourishing_dunes", 68, 105, "F"),
                            () -> List.of("atmospheric:petrified_dunes", 58, 120, "F"),
                            () -> List.of("atmospheric:rocky_dunes", 55, 125, "F", 75),
                            () -> List.of("atmospheric:aspen_parkland", 70, 95, "F"),
                            () -> List.of("atmospheric:scrubland", 72, 100, "F"),
                            () -> List.of("atmospheric:spiny_thicket", 78, 100, "F"))
                    .addIf(CompatManager.isEnvironmentalLoaded(),
                            () -> List.of("environmental:marsh", 60, 80, "F", 78))
                    .addIf(CompatManager.isTerralithLoaded(),
                            () -> List.of("terralith:rocky_mountains", 45, 73, "F"),
                            () -> List.of("terralith:blooming_plateau", 49, 78, "F"),
                            () -> List.of("terralith:alpine_grove", 16, 53, "F"),
                            () -> List.of("terralith:yellowstone", 47, 68, "F"),
                            () -> List.of("terralith:forested_highlands", 43, 70, "F"),
                            () -> List.of("terralith:temperate_highlands", 54, 80, "F"),
                            () -> List.of("terralith:sandstone_valley", 78, 114, "F"),
                            () -> List.of("terralith:ancient_sands", 83, 130, "F"),
                            () -> List.of("terralith:arid_highlands", 74, 102, "F"),
                            () -> List.of("terralith:volcanic_crater", 96, 162, "F"),
                            () -> List.of("terralith:volcanic_peaks", 76, 122, "F"),
                            () -> List.of("terralith:basalt_cliffs", 76, 122, "F"),
                            () -> List.of("terralith:birch_taiga", 40, 62, "F"),
                            () -> List.of("terralith:brushland", 64, 89, "F"),
                            () -> List.of("terralith:bryce_canyon", 72, 110, "F"),
                            () -> List.of("terralith:caldera", 58, 71, "F"),
                            () -> List.of("terralith:desert_canyon", 73, 121, "F"),
                            () -> List.of("terralith:desert_spires", 60, 121, "F"),
                            () -> List.of("terralith:fractured_savanna", 65, 92, "F"),
                            () -> List.of("terralith:granite_cliffs", 65, 85, "F"),
                            () -> List.of("terralith:haze_mountain", 62, 74, "F"),
                            () -> List.of("terralith:highlands", 62, 74, "F"),
                            () -> List.of("terralith:red_oasis", 58, 94, "F"),
                            () -> List.of("terralith:shield", 48, 68, "F"),
                            () -> List.of("terralith:shield_clearing", 28, 80, "F"),
                            () -> List.of("terralith:steppe", 44, 78, "F"),
                            () -> List.of("terralith:warped_mesa", 66, 84, "F", -5),
                            () -> List.of("terralith:lush_desert", 70, 105, "F"),
                            () -> List.of("terralith:deep_warm_ocean", 67, 76, "F", 82))
                    .addIf(CompatManager.isWythersLoaded(),
                            () -> List.of("wythers:ancient_copper_beech_forest", 54, 61, "F"),
                            () -> List.of("wythers:ancient_emerald_beech_forest", 54, 59, "F"),
                            () -> List.of("wythers:ancient_golden_beech_forest", 54, 59, "F"),
                            () -> List.of("wythers:ancient_moss_forest", 54, 59, "F"),
                            () -> List.of("wythers:ancient_mossy_swamp", 50, 54, "F"),
                            () -> List.of("wythers:ancient_oak_swamp", 54, 59, "F"),
                            () -> List.of("wythers:ancient_taiga", 59, 64, "F"),
                            () -> List.of("wythers:andesite_crags", 68, 77, "F"),
                            () -> List.of("wythers:aspen_crags", 64, 68, "F"),
                            () -> List.of("wythers:autumnal_crags", 59, 64, "F"),
                            () -> List.of("wythers:autumnal_flower_forest", 64, 68, "F"),
                            () -> List.of("wythers:autumnal_forest", 59, 61, "F"),
                            () -> List.of("wythers:autumnal_forest_edge", 59, 64, "F"),
                            () -> List.of("wythers:autumnal_plains", 64, 68, "F"),
                            () -> List.of("wythers:autumnal_swamp", 54, 59, "F"),
                            () -> List.of("wythers:ayers_rock", 90, 95, "F"),
                            () -> List.of("wythers:badlands_canyon", 86, 95, "F"),
                            () -> List.of("wythers:badlands_desert", 95, 104, "F"),
                            () -> List.of("wythers:badlands_river", 86, 93, "F"),
                            () -> List.of("wythers:bamboo_jungle_canyon", 54, 64, "F"),
                            () -> List.of("wythers:bamboo_jungle_highlands", 55, 59, "F"),
                            () -> List.of("wythers:bamboo_jungle_swamp", 54, 59, "F"),
                            () -> List.of("wythers:bamboo_swamp", 54, 59, "F"),
                            () -> List.of("wythers:bayou", 57, 64, "F", 57),
                            () -> List.of("wythers:berry_bog", 54, 61, "F", 54),
                            () -> List.of("wythers:billabong", 54, 61, "F"),
                            () -> List.of("wythers:birch_swamp", 54, 61, "F"),
                            () -> List.of("wythers:boreal_forest_red", 68, 73, "F"),
                            () -> List.of("wythers:boreal_forest_yellow", 68, 77, "F"),
                            () -> List.of("wythers:cactus_desert", 86, 113, "F"),
                            () -> List.of("wythers:calcite_caverns", 86, 95, "F"),
                            () -> List.of("wythers:calcite_coast", 86, 95, "F"),
                            () -> List.of("wythers:chaparral", 86, 95, "F"),
                            () -> List.of("wythers:cold_island", 30, 37, "F"),
                            () -> List.of("wythers:cold_plains", 23, 36, "F"),
                            () -> List.of("wythers:cold_stony_shore", 14, 36, "F"),
                            () -> List.of("wythers:cool_forest", 41, 50, "F"),
                            () -> List.of("wythers:cool_forest_edge", 41, 50, "F"),
                            () -> List.of("wythers:cool_plains", 41, 50, "F"),
                            () -> List.of("wythers:cool_stony_canyons", 32, 34, "F"),
                            () -> List.of("wythers:cool_stony_peaks", 14, 32, "F"),
                            () -> List.of("wythers:crimson_tundra", 54, 59, "F"),
                            () -> List.of("wythers:danakil_desert", 86, 104, "F"),
                            () -> List.of("wythers:deep_dark_forest", 41, 43, "F"),
                            () -> List.of("wythers:deep_dark_incursion", 63, 63, "F"),
                            () -> List.of("wythers:deep_desert", 86, 104, "F"),
                            () -> List.of("wythers:deep_desert_river", 77, 86, "F"),
                            () -> List.of("wythers:deep_icy_ocean", -4, 32, "F"),
                            () -> List.of("wythers:deep_snowy_taiga", 14, 32, "F"),
                            () -> List.of("wythers:deep_underground", 32, 41, "F"),
                            () -> List.of("wythers:deepslate_shore", 50, 54, "F"),
                            () -> List.of("wythers:desert_beach", 86, 95, "F"),
                            () -> List.of("wythers:desert_island", 104, 113, "F"),
                            () -> List.of("wythers:desert_lakes", 86, 88, "F"),
                            () -> List.of("wythers:desert_pinnacles", 82, 86, "F"),
                            () -> List.of("wythers:desert_river", 86, 95, "F"),
                            () -> List.of("wythers:dripleaf_swamp", 68, 77, "F"),
                            () -> List.of("wythers:dry_savanna", 84, 95, "F"),
                            () -> List.of("wythers:dry_tropical_forest", 68, 79, "F"),
                            () -> List.of("wythers:dry_tropical_grassland", 82, 86, "F"),
                            () -> List.of("wythers:eucalyptus_deanei_forest", 68, 77, "F"),
                            () -> List.of("wythers:eucalyptus_jungle", 68, 77, "F"),
                            () -> List.of("wythers:eucalyptus_jungle_canyon", 68, 77, "F"),
                            () -> List.of("wythers:eucalyptus_salubris_woodland", 68, 77, "F"),
                            () -> List.of("wythers:eucalyptus_woodland", 72, 77, "F"),
                            () -> List.of("wythers:fen", 50, 59, "F"),
                            () -> List.of("wythers:flooded_savanna", 61, 68, "F"),
                            () -> List.of("wythers:flooded_temperate_rainforest", 68, 72, "F"),
                            () -> List.of("wythers:flowering_pantanal", 77, 82, "F"),
                            () -> List.of("wythers:forest_edge", 59, 64, "F"),
                            () -> List.of("wythers:forested_highlands", 59, 64, "F"),
                            () -> List.of("wythers:frigid_island", 32, 41, "F"),
                            () -> List.of("wythers:frozen_island", 5, 32, "F"),
                            () -> List.of("wythers:fungous_dripstone_caves", 41, 50, "F"),
                            () -> List.of("wythers:giant_sequoia_forest", 50, 59, "F"),
                            () -> List.of("wythers:granite_canyon", 59, 68, "F"),
                            () -> List.of("wythers:gravelly_beach", 68, 77, "F"),
                            () -> List.of("wythers:gravelly_river", 59, 68, "F"),
                            () -> List.of("wythers:guelta", 59, 64, "F"),
                            () -> List.of("wythers:harvest_fields", 68, 79, "F"),
                            () -> List.of("wythers:highland_plains", 68, 77, "F"),
                            () -> List.of("wythers:highlands", 68, 77, "F"),
                            () -> List.of("wythers:huangshan_highlands", 59, 77, "F"),
                            () -> List.of("wythers:humid_tropical_grassland", 68, 79, "F"),
                            () -> List.of("wythers:icy_crags", 23, 32, "F"),
                            () -> List.of("wythers:icy_river", 23, 32, "F"),
                            () -> List.of("wythers:icy_shore", 23, 32, "F"),
                            () -> List.of("wythers:icy_volcano", 34, 36, "F"),
                            () -> List.of("wythers:jacaranda_savanna", 68, 77, "F"),
                            () -> List.of("wythers:jade_highlands", 68, 77, "F"),
                            () -> List.of("wythers:jungle_canyon", 68, 77, "F"),
                            () -> List.of("wythers:jungle_island", 68, 77, "F"),
                            () -> List.of("wythers:jungle_river", 68, 77, "F"),
                            () -> List.of("wythers:kwongan_heath", 86, 122, "F"),
                            () -> List.of("wythers:lantern_river", 59, 68, "F"),
                            () -> List.of("wythers:lapacho_plains", 68, 77, "F"),
                            () -> List.of("wythers:larch_taiga", 68, 72, "F"),
                            () -> List.of("wythers:lichenous_caves", 59, 68, "F"),
                            () -> List.of("wythers:lush_shroom_caves", 59, 64, "F"),
                            () -> List.of("wythers:maple_mountains", 59, 64, "F"),
                            () -> List.of("wythers:marsh", 54, 59, "F"),
                            () -> List.of("wythers:mediterranean_island", 59, 64, "F"),
                            () -> List.of("wythers:mediterranean_island_thermal_springs", 77, 86, "F"),
                            () -> List.of("wythers:mossy_caves", 54, 59, "F"),
                            () -> List.of("wythers:mossy_dripstone_caves", 54, 59, "F"),
                            () -> List.of("wythers:mud_pools", 68, 77, "F"),
                            () -> List.of("wythers:mushroom_caves", 68, 77, "F"),
                            () -> List.of("wythers:mushroom_island", 77, 82, "F"),
                            () -> List.of("wythers:old_growth_taiga_crags", 64, 82, "F"),
                            () -> List.of("wythers:old_growth_taiga_swamp", 64, 72, "F"),
                            () -> List.of("wythers:outback", 86, 100, "F"),
                            () -> List.of("wythers:outback_desert", 104, 113, "F"),
                            () -> List.of("wythers:pantanal", 54, 64, "F"),
                            () -> List.of("wythers:phantasmal_swamp", 59, 61, "F"),
                            () -> List.of("wythers:pine_barrens", 68, 79, "F"),
                            () -> List.of("wythers:red_desert", 86, 95, "F"),
                            () -> List.of("wythers:red_rock_canyon", 86, 90, "F"),
                            () -> List.of("wythers:sakura_forest", 79, 90, "F"),
                            () -> List.of("wythers:salt_lakes_pink", 61, 82, "F"),
                            () -> List.of("wythers:salt_lakes_turquoise", 61, 68, "F"),
                            () -> List.of("wythers:salt_lakes_white", 61, 84, "F"),
                            () -> List.of("wythers:sand_dunes", 86, 95, "F"),
                            () -> List.of("wythers:sandy_jungle", 86, 100, "F"),
                            () -> List.of("wythers:savanna_badlands", 95, 102, "F"),
                            () -> List.of("wythers:savanna_basaltic_incursions", 95, 104, "F"),
                            () -> List.of("wythers:savanna_river", 86, 95, "F"),
                            () -> List.of("wythers:scrub_forest", 68, 82, "F"),
                            () -> List.of("wythers:scrubland", 59, 64, "F"),
                            () -> List.of("wythers:snowy_canyon", 23, 32, "F"),
                            () -> List.of("wythers:snowy_fen", 14, 32, "F"),
                            () -> List.of("wythers:snowy_peaks", -4, 32, "F"),
                            () -> List.of("wythers:snowy_thermal_taiga", 32, 41, "F"),
                            () -> List.of("wythers:sparse_eucalyptus_woodland", 68, 77, "F"),
                            () -> List.of("wythers:spring_flower_fields", 68, 82, "F"),
                            () -> List.of("wythers:spring_flower_forest", 68, 82, "F"),
                            () -> List.of("wythers:subtropical_forest", 59, 64, "F"),
                            () -> List.of("wythers:subtropical_forest_edge", 59, 64, "F"),
                            () -> List.of("wythers:subtropical_grassland", 59, 68, "F"),
                            () -> List.of("wythers:taiga_crags", 54, 61, "F"),
                            () -> List.of("wythers:tangled_forest", 54, 61, "F"),
                            () -> List.of("wythers:temperate_island", 68, 77, "F"),
                            () -> List.of("wythers:temperate_rainforest", 68, 77, "F"),
                            () -> List.of("wythers:temperate_rainforest_crags", 68, 77, "F"),
                            () -> List.of("wythers:tepui", 50, 59, "F"),
                            () -> List.of("wythers:thermal_taiga", 68, 77, "F"),
                            () -> List.of("wythers:thermal_taiga_crags", 68, 77, "F"),
                            () -> List.of("wythers:tibesti_mountains", 86, 95, "F"),
                            () -> List.of("wythers:tropical_beach", 95, 100, "F"),
                            () -> List.of("wythers:tropical_forest", 72, 86, "F"),
                            () -> List.of("wythers:tropical_forest_canyon", 77, 86, "F"),
                            () -> List.of("wythers:tropical_forest_river", 72, 86, "F"),
                            () -> List.of("wythers:tropical_grassland", 68, 86, "F"),
                            () -> List.of("wythers:tropical_island", 75, 93, "F"),
                            () -> List.of("wythers:tropical_rainforest", 77, 90, "F"),
                            () -> List.of("wythers:tropical_volcano", 104, 122, "F"),
                            () -> List.of("wythers:tsingy_forest", 59, 64, "F"),
                            () -> List.of("wythers:tundra", 50, 59, "F"),
                            () -> List.of("wythers:underground", 59, 64, "F"),
                            () -> List.of("wythers:volcanic_chamber", 95, 113, "F"),
                            () -> List.of("wythers:volcanic_crater", 95, 113, "F"),
                            () -> List.of("wythers:volcano", 104, 122, "F"),
                            () -> List.of("wythers:warm_birch_forest", 86, 99, "F"),
                            () -> List.of("wythers:warm_stony_shore", 86, 99, "F"),
                            () -> List.of("wythers:waterlily_swamp", 59, 64, "F"),
                            () -> List.of("wythers:wistman_woods", 64, 68, "F"),
                            () -> List.of("wythers:wooded_desert", 72, 77, "F"),
                            () -> List.of("wythers:wooded_savanna", 72, 79, "F")
                    ).addIf(CompatManager.isRegionsUnexploredLoaded(),
                            () -> List.of("regions_unexplored:alpha_grove", 65, 85, "F"),
                            () -> List.of("regions_unexplored:arid_mountains", 85, 120, "F"),
                            () -> List.of("regions_unexplored:ashen_woodland", 70, 90, "F"),
                            () -> List.of("regions_unexplored:autumnal_maple_forest", 60, 85, "F"),
                            () -> List.of("regions_unexplored:bamboo_forest", 76, 87, "F"),
                            () -> List.of("regions_unexplored:baobab_savanna", 70, 95, "F"),
                            () -> List.of("regions_unexplored:barley_fields", 66, 82, "F"),
                            () -> List.of("regions_unexplored:bioshroom_caves", 80, 80, "F"),
                            () -> List.of("regions_unexplored:blackstone_basin", 85, 85, "F"),
                            () -> List.of("regions_unexplored:blackwood_taiga", 48, 68, "F"),
                            () -> List.of("regions_unexplored:chalk_cliffs", 60, 88, "F"),
                            () -> List.of("regions_unexplored:cold_boreal_taiga", 40, 59, "F"),
                            () -> List.of("regions_unexplored:cold_deciduous_forest", 43, 62, "F"),
                            () -> List.of("regions_unexplored:dry_bushland", 72, 89, "F"),
                            () -> List.of("regions_unexplored:eucalyptus_forest", 69, 86, "F"),
                            () -> List.of("regions_unexplored:frozen_pine_taiga", 34, 62, "F"),
                            () -> List.of("regions_unexplored:frozen_tundra", 30, 59, "F"),
                            () -> List.of("regions_unexplored:fungal_fen", 60, 82, "F"),
                            () -> List.of("regions_unexplored:gravel_beach", 62, 80, "F"),
                            () -> List.of("regions_unexplored:highland_fields", 60, 78, "F"),
                            () -> List.of("regions_unexplored:hyacinth_deeps", 60, 78, "F"),
                            () -> List.of("regions_unexplored:icy_heights", 30, 52, "F"),
                            () -> List.of("regions_unexplored:joshua_desert", 72, 92, "F"),
                            () -> List.of("regions_unexplored:maple_forest", 62, 82, "F"),
                            () -> List.of("regions_unexplored:mountains", 60, 85, "F"),
                            () -> List.of("regions_unexplored:muddy_river", 65, 85, "F"),
                            () -> List.of("regions_unexplored:orchard", 62, 85, "F"),
                            () -> List.of("regions_unexplored:outback", 62, 97, "F"),
                            () -> List.of("regions_unexplored:pine_slopes", 53, 74, "F"),
                            () -> List.of("regions_unexplored:poppy_fields", 64, 84, "F"),
                            () -> List.of("regions_unexplored:prairie", 66, 82, "F"),
                            () -> List.of("regions_unexplored:pumpkin_fields", 60, 80, "F"),
                            () -> List.of("regions_unexplored:redstone_caves", 80, 80, "F"),
                            () -> List.of("regions_unexplored:rocky_reef", 68, 86, "F"),
                            () -> List.of("regions_unexplored:saguaro_desert", 53, 120, "F"),
                            () -> List.of("regions_unexplored:scorching_caves", 90, 90, "F"),
                            () -> List.of("regions_unexplored:shrubland", 64, 86, "F"),
                            () -> List.of("regions_unexplored:silver_birch_forest", 65, 85, "F"),
                            () -> List.of("regions_unexplored:spires", 20, 50, "F"),
                            () -> List.of("regions_unexplored:steppe", 72, 89, "F"),
                            () -> List.of("regions_unexplored:temperate_grove", 65, 85, "F"),
                            () -> List.of("regions_unexplored:towering_cliffs", 65, 85, "F"),
                            () -> List.of("regions_unexplored:tropical_river", 74, 85, "F"),
                            () -> List.of("regions_unexplored:willow_forest", 63, 82, "F"),
                            () -> List.of("regions_unexplored:tundra", 30, 59, "F")
                    ).build(),
                it -> it instanceof List<?>);

        BUILDER.pop();


        BUILDER.push("Blocks");

            BLOCK_TEMPERATURES = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────//v",
                         " Applies temperature-emitting properties to blocks",
                         " ├── Format: [[\"block_id\", temperature, range, *units, *maxEffect, *\"predicates\", *\"{nbt}\", *tempLimit], [...], etc]",
                         " └── [* = optional]",
                         " • block_id: The ID of the block (i.e. \"minecraft:lava\")",
                         " • temperature: The temperature of the block, in Minecraft units",
                         " • range: The radius of the block's temperature effect, in blocks",
                         " • *units: The units of the temperature (\"f\", \"c\", or \"mc\"). Defaults to Minecraft units (mc))",
                         " • *maxEffect: The maximum cumulative temperature change this block can cause to a player (even with multiple blocks)",
                         " • *predicates: The state that the block must have for the temperature to be applied (i.e. \"lit=true\").",
                         "   (Define multiple predicates by separating them with commas [i.e. \"lit=true,waterlogged=false\"])",
                         "   (Predicates can also be a range [i.e. \"level=1:7\"] or a list of values [i.e. \"facing=north|south\"])",
                         " • *nbt: The NBT data that the block must have for the temperature to be applied.",
                         " • *tempLimit: The maximum world temperature at which this block temp will have any effect.",
                         "   (Represents the minimum temp if the block temp is negative)")
                .defineListAllowEmpty(List.of("Block Temperatures"), () -> ListBuilder.begin(
                                            List.of("cold_sweat:boiler",         15, 7, "f", 36, "lit=true", "", 212),
                                            List.of("cold_sweat:icebox",        -15, 7, "f", 36, "frosted=true", "", 32),
                                            List.of("#c:furnaces",                15, 7, "f", 36, "lit=true", "", 212),
                                            List.of("minecraft:lava",            30, 7, "f", 200, "", "", 1000, true),
                                            List.of("#minecraft:fire",           25, 7, "f", 50, "", "", 400),
                                            List.of("#minecraft:campfires",      25, 7, "f", 50, "lit=true", " ", 400),
                                            List.of("minecraft:magma_block",     20, 3, "f", 48),
                                            List.of("minecraft:lava_cauldron",   30, 7, "f", 200, "", "", 1000, true),
                                            List.of("minecraft:ice",            -10, 4, "f", 24, "", "", 33),
                                            List.of("minecraft:packed_ice",     -15, 4, "f", 48, "", "", 16),
                                            List.of("minecraft:blue_ice",       -20, 4, "f", 64, "", "", 0),
                                            List.of("#minecraft:ice",            -6, 4, "f", 27, "", "", 33)
                                      ).addIf(CompatManager.isCreateLoaded(),
                                            () -> List.of("create:blaze_burner", 5,  3, "f", 30, "blaze=smouldering", "", 400),
                                            () -> List.of("create:blaze_burner", 12, 4, "f", 30, "blaze=fading", "", 400),
                                            () -> List.of("create:blaze_burner", 20, 5, "f", 45, "blaze=kindled", "", 400),
                                            () -> List.of("create:blaze_burner", 30, 6, "f", 60, "blaze=seething", "", 400))
                                      .build(),
                            it -> it instanceof List<?>);

            MAX_BLOCK_TEMP_RANGE = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The maximum range of blocks' area of effect",
                         " - Note: This will not change anything unless blocks are configured to utilize the expanded range",
                         " - This value is limited to 16 for performance reasons")
                .defineInRange("Block Range", 7, 1, 16);

            CUSTOM_WATER_FREEZE_BEHAVIOR = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " When set to true, uses Cold Sweat's temperature system to determine water freezing behavior")
                .define("Custom Freezing Behavior", true);

            CUSTOM_ICE_DROPS = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " When set to true, modifies ice blocks to be harvestable with a pickaxe and tweaks its mining speed")
                .define("Custom Ice Drops", true);

            DRYOFF_SPEED = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The speed at which wet players dry off")
                .defineInRange("Dryoff Speed", 0.0015, 0.0, Double.POSITIVE_INFINITY);

            WATER_SOAK_SPEED = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The speed at which players become soaked when in water")
                .defineInRange("Water Soak Speed", 0.1, 0.0, Double.POSITIVE_INFINITY);

            RAIN_SOAK_SPEED = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The speed at which players become soaked when in rain")
                .defineInRange("Rain Soak Speed", 0.0125, 0.0, Double.POSITIVE_INFINITY);

            DEFAULT_WATER_TEMP = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The default temperature of water",
                         " └── Format: [temperature, *units]")
                .defineList("Default Water Temperature",
                            List.of(-10, "f"),
                            it -> it instanceof Number || it instanceof String);

            MAX_RAIN_SOAK = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The maximum temperature effect of rain soaking on the player, in MC units")
                .defineInRange("Max Rain Soak", 0.2, 0.0, Double.POSITIVE_INFINITY);

        BUILDER.pop();


        BUILDER.push("Structures");

            STRUCTURE_TEMPERATURES = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " Overrides the world temperature when the player is within this structure",
                         " ├── Format: [[\"structure_id\", temperature, *units], [...], etc]",
                         " └── [* = optional]",
                         " • structure_id: The ID of the structure (i.e. \"minecraft:stronghold\")",
                         " • temperature: The temperature of the structure, in Minecraft units",
                         " • *units: The units of the temperature (\"f\" for Fahrenheit, \"c\" for Celsius, \"mc\" for Minecraft units)")
                .defineListAllowEmpty(List.of("Structure Temperatures"), () -> List.of(
                        // empty
                ), it -> it instanceof List<?>);

            STRUCTURE_TEMP_OFFSETS = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " Offsets the world temperature when the player is within this structure",
                         " ├── Format: [[\"structure_id\", offset, *units], [...], etc]",
                         " └── [* = optional]",
                         " • structure_id: The ID of the structure (i.e. \"minecraft:igloo\")",
                         " • offset: The temperature offset of the structure, in Minecraft units",
                         " • *units: The units of the temperature (\"f\" for Fahrenheit, \"c\" for Celsius, \"mc\" for Minecraft units)")
                .defineListAllowEmpty(List.of("Structure Temperature Offsets"), () -> List.of(
                        // empty
                ), it -> it instanceof List<?>);

        BUILDER.pop();


        BUILDER.push("Misc");

            SHADE_TEMP_OFFSET = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " A temperature offset applied when in complete shade or when the sky is overcast",
                         " └── Format: [offset, *units]")
                .defineList("Shade Temperature Offset",
                            List.of(-9, "f"),
                            it -> it instanceof Number || it instanceof String);

            SLEEPING_OVERRIDE_BLOCKS = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " List of blocks that will allow the player to sleep on them, regardless of the \"Prevent Sleep When in Danger\" setting",
                         " Use this list if the player is not getting the temperature effect from sleeping on particular blocks")
                .defineListAllowEmpty(List.of("Sleep Check Override Blocks"), () -> ListBuilder.<String>begin()
                        .addIf(CompatManager.modLoaded("comforts"),
                                () -> "#comforts:sleeping_bags")
                        .build(),
                it -> it instanceof String);

            SHOULD_CHECK_SLEEP = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " When set to true, players cannot sleep if they are cold or hot enough to die")
                .define("Check Sleeping Conditions", true);

            IS_SOUL_FIRE_COLD = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " Converts damage dealt by Soul Fire to cold damage (default: true)",
                         " Does not affect the block's temperature")
                .define("Cold Soul Fire", true);

        BUILDER.pop();


        BUILDER.comment("\"Thermal sources\" are blocks that have a smokestack and give frigidness/warmth. like the hearth, boiler, and iceobx")
               .push("Thermal Sources");

            SOURCE_EFFECT_STRENGTH = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " How effective thermal sources are at normalizing temperature")
                .defineInRange("Thermal Source Strength", 0.75, 0, 1.0);

            SOURCE_SPREAD_WHITELIST = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " List of additional blocks that thermal sources can spread through",
                         " Use this list if thermal sources aren't spreading through particular blocks that they should")
                .defineListAllowEmpty(List.of("Thermal Source Spread Whitelist"), ListBuilder.begin(
                                              "minecraft:iron_bars",
                                              "#minecraft:leaves")
                                          .addIf(CompatManager.isCreateLoaded(),
                                              () -> "create:encased_fluid_pipe")
                                          .build(),
                                      o -> o instanceof String);

            SOURCE_SPREAD_BLACKLIST = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " List of additional blocks that thermal sources spread through",
                         " Use this list if thermal sources are spreading through particular blocks that they shouldn't")
                .defineListAllowEmpty(List.of("Thermal Source Spread Blacklist"), () -> List.of(
                                            "minecraft:water"
                ), o -> o instanceof String);

        BUILDER.push("Hearth");

            ENABLE_SMART_HEARTH = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " Allows the hearth to automatically turn on/off based on nearby players' temperature",
                         " If false, it turns on/off by redstone signal instead")
                .define("Automatic Hearth", false);
            HEARTH_RANGE = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The distance the hearth's air will travel from a source, like the hearth itself or the end of a pipe")
                .defineInRange("Hearth Range", 20, 0, Integer.MAX_VALUE);
            HEARTH_MAX_RANGE = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The maximum distance that air can be piped away from the hearth")
                .defineInRange("Max Hearth Range", 96, 0, Integer.MAX_VALUE);
            HEARTH_MAX_VOLUME = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The maximum volume of the hearth's area of effect")
                .defineInRange("Hearth Volume", 12000, 1, Integer.MAX_VALUE);
            HEARTH_WARM_UP_TIME = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The time it takes for the hearth to be fully functional after being placed")
                .defineInRange("Hearth Warm-Up Time", 1200, 0, Integer.MAX_VALUE);
            HEARTH_MAX_INSULATION = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The maximum amount of insulation that the hearth can provide")
                .defineInRange("Hearth Effect Strength", 10, 0, 10);
            HEARTH_FUEL_INTERVAL = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " How often the hearth consumes fuel (in ticks)",
                         " Lower numbers cause fuel to be consumed faster. Setting to 0 disables fuel consumption")
                .defineInRange("Hearth Fuel Consumption Interval", 40, 0, Integer.MAX_VALUE);

        BUILDER.pop();

        BUILDER.push("Boiler");

            ENABLE_SMART_BOILER = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " Allows the boiler to automatically turn on/off based on nearby players' temperature",
                         " If false, it turns on/off by redstone signal instead")
                .define("Automatic Boiler", false);
            BOILER_RANGE = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The distance the boiler's air will travel from a source, like the boiler itself or the end of a pipe")
                .defineInRange("Boiler Range", 16, 0, Integer.MAX_VALUE);
            BOILER_MAX_RANGE = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The maximum distance that air can be piped away from the boiler")
                .defineInRange("Max Boiler Range", 96, 0, Integer.MAX_VALUE);
            BOILER_MAX_VOLUME = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The maximum volume of the boiler's area of effect")
                .defineInRange("Boiler Volume", 2000, 1, Integer.MAX_VALUE);
            BOILER_WARM_UP_TIME = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The time it takes for the boiler to be fully functional after being placed")
                .defineInRange("Boiler Warm-Up Time", 1200, 0, Integer.MAX_VALUE);
            BOILER_MAX_INSULATION = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The maximum amount of insulation that the boiler can provide")
                .defineInRange("Boiler Warmth Strength", 5, 0, 10);
            BOILER_FUEL_INTERVAL = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " How often the boiler consumes fuel (in ticks)",
                         " Lower numbers cause fuel to be consumed faster. Setting to 0 disables fuel consumption")
                .defineInRange("Boiler Fuel Consumption Interval", 40, 0, Integer.MAX_VALUE);

        BUILDER.pop();

        BUILDER.push("Icebox");

            ENABLE_SMART_ICEBOX = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " Allows the icebox to automatically turn on/off based on nearby players' temperature",
                         " If false, it turns on/off by redstone signal instead")
                .define("Automatic Icebox", false);
            ICEBOX_RANGE = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The distance the icebox's air will travel from a source, like the icebox itself or the end of a pipe")
                .defineInRange("Icebox Range", 16, 0, Integer.MAX_VALUE);
            ICEBOX_MAX_RANGE = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The maximum distance that air can be piped away from the icebox")
                .defineInRange("Max Icebox Range", 96, 0, Integer.MAX_VALUE);
            ICEBOX_MAX_VOLUME = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The maximum volume of the icebox's area of effect")
                .defineInRange("Icebox Volume", 2000, 1, Integer.MAX_VALUE);
            ICEBOX_WARM_UP_TIME = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The time it takes for the icebox to be fully functional after being placed")
                .defineInRange("Icebox Warm-Up Time", 1200, 0, Integer.MAX_VALUE);
            ICEBOX_MAX_INSULATION = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " The maximum amount of insulation that the icebox can provide")
                .defineInRange("Icebox Chill Strength", 5, 0, 10);
            ICEBOX_FUEL_INTERVAL = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " How often the icebox consumes fuel (in ticks)",
                         " Lower numbers cause fuel to be consumed faster. Setting to 0 disables fuel consumption")
                .defineInRange("Icebox Fuel Consumption Interval", 40, 0, Integer.MAX_VALUE);

        BUILDER.pop();

        if (CompatManager.isToughAsNailsLoaded())
        {
            BUILDER.push("Thermoregulator");
                THERMOREGULATOR_INSULATION = BUILDER
                    .comment("─────────────────────────────────────────────────────────────────────────",
                             " The amount of insulation that Tough as Nails's thermoregulator provides",
                             " ⌄ ")
                    .defineInRange("Thermoregulator Effect Strength", 10, 0, 10);
            BUILDER.pop();
        }
        else
        {   THERMOREGULATOR_INSULATION = null;
        }

        BUILDER.pop();


        BUILDER.push("Compatibility");
        /* Seasons config */
        if (!CompatManager.getSeasonsMods().isEmpty())
        {
            BUILDER.push("Seasons");

            BUILDER.comment("─────────────────────────────────────────────────────────────────────────",
                            " Defines the temperature changes caused by each season",
                            " ├── Format: [seasonStart, seasonMid, seasonEnd, *units]",
                            " └── [* = optional]",
                            " • seasonStart/Mid/End: The temperature offset at the start, middle, and end of the season",
                            " • *units: The unit of temperature (C, F, or MC)",
                            " ⌄ ");

                SUMMER_TEMPERATURES = BUILDER
                    .defineList("Summer", Arrays.asList(
                            0.4, 0.6, 0.4
                    ), it -> it instanceof Number || it instanceof String);

                AUTUMN_TEMPERATURES = BUILDER
                    .defineList("Autumn", Arrays.asList(
                            0.2, 0, -0.2
                    ), it -> it instanceof Number || it instanceof String);

                WINTER_TEMPERATURES = BUILDER
                    .defineList("Winter", Arrays.asList(
                            -0.4, -0.6, -0.4
                    ), it -> it instanceof Number || it instanceof String);

                SPRING_TEMPERATURES = BUILDER
                    .defineList("Spring", Arrays.asList(
                            -0.2, 0, 0.2
                    ), it -> it instanceof Number || it instanceof String);

            BUILDER.pop();
        }
        BUILDER.pop();

        SPEC = BUILDER.build();
    }

    public static void setup(ModContainer modContainer)
    {
        Path configPath = FMLPaths.CONFIGDIR.get();
        Path csConfigPath = Paths.get(configPath.toAbsolutePath().toString(), "coldsweat");

        // Create the config folder
        try
        {   Files.createDirectory(csConfigPath);
        }
        catch (Exception ignored) {}

        modContainer.registerConfig(ModConfig.Type.LOCAL, SPEC, "coldsweat/world.toml");
    }

    public static void save()
    {   SPEC.save();
    }

    public static synchronized void setSourceSpreadWhitelist(List<Identifier> whitelist)
    {   synchronized (SOURCE_SPREAD_WHITELIST)
        {   SOURCE_SPREAD_WHITELIST.set(whitelist.stream().map(Identifier::toString).collect(Collectors.toList()));
        }
    }

    public static synchronized void setSourceSpreadBlacklist(List<Identifier> blacklist)
    {   synchronized (SOURCE_SPREAD_BLACKLIST)
        {   SOURCE_SPREAD_BLACKLIST.set(blacklist.stream().map(Identifier::toString).collect(Collectors.toList()));
        }
    }
}
