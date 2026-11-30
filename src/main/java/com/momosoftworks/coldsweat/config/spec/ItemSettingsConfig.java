package com.momosoftworks.coldsweat.config.spec;

import com.momosoftworks.coldsweat.compat.CompatManager;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.util.serialization.ListBuilder;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class ItemSettingsConfig
{
    private static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.ConfigValue<List<? extends List<?>>> BOILER_FUELS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends List<?>>> ICEBOX_FUELS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends List<?>>> HEARTH_FUELS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> HEARTH_POTION_BLACKLIST;
    public static final ForgeConfigSpec.BooleanValue ALLOW_POTIONS_IN_HEARTH;
    public static final ForgeConfigSpec.ConfigValue<List<? extends List<?>>> SOULSPRING_LAMP_FUELS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> SOULSPRING_LAMP_DIMENSIONS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends List<?>>> FOOD_TEMPERATURES;
    public static final ForgeConfigSpec.ConfigValue<List<? extends List<?>>> ITEM_TEMPERATURES;

    public static final ForgeConfigSpec.ConfigValue<List<? extends List<?>>> INSULATION_ITEMS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> INSULATION_BLACKLIST;
    public static final ForgeConfigSpec.ConfigValue<List<? extends List<?>>> INSULATING_ARMOR;
    public static final ForgeConfigSpec.ConfigValue<List<?>> INSULATION_SLOTS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends List<?>>> INSULATION_SLOT_OVERRIDES;

    public static final ForgeConfigSpec.IntValue WATERSKIN_CONSUME_STRENGTH;
    public static final ForgeConfigSpec.DoubleValue WATERSKIN_HOTBAR_STRENGTH;
    public static final ForgeConfigSpec.DoubleValue WATERSKIN_NEUTRALIZE_SPEED;
    public static final ForgeConfigSpec.IntValue WATERSKIN_USES;
    public static final ForgeConfigSpec.DoubleValue SOULSPRING_LAMP_STRENGTH;

    public static final ForgeConfigSpec.ConfigValue<Boolean> FIRE_RESISTANCE_BLOCKS_OVERHEATING;
    public static final ForgeConfigSpec.ConfigValue<Boolean> ICE_RESISTANCE_BLOCKS_FREEZING;
    public static final ForgeConfigSpec.ConfigValue<Boolean> REQUIRE_THERMOMETER;

    public static final ForgeConfigSpec.ConfigValue<List<? extends List<?>>> DRYING_ITEMS;

    // Compat settings
    public static final ForgeConfigSpec.ConfigValue<List<? extends List<?>>> INSULATING_CURIOS;

    static
    {
        ConfigSettings.Difficulty defaultDiff = ConfigSettings.DEFAULT_DIFFICULTY;

        BUILDER.comment("─────────────────────────────────────────────────────────────────────────",
                        " Anywhere that uses item IDs also supports:",
                        " • Tags (e.g. \"#minecraft:planks\")",
                        " • Comma-separated lists (e.g. \"minecraft:blaze_powder,#forge:rods/blaze\")",
                        "     Applies the setting to all listed IDs. Can use tags, regular IDs, and negation interchangeably",
                        " • Negation (e.g. \"!minecraft:black_dye\")",
                        "     Useful with lists/tags. Excludes the listed IDs from the setting",
                        "     i.e. \"#forge:dyes,!minecraft:black_dye\" (all dyes EXCEPT black dye)",
                        " Settings with \"//v\" will list elements vertically. Removing \"//v\" will list elements in one line",
                        "─────────────────────────────────────────────────────────────────────────");

        BUILDER.comment("─────────────────────────────────────────────────────────────────────────",
                        " Defines items that can be used as fuel",
                        " └── Format: [[\"item_id\", amount], [\"item_id\", amount], [...], etc]",
                        " • item_id: The item's ID (i.e. \"minecraft:coal\").",
                        " • amount: The amount of fuel the item provides. Higher values mean the item burns longer",
                        " ⌄ ")
        .push("Fuel Items");
            BOILER_FUELS = BUILDER
                .comment("─────────────────────────────────//v")
                .defineListAllowEmpty(Arrays.asList("Boiler"), () -> ListBuilder.begin(
                                Arrays.asList("#minecraft:planks",         10),
                                Arrays.asList("#minecraft:coals",          55),
                                Arrays.asList("#minecraft:logs_that_burn", 40),
                                Arrays.asList("minecraft:dried_kelp_block", 40),
                                Arrays.asList("minecraft:coal_block",      500),
                                Arrays.asList("minecraft:magma_block",     333),
                                Arrays.asList("minecraft:lava_bucket",     1000)
                        ).build(),
                        it ->
                        {
                            if (it instanceof List<?>)
                            {   List<?> list = ((List<?>) it);
                                return list.size() == 2 && list.get(0) instanceof String && (list.get(1) instanceof Number || list.get(1) instanceof String);
                            }
                            return false;
                        });

        ICEBOX_FUELS = BUILDER
                .comment("─────────────────────────────────//v")
                .defineListAllowEmpty(Arrays.asList("Icebox"), () -> ListBuilder.begin(
                                Arrays.asList("minecraft:snowball",           10),
                                Arrays.asList("minecraft:clay_ball",          37),
                                Arrays.asList("minecraft:snow_block",         40),
                                Arrays.asList("minecraft:ice",                250),
                                Arrays.asList("minecraft:clay",               333),
                                Arrays.asList("minecraft:packed_ice",         1000)
                        ).build(),
                        it ->
                        {
                            if (it instanceof List<?>)
                            {   List<?> list = ((List<?>) it);
                                return list.size() == 2 && list.get(0) instanceof String && (list.get(1) instanceof Number || list.get(1) instanceof String);
                            }
                            return false;
                        });

            HEARTH_FUELS = BUILDER
                .comment("─────────────────────────────────//v",
                         " (Negative values indicate cold fuel")
                .defineListAllowEmpty(Collections.singletonList("Hearth"), () -> ListBuilder.begin(
                                // Hot
                                Arrays.asList("#minecraft:planks",         10),
                                Arrays.asList("#minecraft:coals",          55),
                                Arrays.asList("#minecraft:logs_that_burn", 40),
                                Arrays.asList("minecraft:dried_kelp_block", 40),
                                Arrays.asList("minecraft:coal_block",      500),
                                Arrays.asList("minecraft:magma_block",     333),
                                Arrays.asList("minecraft:lava_bucket",     1000),
                                // Cold
                                Arrays.asList("minecraft:snowball",           -10),
                                Arrays.asList("minecraft:clay_ball",          -37),
                                Arrays.asList("minecraft:snow_block",         -40),
                                Arrays.asList("minecraft:ice",                -250),
                                Arrays.asList("minecraft:clay",               -333),
                                Arrays.asList("minecraft:packed_ice",         -1000)
                        ).build(),
                        it ->
                        {
                            if (it instanceof List<?>)
                            {   List<?> list = ((List<?>) it);
                                return list.size() == 2 && list.get(0) instanceof String && (list.get(1) instanceof Number || list.get(1) instanceof String);
                            }
                            return false;
                        });
        BUILDER.pop();


        BUILDER.push("Hearth Extras");

            HEARTH_POTION_BLACKLIST = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────//v",
                         " Potions containing any of these effects will not be allowed in the hearth",
                         " └── Format: [\"effect_id\", \"effect_id\", ...etc]",
                         " ⌄ ")
                .defineListAllowEmpty(Arrays.asList("Blacklisted Hearth Potions"), () -> ListBuilder.begin(
                                              "minecraft:instant_damage",
                                              "minecraft:poison",
                                              "minecraft:wither",
                                              "minecraft:weakness",
                                              "minecraft:mining_fatigue",
                                              "minecraft:slowness"
                                      ).build(),
                                      it -> it instanceof String);
            ALLOW_POTIONS_IN_HEARTH = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " If true, potions can be used in the hearth to give all players in range the potion effect",
                         " ⌄ ")
                .define("Allow Potions in Hearth", true);

        BUILDER.pop();


        BUILDER.push("Soulspring Lamp");
            SOULSPRING_LAMP_FUELS = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────//v",
                         " Defines items that the Soulspring Lamp can use as fuel",
                         " └── Format: [[\"item_id\", amount], [\"item_id\", amount], [...], etc]",
                         " • item_id: The item's ID (i.e. \"cold_sweat:soul_sprout\").",
                         " • amount: The amount of fuel the item provides. Higher values mean the item burns longer",
                         " ⌄ ")
                .defineListAllowEmpty(Arrays.asList("Fuel Items"), () -> ListBuilder.<List<?>>begin(
                                    Arrays.asList("cold_sweat:soul_sprout", 4)
                        ).build(),
                        it ->
                        {
                            if (it instanceof List<?>)
                            {   List<?> list = ((List<?>) it);
                                return list.size() == 2 && list.get(0) instanceof String && (list.get(1) instanceof Number || list.get(1) instanceof String);
                            }
                            return false;
                        });

            SOULSPRING_LAMP_DIMENSIONS = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────//v",
                         " Defines the dimensions that the Soulspring Lamp can be used in",
                         " └── Format: [\"dimension_id\", \"dimension_id\", ...etc]",
                         " ⌄ ")
                .defineListAllowEmpty(Collections.singletonList("Valid Dimensions"), () -> ListBuilder.begin(
                                "minecraft:the_nether"
                        ).build(),
                        it -> it instanceof String);
        BUILDER.pop();

        /*
         Insulation
         */
        BUILDER.push("Insulation");
            INSULATION_ITEMS = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────//v",
                         " Defines the items that can be used for insulating armor in the Sewing Table",
                         " └── Format: [[\"item_id\", \"type\", amount, cells, *slots, *\"{nbt}\"], [...], etc]",
                         "     [* = optional]",
                         " • item_id: The item's ID (i.e. \"minecraft:iron_ingot\"), or a tag (i.e. \"#minecraft:wool\").",
                         " • type: The insulation type (i.e. \"cold\", \"heat\", \"neutral\", \"adaptive\"). Types from other mods need their namespace (i.e. \"mymod:frost\").",
                         " • amount: The amount of insulation in each cell. A full cell is 1.0.",
                         " • cells: The number of cells of insulation the item provides.",
                         " • *slots: The number of insulation slots the item occupies. Defaults to the number of cells.",
                         " • *nbt: Overrides for the insulation type's default NBT (i.e. \"{adaptation_speed:0.01}\").",
                         " Items with multiple insulation types, or item/entity requirements, can be defined with JSON.",
                         " The legacy format ([\"item_id\", cold, heat, ...]) is still supported.",
                         " ⌄ ")
                .defineListAllowEmpty(Arrays.asList("Insulation Ingredients"), () -> ListBuilder.<List<?>>begin(
                                Arrays.asList("minecraft:leather",          "neutral",  1,    1),
                                Arrays.asList("cold_sweat:chameleon_molt",  "adaptive", 1,    1),
                                Arrays.asList("cold_sweat:hoglin_hide",     "heat",     1,    1),
                                Arrays.asList("cold_sweat:goat_fur",        "cold",     1,    1),
                                Arrays.asList("#minecraft:wool",            "cold",     0.75, 1),
                                Arrays.asList("minecraft:rabbit_hide",      "heat",     0.75, 1))
                            .build(),
                        ItemSettingsConfig::isValidInsulator);

            INSULATING_ARMOR = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────//v",
                         " Defines the items that provide insulation when worn",
                         " ** See Insulation Ingredients for formatting.",
                         " The armor's built-in insulation occupies its insulation slots, leaving fewer for sewn insulation.",
                         " Set slots to 0 for it to occupy none (i.e. [\"minecraft:leather_helmet\", \"neutral\", 1, 5, 0]).",
                         " ⌄ ")
                .defineListAllowEmpty(Arrays.asList("Insulating Armor"), () -> ListBuilder.<List<?>>begin(
                                Arrays.asList("minecraft:leather_helmet",        "neutral",  1, 5),
                                Arrays.asList("minecraft:leather_chestplate",    "neutral",  1, 7),
                                Arrays.asList("minecraft:leather_leggings",      "neutral",  1, 6),
                                Arrays.asList("minecraft:leather_boots",         "neutral",  1, 5),

                                Arrays.asList("cold_sweat:hoglin_helmet",        "heat",     1, 5),
                                Arrays.asList("cold_sweat:hoglin_chestplate",    "heat",     1, 7),
                                Arrays.asList("cold_sweat:hoglin_leggings",      "heat",     1, 6),
                                Arrays.asList("cold_sweat:hoglin_boots",         "heat",     1, 5),

                                Arrays.asList("cold_sweat:goat_fur_helmet",      "cold",     1, 5),
                                Arrays.asList("cold_sweat:goat_fur_chestplate",  "cold",     1, 7),
                                Arrays.asList("cold_sweat:goat_fur_leggings",    "cold",     1, 6),
                                Arrays.asList("cold_sweat:goat_fur_boots",       "cold",     1, 5),

                                Arrays.asList("cold_sweat:chameleon_helmet",     "adaptive", 1, 5),
                                Arrays.asList("cold_sweat:chameleon_chestplate", "adaptive", 1, 7),
                                Arrays.asList("cold_sweat:chameleon_leggings",   "adaptive", 1, 6),
                                Arrays.asList("cold_sweat:chameleon_boots",      "adaptive", 1, 5))
                            .addIf(CompatManager.isToughAsNailsLoaded(),
                                () -> Arrays.asList("toughasnails:leaf_helmet",      "heat", 0.5,  5),
                                () -> Arrays.asList("toughasnails:leaf_chestplate",  "heat", 0.5,  7),
                                () -> Arrays.asList("toughasnails:leaf_leggings",    "heat", 0.5,  6),
                                () -> Arrays.asList("toughasnails:leaf_boots",       "heat", 0.5,  5),
                                () -> Arrays.asList("toughasnails:wool_helmet",      "cold", 0.75, 5),
                                () -> Arrays.asList("toughasnails:wool_chestplate",  "cold", 0.75, 7),
                                () -> Arrays.asList("toughasnails:wool_leggings",    "cold", 0.75, 6),
                                () -> Arrays.asList("toughasnails:wool_boots",       "cold", 0.75, 5))
                            .build(),
                        ItemSettingsConfig::isValidInsulator);

            if (CompatManager.isCuriosLoaded())
            {
                INSULATING_CURIOS = BUILDER
                        .comment("─────────────────────────────────────────────────────────────────────────//v",
                                 " Defines the items that provide insulation when worn in a curio slot",
                                 " See Insulation Ingredients for formatting. Curios don't occupy insulation slots, so the slots value is ignored.",
                                 " ⌄ ")
                        .defineListAllowEmpty(Arrays.asList("Insulating Curios"), () -> Arrays.asList(
                                // Nothing defined
                            ),
                            ItemSettingsConfig::isValidInsulator);
            }
            else INSULATING_CURIOS = null;

            INSULATION_SLOTS = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " Defines how many insulation slots armor pieces have",
                         " There are 4 modes for this setting:",
                         " ┌ Static: Each armor slot (head, body, legs, feet) has a fixed number of insulation slots",
                         " └─── Format: [head, body, legs, feet]",
                         "      • head/body/legs/feet: The number of insulation slots for that armor slot",
                         " ┌ Linear: Number of slots increases steadily with protection",
                         " ├ Exponential: Number of slots increases rapidly with protection",
                         " ├ Logarithmic: Number of slots increases with protection, with diminishing returns",
                         " └─── Format: [multiplier, max-slots]",
                         "      • multiplier: Multiplied by the armor's protection value to get the number of insulation slots",
                         "      • max-slots: The maximum number of insulation slots an armor piece can have",
                         " ⌄ ")
                .defineList("Insulation Slots", Arrays.asList("static", 4, 6, 5, 4),
                        it -> it instanceof Number || it instanceof String);

            INSULATION_SLOT_OVERRIDES = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────//v",
                         " Allows for overriding the number of insulation slots for specific items",
                         " └── Format: [[\"item_id\", slotCount, *\"{nbt}\"], [\"item_id\", slotCount, *\"{nbt}\"], [...], etc]",
                         " • item_id: The item's ID (i.e. \"minecraft:iron_helmet\").",
                         " • slot_count: The number of insulation slots the item should have.",
                         " • *nbt: If set, the item will only have the specified number of insulation slots if it has the specified NBT tag.",
                         " ⌄ ")
                .defineListAllowEmpty(Arrays.asList("Insulation Slot Overrides"), () -> Arrays.asList(
                ),
                it -> it instanceof List<?> && ((List<?>) it).size() == 2
                        && ((List<?>) it).get(0) instanceof String
                        && ((List<?>) it).get(1) instanceof Number
                        && (((List<?>) it).size() < 3 || ((List<?>) it).get(2) instanceof String));

            INSULATION_BLACKLIST = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────//v",
                         " Defines wearable items that cannot be insulated",
                         " └── Format: [\"item_id\", \"item_id\", ...etc]",
                         " ⌄ ")
                .defineListAllowEmpty(Collections.singletonList("Insulation Blacklist"), () -> Arrays.asList(
                ),
                it -> it instanceof String);

        BUILDER.pop();

        /*
         Consumables
         */
        BUILDER.push("Consumables");

            FOOD_TEMPERATURES = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────//v",
                         " Defines items that affect the player's temperature when consumed",
                         " ├── Format: [[\"item_id\", amount, *\"{nbt}\", *duration, *stack_limit], [...], etc]",
                         " └── [* = optional]",
                         " • item_id: The item's ID (i.e. \"minecraft:apple\").",
                         " • amount: The amount to change the player's temperature by. Negative values are cold, positive values are hot",
                         " • *nbt: If set, the item will only affect the player's temperature if it has the specified NBT tag.",
                         " • *duration: If set, the player's temperature will remain increased/decreased for this amount of time (in ticks).",
                         " • *stack_limit: If set, consuming multiple of the same item will apply stacking effects up to this limit.",
                         " ⌄ ")
                .defineListAllowEmpty(Arrays.asList("Temperature-Affecting Foods"), () -> Arrays.asList(
                        Arrays.asList("cold_sweat:soul_sprout", -20, "{}", 1200),
                        Arrays.asList("cold_sweat:filled_waterskin", "{item:Temperature}")
                ),
                it ->
                {
                    if (it instanceof List<?>)
                    {
                        List<?> list = ((List<?>) it);
                        return list.size() >= 2
                            && list.get(0) instanceof String
                            && (list.get(1) instanceof Number || list.get(1) instanceof String)
                            && (list.size() < 3 || list.get(2) instanceof String)
                            && (list.size() < 4 || list.get(3) instanceof Number || list.get(3) instanceof String)
                        && (list.size() < 5 || list.get(4) instanceof Number || list.get(4) instanceof String);
                    }
                    return false;
                });
        WATERSKIN_CONSUME_STRENGTH = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " Defines how much a waterskin will change the player's body temperature when used",
                         " ⌄ ")
                .defineInRange("Waterskin Strength", 50, 0, Integer.MAX_VALUE);

            WATERSKIN_HOTBAR_STRENGTH = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " A multiplier for how effective a waterskin's over-time effect is, when held in the player's hotbar",
                         " ⌄ ")
                .defineInRange("Waterskin Hotbar Strength", 1.0, 0, Double.POSITIVE_INFINITY);

            WATERSKIN_NEUTRALIZE_SPEED = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " A multiplier for how quickly a waterskin will return to its neutral temperature when being used in the hotbar",
                         " ⌄ ")
                .defineInRange("Waterskin Neutralize Speed", 1.0, 0, Double.POSITIVE_INFINITY);

            WATERSKIN_USES = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " Defines how many times a waterskin can be used before becoming empty",
                         " ⌄ ")
                .defineInRange("Waterskin Uses", 1, 1, Integer.MAX_VALUE);

            SOULSPRING_LAMP_STRENGTH = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " Determines the strength of the Soulspring Lamp's effect before it is overwhelmed",
                         " A value of 1 means it will never be overwhelmed",
                         " ⌄ ")
                .defineInRange("Soulspring Lamp Strength", 0.6, 0, 1);

            DRYING_ITEMS = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────//v",
                         " Defines items that can be used to dry the player",
                         " └── Format: [[\"item_id\", \"turns_into\"], [...], etc]",
                         " • item_id: The item's ID (i.e. \"minecraft:sponge\").",
                         " • turns_into: The item to be turned into when the item is used (i.e. \"minecraft:wet_sponge\").",
                         " ⌄ ")
                .defineListAllowEmpty(Arrays.asList("Drying Items"), () -> Arrays.asList(
                        Arrays.asList("minecraft:sponge", "minecraft:wet_sponge")
                ),
                it -> it instanceof List<?>
                && ((List<?>) it).size() == 2
                && ((List<?>) it).get(0) instanceof String
                && ((List<?>) it).get(1) instanceof String);

        BUILDER.pop();

        /*
         Misc
         */
        BUILDER.push("Misc");

            ITEM_TEMPERATURES = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────//v",
                         " Defines items that affect the player's temperature when in the inventory",
                         " ├── Format: [[\"item_id\", temperature, \"slotRange\", \"trait\", *\"{nbt}\", *maxEffect, *hide_if_unmet], [...], etc]",
                         " └── [* = optional]",
                         " • item_id: The item's ID (i.e. \"minecraft:lava_bucket\").",
                         " • temperature: The temperature change the item will apply to the entity. For core temperature, this is applied every tick",
                         " • slot_range: Either \"inventory\", \"hotbar\", or \"hand\". Defines what slots the item must be in to apply to the entity (inventory includes hotbar)",
                         " • trait: The temperature trait to apply the effect to. Typical values are \"core\" for body temperature or \"world\" for ambient temperature. More on the mod documentation page.",
                         " • *nbt: The NBT data the item must have to apply to the entity.",
                         " • *max_effect: The maximum temperature effect the item can apply to the entity.",
                         "   (Based on the given trait. Represents the minimum temp if the item temp is negative)",
                         " • *hide_if_unmet: Only show the tooltip if the NBT check passes. Default to false.",
                         " ⌄ ")
                .defineListAllowEmpty(Arrays.asList("Item Temperatures"), () -> Arrays.asList(
                        Arrays.asList("cold_sweat:filled_waterskin",  0.025, "hand,hotbar", "core", "{'Temperature':'0.1:'}", 999, true),
                        Arrays.asList("cold_sweat:filled_waterskin", -0.025, "hand,hotbar", "core", "{'Temperature':':-0.1'}", 999, true)
                ),
                it ->
                {

                    if (!(it instanceof List<?>)) return false;
                    List<?> list = ((List<?>) it);

                    return list.get(0) instanceof String
                        && (list.get(1) instanceof Number || list.get(1) instanceof String)
                        && list.get(2) instanceof String
                        && list.get(3) instanceof String
                        && (list.size() < 5 || list.get(4) instanceof String)
                        && (list.size() < 6 || list.get(5) instanceof Number || list.get(5) instanceof String)
                        && (list.size() < 7 || list.get(6) instanceof Boolean || list.get(6) instanceof String);
                });

        BUILDER.pop();

        BUILDER.push("Item Functions");
        FIRE_RESISTANCE_BLOCKS_OVERHEATING = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " Allow fire resistance to block overheating damage",
                         " ⌄ ")
                .define("Fire Resistance Immunity", defaultDiff.getOrDefault(ConfigSettings.FIRE_RESISTANCE_ENABLED, true));

        ICE_RESISTANCE_BLOCKS_FREEZING = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " Allow ice resistance to block freezing damage",
                         " ⌄ ")
                .define("Ice Resistance Immunity", defaultDiff.getOrDefault(ConfigSettings.ICE_RESISTANCE_ENABLED, true));

        REQUIRE_THERMOMETER = BUILDER
                .comment("─────────────────────────────────────────────────────────────────────────",
                         " Whether a thermometer is required to see exact world and body temperature",
                         " ⌄ ")
                .define("Require Thermometer", defaultDiff.getOrDefault(ConfigSettings.REQUIRE_THERMOMETER, true));
        BUILDER.pop();

        SPEC = BUILDER.build();
    }

    public static void setup()
    {
        Path configPath = FMLPaths.CONFIGDIR.get();
        Path csConfigPath = Paths.get(configPath.toAbsolutePath().toString(), "coldsweat");

        // Create the config folder
        try
        {   Files.createDirectory(csConfigPath);
        }
        catch (Exception ignored) {}

        ModLoadingContext.get().registerConfig(net.minecraftforge.fml.config.ModConfig.Type.COMMON, SPEC, "coldsweat/item.toml");
    }

    public static void save()
    {   SPEC.save();
    }

    private static boolean isValidInsulator(Object entry)
    {
        if (!(entry instanceof List) || ((List<?>) entry).size() < 3 || !(((List<?>) entry).get(0) instanceof String))
        {   return false;
        }
        List<?> list = (List<?>) entry;
        // Current format: ["item_id", "type", amount, cells, *slots, *"{nbt}"]
        if (list.get(1) instanceof String)
        {
            return list.size() >= 4 && list.size() <= 6
                && list.get(2) instanceof Number
                && list.get(3) instanceof Number
                && (list.size() < 5 || list.get(4) instanceof Number)
                && (list.size() < 6 || list.get(5) instanceof String);
        }
        // Legacy format: ["item_id", cold, heat, *"static"/"adaptive", *"{nbt}", *fillSlots]
        return (list.get(1) instanceof Number || list.get(1) instanceof List<?>)
            && (list.get(2) instanceof Number || list.get(2) instanceof List<?>)
            && (list.size() < 4 || list.get(3) instanceof String)
            && (list.size() < 5 || list.get(4) instanceof String)
            && (list.size() < 6 || list.get(5) instanceof Boolean);
    }
}
