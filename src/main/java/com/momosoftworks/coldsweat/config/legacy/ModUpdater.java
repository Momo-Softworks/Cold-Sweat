package com.momosoftworks.coldsweat.config.legacy;

import com.google.common.collect.ImmutableMap;
import com.google.common.io.Files;
import com.mojang.datafixers.util.Pair;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.ConfiguredInsulation;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.common.capability.handler.EntityTempManager;
import com.momosoftworks.coldsweat.compat.CompatManager;
import com.momosoftworks.coldsweat.config.ConfigLoadingHandler;
import com.momosoftworks.coldsweat.config.enums.GraceMode;
import com.momosoftworks.coldsweat.config.spec.ItemSettingsConfig;
import com.momosoftworks.coldsweat.config.spec.MainSettingsConfig;
import com.momosoftworks.coldsweat.config.spec.WorldSettingsConfig;
import com.momosoftworks.coldsweat.data.codec.util.TomlOps;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.ResourceLocation;
import com.momosoftworks.coldsweat.util.serialization.MapBuilder;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.attributes.ModifiableAttributeInstance;
import net.minecraftforge.common.ForgeConfigSpec;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import net.minecraftforge.fml.loading.FMLPaths;

import javax.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class ModUpdater
{
    private static final Map<String, String> RENAMED_ITEMS = ImmutableMap.<String, String>builder()
            .put("goat_fur_cap", "goat_fur_helmet")
            .put("goat_fur_parka", "goat_fur_chestplate")
            .put("goat_fur_pants", "goat_fur_leggings")
            .put("hoglin_headpiece", "hoglin_helmet")
            .put("hoglin_tunic", "hoglin_chestplate")
            .put("hoglin_trousers", "hoglin_leggings")
            .put("hoglin_hooves", "hoglin_boots")
            .put("chameleon_scale_helmet", "chameleon_helmet")
            .put("chameleon_scale_chestplate", "chameleon_chestplate")
            .put("chameleon_scale_leggings", "chameleon_leggings")
            .put("chameleon_scale_boots", "chameleon_boots")
            .build();

    public static void updateEntity(LivingEntity entity)
    {
        String entityVersion = entity.getPersistentData().getString("cs:version");
        entity.getPersistentData().putString("cs:version", ColdSweat.getVersion());

        // Reset attributes using the old NaN default
        for (ModifiableAttributeInstance attribute : EntityTempManager.getAllTemperatureAttributes(entity))
        {
            if (Double.isNaN(attribute.getBaseValue()))
            {   attribute.setBaseValue(attribute.getAttribute().getDefaultValue());
            }
        }
    }

    public static void updateConfigs()
    {
        // Do not run if auto-update is disabled
        if (!MainSettingsConfig.AUTO_UPDATE.get()) return;

        String version = ColdSweat.getVersion();

        String configVersion = MainSettingsConfig.VERSION.get();

        if (isBehind(configVersion, "2.3-b05b"))
        {
            ColdSweat.LOGGER.error("Cancelling config auto-updater. Version {} is older than minimum supported version: 2.3-b05b", configVersion);
            return;
        }

        /*
         2.4-b02a
         */
        if (isBehind(configVersion, "2.4-b02a"))
        {
            // Update old insulation items
            List<? extends List> itemInsulations = new ArrayList<>(ItemSettingsConfig.INSULATION_ITEMS.get());
            for (List entry : itemInsulations)
            {
                if (!entry.contains("adaptive")) CSMath.setOrAppend(entry, 3, "static");
                CSMath.setOrAppend(entry, 4, "");
                CSMath.setOrAppend(entry, 5, true);
            }
            ItemSettingsConfig.INSULATION_ITEMS.set((List) itemInsulations);

            // Chameleon armor
            addConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, Arrays.asList("cold_sweat:chameleon_helmet", 8, 0.0085, "adaptive", "", true));
            addConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, Arrays.asList("cold_sweat:chameleon_chestplate", 12, 0.0085, "adaptive", "", true));
            addConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, Arrays.asList("cold_sweat:chameleon_leggings", 10, 0.0085, "adaptive", "", true));
            addConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, Arrays.asList("cold_sweat:chameleon_boots", 8, 0.0085, "adaptive", "", true));

            addConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, Arrays.asList("cold_sweat:chameleon_helmet", 8, 0.0085, "adaptive"));
            addConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, Arrays.asList("cold_sweat:chameleon_chestplate", 12, 0.0085, "adaptive"));
            addConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, Arrays.asList("cold_sweat:chameleon_leggings", 10, 0.0085, "adaptive"));
            addConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, Arrays.asList("cold_sweat:chameleon_boots", 8, 0.0085, "adaptive"));

            // Remove hearth bottom as a whitelisted block
            List whitelist = new ArrayList<>(WorldSettingsConfig.SOURCE_SPREAD_WHITELIST.get());
            whitelist.remove("cold_sweat:hearth_bottom");
            WorldSettingsConfig.SOURCE_SPREAD_WHITELIST.set(whitelist);

            // Add modded dimension temperature offsets
            if (CompatManager.isTwilightForestLoaded())
            {   addConfigSetting(WorldSettingsConfig.DIMENSION_TEMP_OFFSETS, Arrays.asList("twilightforest:twilight_forest_type", 0.2));
            }
            if (CompatManager.isAetherLoaded())
            {   addConfigSetting(WorldSettingsConfig.DIMENSION_TEMP_OFFSETS, Arrays.asList("aether:the_aether", 0.7));
            }
        }

        /*
         2.4-b02b
         */
        if (isBehind(configVersion, "2.4-b02b"))
        {
            addConfigSetting(WorldSettingsConfig.BLOCK_TEMPERATURES, Arrays.asList("minecraft:lava", 0.25, 7, "mc", 4, "", "", 21.5));
        }

        /*
         2.4-b02c
         */
        if (isBehind(configVersion, "2.4-b02c"))
        {
            removeConfigSetting(WorldSettingsConfig.BLOCK_TEMPERATURES, "minecraft:lava");
            addConfigSetting(WorldSettingsConfig.BLOCK_TEMPERATURES, Arrays.asList("minecraft:lava", 0.25, 7, "mc", 4, "", "", 21.5, true));
        }

        /*
         2.4-b03a
         */
        if (isBehind(configVersion, "2.4-b03a"))
        {
            removeConfigSetting(WorldSettingsConfig.BLOCK_TEMPERATURES, "cold_sweat:soul_stalk");
        }

        /*
         2.4-b04a
         */
        if (isBehind(configVersion, "2.4-b04a"))
        {
            removeConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, "minecraft:leather_helmet");
            removeConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, "minecraft:leather_chestplate");
            removeConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, "minecraft:leather_leggings");
            removeConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, "minecraft:leather_boots");

            removeConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, "cold_sweat:hoglin_helmet");
            removeConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, "cold_sweat:hoglin_chestplate");
            removeConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, "cold_sweat:hoglin_leggings");
            removeConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, "cold_sweat:hoglin_boots");

            removeConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, "cold_sweat:goat_fur_helmet");
            removeConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, "cold_sweat:goat_fur_chestplate");
            removeConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, "cold_sweat:goat_fur_leggings");
            removeConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, "cold_sweat:goat_fur_boots");

            removeConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, "cold_sweat:chameleon_helmet");
            removeConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, "cold_sweat:chameleon_chestplate");
            removeConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, "cold_sweat:chameleon_leggings");
            removeConfigSetting(ItemSettingsConfig.INSULATION_ITEMS, "cold_sweat:chameleon_boots");

            replaceConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, "minecraft:leather_helmet", list ->
            {   list.clear();
                list.addAll(Arrays.asList("minecraft:leather_helmet",      5,  5));
            });
            replaceConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, "minecraft:leather_chestplate", list ->
            {   list.clear();
                list.addAll(Arrays.asList("minecraft:leather_chestplate", 7,  7));
            });
            replaceConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, "minecraft:leather_leggings", list ->
            {   list.clear();
                list.addAll(Arrays.asList("minecraft:leather_leggings",    6,  6));
            });
            replaceConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, "minecraft:leather_boots", list ->
            {   list.clear();
                list.addAll(Arrays.asList("minecraft:leather_boots",      5,  5));
            });

            replaceConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, "cold_sweat:hoglin_helmet", list ->
            {   list.clear();
                list.addAll(Arrays.asList("cold_sweat:hoglin_helmet",  0, 10));
            });
            replaceConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, "cold_sweat:hoglin_chestplate", list ->
            {   list.clear();
                list.addAll(Arrays.asList("cold_sweat:hoglin_chestplate",      0, 14));
            });
            replaceConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, "cold_sweat:hoglin_leggings", list ->
            {   list.clear();
                list.addAll(Arrays.asList("cold_sweat:hoglin_leggings",   0, 12));
            });
            replaceConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, "cold_sweat:hoglin_boots", list ->
            {   list.clear();
                list.addAll(Arrays.asList("cold_sweat:hoglin_boots",     0, 10));
            });

            replaceConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, "cold_sweat:goat_fur_helmet", list ->
            {   list.clear();
                list.addAll(Arrays.asList("cold_sweat:goat_fur_helmet",      10, 0));
            });
            replaceConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, "cold_sweat:goat_fur_chestplate", list ->
            {   list.clear();
                list.addAll(Arrays.asList("cold_sweat:goat_fur_chestplate",    14, 0));
            });
            replaceConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, "cold_sweat:goat_fur_leggings", list ->
            {   list.clear();
                list.addAll(Arrays.asList("cold_sweat:goat_fur_leggings",    12, 0));
            });
            replaceConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, "cold_sweat:goat_fur_boots", list ->
            {   list.clear();
                list.addAll(Arrays.asList("cold_sweat:goat_fur_boots",    10, 0));
            });

            replaceConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, "cold_sweat:chameleon_helmet", list ->
            {   list.clear();
                list.addAll(Arrays.asList("cold_sweat:chameleon_helmet", 10, 0.0085, "adaptive"));
            });
            replaceConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, "cold_sweat:chameleon_chestplate", list ->
            {   list.clear();
                list.addAll(Arrays.asList("cold_sweat:chameleon_chestplate", 14, 0.0085, "adaptive"));
            });
            replaceConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, "cold_sweat:chameleon_leggings", list ->
            {   list.clear();
                list.addAll(Arrays.asList("cold_sweat:chameleon_leggings", 12, 0.0085, "adaptive"));
            });
            replaceConfigSetting(ItemSettingsConfig.INSULATING_ARMOR, "cold_sweat:chameleon_boots", list ->
            {   list.clear();
                list.addAll(Arrays.asList("cold_sweat:chameleon_boots", 10, 0.0085, "adaptive"));
            });
        }

        /*
         2.4-b05a
         */
        if (isBehind(configVersion, "2.4-b05a"))
        {
            addConfigSetting(ItemSettingsConfig.BOILER_FUELS, Arrays.asList("minecraft:dried_kelp_block", 92));
            addConfigSetting(ItemSettingsConfig.HEARTH_FUELS, Arrays.asList("minecraft:dried_kelp_block", 92));
        }

        /*
         2.4-b05b
         */
        if (isBehind(configVersion, "2.4-b05b"))
        {
            replaceConfigSetting(WorldSettingsConfig.BLOCK_TEMPERATURES, "minecraft:fire", list ->
            {   list.set(0, "#minecraft:fire");
            });
            replaceConfigSetting(WorldSettingsConfig.BLOCK_TEMPERATURES, "#minecraft:campfires,!#forge:soul_campfires", list ->
            {   list.set(0, "#minecraft:campfires");
            });
        }

        /*
         2.4-b06c
         */
        if (isBehind(configVersion, "2.4-b06c"))
        {
            replaceConfigSetting(ItemSettingsConfig.HEARTH_FUELS, "#minecraft:coals", list -> list.set(1, 55));
            replaceConfigSetting(ItemSettingsConfig.HEARTH_FUELS, "#minecraft:logs_that_burn", list -> list.set(1, 40));
            replaceConfigSetting(ItemSettingsConfig.HEARTH_FUELS, "minecraft:dried_kelp_block", list -> list.set(1, 40));
            replaceConfigSetting(ItemSettingsConfig.HEARTH_FUELS, "minecraft:coal_block", list -> list.set(1, 500));
            replaceConfigSetting(ItemSettingsConfig.HEARTH_FUELS, "minecraft:snow_block", list -> list.set(1, -40));

            replaceConfigSetting(ItemSettingsConfig.BOILER_FUELS, "#minecraft:coals", list -> list.set(1, 55));
            replaceConfigSetting(ItemSettingsConfig.BOILER_FUELS, "#minecraft:logs_that_burn", list -> list.set(1, 40));
            replaceConfigSetting(ItemSettingsConfig.BOILER_FUELS, "minecraft:dried_kelp_block", list -> list.set(1, 40));
            replaceConfigSetting(ItemSettingsConfig.BOILER_FUELS, "minecraft:coal_block", list -> list.set(1, 500));

            replaceConfigSetting(ItemSettingsConfig.ICEBOX_FUELS, "minecraft:snow_block", list -> list.set(1, 40));

            addConfigSetting(WorldSettingsConfig.BLOCK_TEMPERATURES, Arrays.asList("create:blaze_burner", 5,  3, "f", 30, "blaze=smouldering", "", 400));
            addConfigSetting(WorldSettingsConfig.BLOCK_TEMPERATURES, Arrays.asList("create:blaze_burner", 10, 4, "f", 30, "blaze=fading", "", 400));
            addConfigSetting(WorldSettingsConfig.BLOCK_TEMPERATURES, Arrays.asList("create:blaze_burner", 15, 5, "f", 45, "blaze=kindled", "", 400));
            addConfigSetting(WorldSettingsConfig.BLOCK_TEMPERATURES, Arrays.asList("create:blaze_burner", 20, 6, "f", 60, "blaze=seething", "", 400));

            addConfigSetting(WorldSettingsConfig.BIOME_TEMPERATURES, Arrays.asList("minecraft:plains", 59, 82, "F"));
            replaceConfigSetting(WorldSettingsConfig.BIOME_TEMPERATURES, "minecraft:river", list ->
            {   list.set(1, 59);
                list.set(2, 82);
            });
        }

        /*
         2.4.1
         */
        if (isBehind(configVersion, "2.4.1"))
        {
            addConfigSetting(ItemSettingsConfig.ITEM_TEMPERATURES, Arrays.asList("cold_sweat:filled_waterskin",  0.025, "hand,hotbar", "core", "{'Temperature':'0.1:'}", 999, true));
            addConfigSetting(ItemSettingsConfig.ITEM_TEMPERATURES, Arrays.asList("cold_sweat:filled_waterskin", -0.025, "hand,hotbar", "core", "{'Temperature':':-0.1'}", 999, true));
            addConfigSetting(ItemSettingsConfig.FOOD_TEMPERATURES, Arrays.asList("cold_sweat:filled_waterskin", "{item:Temperature}"));
        }

        /*
         2.4.4
         */
        if (isBehind(configVersion, "2.4.4"))
        {
            // New absolute water temperatures for default biome entries
            Map<String, Pair<Double, Temperature.Units>> defaultWaterTemps = MapBuilder
                .start("minecraft:badlands", Pair.of(90d, Temperature.Units.F))
                .put("minecraft:eroded_badlands", Pair.of(90d, Temperature.Units.F))
                .put("minecraft:wooded_badlands", Pair.of(90d, Temperature.Units.F))
                .put("minecraft:swamp", Pair.of(78d, Temperature.Units.F))
                .put("minecraft:warm_ocean", Pair.of(82d, Temperature.Units.F))
                .put("biomesoplenty:marsh", Pair.of(78d, Temperature.Units.F))
                .put("biomesoplenty:wetland", Pair.of(74d, Temperature.Units.F))
                .put("biomesoplenty:hot_springs", Pair.of(85d, Temperature.Units.F))
                .put("biomeswevegone:bayou", Pair.of(67d, Temperature.Units.F))
                .put("biomeswevegone:maple_taiga", Pair.of(5d,  Temperature.Units.C))
                .put("biomeswevegone:red_rock_valley", Pair.of(90d, Temperature.Units.F))
                .put("biomeswevegone:rugged_badlands", Pair.of(90d, Temperature.Units.F))
                .put("biomeswevegone:white_mangrove_marshes", Pair.of(78d, Temperature.Units.F))
                .put("atmospheric:rocky_dunes", Pair.of(75d, Temperature.Units.F))
                .put("environmental:marsh", Pair.of(78d, Temperature.Units.F))
                .put("wythers:bayou", Pair.of(14d, Temperature.Units.C))
                .put("wythers:berry_bog", Pair.of(12d, Temperature.Units.C))
                .build();

            // Convert biome water temperatures from offsets to absolute values
            List<List<?>> biomeTemps = new ArrayList<>(WorldSettingsConfig.BIOME_TEMPERATURES.get());
            for (int i = 0; i < biomeTemps.size(); i++)
            {
                List<?> entry = biomeTemps.get(i);
                if (entry.size() < 5 || !(entry.get(1) instanceof Number) || !(entry.get(2) instanceof Number)
                || !(entry.get(3) instanceof String) || !(entry.get(4) instanceof Number))
                {   continue;
                }
                Number low = (Number) entry.get(1);
                Number high = (Number) entry.get(2);
                String unitsId = (String) entry.get(3);
                Number waterOffset = (Number) entry.get(4);
                Temperature.Units units = Temperature.Units.fromID(unitsId);

                List<Object> newEntry = new ArrayList<>(entry);
                // Use the new default value if this is a default biome entry
                Pair<Double, Temperature.Units> defaultWaterTemp = defaultWaterTemps.get(entry.get(0));
                if (defaultWaterTemp != null)
                {
                    newEntry.set(4, Temperature.convert(defaultWaterTemp.getFirst(), defaultWaterTemp.getSecond(), units, true));
                    biomeTemps.set(i, newEntry);
                    continue;
                }
                double lowF = Temperature.convert(low.doubleValue(), units, Temperature.Units.F, true);
                double highF = Temperature.convert(high.doubleValue(), units, Temperature.Units.F, true);
                double offsetF = Temperature.convert(waterOffset.doubleValue(), units, Temperature.Units.F, false);
                double avgF = (lowF + highF) / 2;

                double waterTempF = offsetF > 0
                                    ? 55 + avgF / 4 + offsetF
                                    : 20 + avgF * 0.75 + offsetF;

                double converted = Math.round(Temperature.convert(waterTempF, Temperature.Units.F, units, true));
                newEntry.set(4, converted);
                biomeTemps.set(i, newEntry);
            }
            WorldSettingsConfig.BIOME_TEMPERATURES.set(biomeTemps);
        }

        /*
         2.5-b01a
         */
        if (isBehind(configVersion, "2.5-b01a"))
        {
            convertLegacyInsulators(ItemSettingsConfig.INSULATION_ITEMS, Insulation.Slot.ITEM);
            convertLegacyInsulators(ItemSettingsConfig.INSULATING_ARMOR, Insulation.Slot.ARMOR);
            if (ItemSettingsConfig.INSULATING_CURIOS != null)
            {   convertLegacyInsulators(ItemSettingsConfig.INSULATING_CURIOS, Insulation.Slot.CURIO);
            }
            // Furnaces used to be hardcoded
            addConfigSetting(WorldSettingsConfig.BLOCK_TEMPERATURES, Arrays.asList("#forge:furnaces", 15, 7, "f", 36, "lit=true", "", 212));
        }

        // Update config version
        MainSettingsConfig.VERSION.set(version);

        MainSettingsConfig.save();
        ItemSettingsConfig.save();
        WorldSettingsConfig.save();
    }

    // Default adaptation speed of the old adaptive insulation, matching the adaptive type's default
    private static final double LEGACY_ADAPTATION_SPEED = 0.0085;

    private static void convertLegacyInsulators(ForgeConfigSpec.ConfigValue<List<? extends List<?>>> config, Insulation.Slot slot)
    {
        List<List<?>> entries = new ArrayList<>();
        for (List<?> entry : config.get())
        {
            List<List<?>> converted = entry.size() >= 3 && !(entry.get(1) instanceof String)
                                      ? convertLegacyInsulator(entry, slot)
                                      : null;
            if (converted != null) entries.addAll(converted);
            else entries.add(entry);
        }
        config.set(entries);
    }

    // Returns null if the entry can't be expressed in the current format
    @Nullable
    private static List<List<?>> convertLegacyInsulator(List<?> entry, Insulation.Slot slot)
    {
        LegacyInsulation.Toml legacy = ConfigHelper.parseToml(entry, LegacyInsulation.Toml.CODEC, "legacy insulator").orElse(null);
        if (legacy == null) return null;
        if (!legacy.nbt().isEmpty())
        {   ColdSweat.LOGGER.warn("Couldn't convert legacy insulator {}: item NBT requirements can only be defined with JSON", entry);
            return null;
        }
        List<ConfiguredInsulation> pieces = legacy.toInsulation();
        if (pieces.isEmpty())
        {   ColdSweat.LOGGER.warn("Couldn't convert legacy insulator {}: no valid insulation values", entry);
            return null;
        }
        // Group identical pieces so they become cells of one entry
        Map<ConfiguredInsulation, Integer> groups = new LinkedHashMap<>();
        pieces.forEach(piece -> groups.merge(piece, 1, Integer::sum));

        boolean fillSlots = legacy.fillSlots();
        if (!fillSlots && slot == Insulation.Slot.ITEM && groups.size() > 1)
        {   ColdSweat.LOGGER.warn("Couldn't convert legacy insulator {}: a sewable insulator with multiple insulation types must fill one slot per type", entry);
            return null;
        }

        List<List<?>> converted = new ArrayList<>();
        groups.forEach((piece, count) ->
        {
            // Amounts above 1 are spread evenly across multiple cells
            int cellsPerPiece = Math.max(1, (int) Math.ceil(Math.abs(piece.getAmount())));
            int cells = count * cellsPerPiece;
            ResourceLocation typeId = piece.getTypeId();
            CompoundNBT nbt = piece.getNBT().copy();
            if (nbt.getDouble("adaptation_speed") == LEGACY_ADAPTATION_SPEED)
            {   nbt.remove("adaptation_speed");
            }

            List<Object> newEntry = new ArrayList<>(Arrays.asList(entry.get(0),
                                                            typeId.getNamespace().equals(ColdSweat.MOD_ID) ? typeId.getPath() : typeId.toString(),
                                                            TomlOps.INSTANCE.createNumeric(piece.getAmount() / cellsPerPiece),
                                                            cells));
            if (!fillSlots)
            {   newEntry.add(slot == Insulation.Slot.ARMOR ? 0 : 1);
            }
            else if (!nbt.isEmpty())
            {   newEntry.add("");
            }
            if (!nbt.isEmpty())
            {   newEntry.add(nbt.toString());
            }
            converted.add(newEntry);
        });
        ColdSweat.LOGGER.info("Converted legacy insulator {} to {}", entry, converted);
        return converted;
    }

    /**
     * Handles settings that were renamed or changed type. Must run before the configs are registered.<br>
     * Ignores the auto-update setting, since the old values would be lost otherwise.
     */
    public static void updateConfigFormats()
    {
        try (RawConfig main = RawConfig.open(FMLPaths.CONFIGDIR.get().resolve("coldsweat/main.toml")))
        {
            if (main == null) return;
            Object version = main.get(Arrays.asList("Builtin", "Version"));
            String configVersion = version instanceof String ? (String) version : "0";

            if (compareVersions(configVersion, "2.5-b01a") < 0)
            {
                List<String> graceMode = Arrays.asList("Grace Period", "Grace Period Mode");
                main.move(Arrays.asList("Grace Period", "Grace Period Enabled"), graceMode);
                main.convert(graceMode, value -> value instanceof Boolean
                                                 ? ((Boolean) value ? GraceMode.JOIN_OR_RESPAWN : GraceMode.OFF).getSerializedName()
                                                 : value);
            }
            main.save();
        }
        catch (Exception e)
        {   ColdSweat.LOGGER.error("Failed to update config formats", e);
        }
    }

    /**
     * Updates the IDs of renamed items in the item config. Must run before the configs are registered.<br>
     * Missing mappings only cover saved worlds, so these have to be changed in the file.
     */
    public static void updateItemNames()
    {
        try (RawConfig items = RawConfig.open(FMLPaths.CONFIGDIR.get().resolve("coldsweat/item.toml")))
        {
            if (items == null) return;
            items.convertAll(ModUpdater::renameItems);
            items.save();
        }
        catch (Exception e)
        {   ColdSweat.LOGGER.error("Failed to update item names in config", e);
        }
    }

    private static Object renameItems(Object value)
    {
        if (value instanceof String)
        {
            String text = (String) value;
            for (Map.Entry<String, String> entry : RENAMED_ITEMS.entrySet())
            {   text = text.replaceAll("\\bcold_sweat:" + entry.getKey() + "\\b", "cold_sweat:" + entry.getValue());
            }
            return text;
        }
        if (value instanceof List)
        {
            List<?> list = (List<?>) value;
            List<Object> renamedList = new ArrayList<>();
            for (Object element : list)
            {
                Object renamed = renameItems(element);
                // Don't add a second entry if the new name is already configured
                if (renamed.equals(element) || list.stream().noneMatch(other -> getEntryKey(other).equals(getEntryKey(renamed))))
                {   renamedList.add(renamed);
                }
            }
            return renamedList;
        }
        return value;
    }

    private static Object getEntryKey(Object entry)
    {   return entry instanceof List && !((List<?>) entry).isEmpty() ? ((List<?>) entry).get(0) : entry;
    }

    public static void updateFileNames()
    {
        for (File file : ConfigLoadingHandler.findFilesRecursive(FMLPaths.CONFIGDIR.get().resolve("coldsweat").toFile()))
        {
            if (!file.isFile()) continue;
            switch (file.getName())
            {
                case "world_settings.toml"  : renameFile(file, "world.toml"); break;
                case "entity_settings.toml" : renameFile(file, "entity.toml"); break;
                case "item_settings.toml"   : renameFile(file, "item.toml"); break;
            }
        }
    }

    private static void renameFile(File file, String newName)
    {
        File newFile = file.toPath().resolveSibling(newName).toFile();
        try
        {   Files.move(file, newFile);
        }
        catch (Exception e)
        {   ColdSweat.LOGGER.error("Failed to rename file {} to {}", file, newFile, e);
        }
    }

    public static String getVersionString(ArtifactVersion version)
    {
        String ver = version.getMajorVersion() + "." + version.getMinorVersion();
        if (version.getIncrementalVersion() != 0)
        {   ver += "." + version.getIncrementalVersion();
        }
        if (version.getQualifier() != null && !version.getQualifier().isEmpty())
        {   ver += "-" + version.getQualifier();
        }
        return ver;
    }

    private static boolean isBehind(String version, String comparedTo)
    {
        boolean isBehind = compareVersions(version, comparedTo) < 0;
        if (isBehind)
        {   ColdSweat.LOGGER.info("Last launched version {} is less than {}. Updating config settings...", version, comparedTo);
        }
        return isBehind;
    }

    public static int compareVersions(String version, String comparedTo)
    {
        String[] v1Parts = version.split("\\.|\\-");
        String[] v2Parts = comparedTo.split("\\.|\\-");

        int i = 0;
        while (i < v1Parts.length && i < v2Parts.length)
        {
            if (v1Parts[i].matches("\\d+") && v2Parts[i].matches("\\d+"))
            {
                int num1 = Integer.parseInt(v1Parts[i]);
                int num2 = Integer.parseInt(v2Parts[i]);
                if (num1 != num2)
                {   return Integer.compare(num1, num2);
                }
            }
            else
            {
                // If one version is a full release and the other is a beta, the full release is greater
                if (!v1Parts[i].startsWith("b") && v2Parts[i].startsWith("b"))
                {   return 1;
                }
                else if (v1Parts[i].startsWith("b") && !v2Parts[i].startsWith("b"))
                {   return -1;
                }

                int result = comparePreReleaseVersions(v1Parts[i], v2Parts[i]);
                if (result != 0)
                {   return result;
                }
            }
            i++;
        }

        // If all parts are equal so far, but one version has more parts, it's greater
        // unless the shorter one is a full release and the longer one is a beta
        if (v1Parts.length != v2Parts.length)
        {
            if (i == v1Parts.length && i < v2Parts.length && v2Parts[i].startsWith("b"))
            {   return 1;
            }
            else if (i == v2Parts.length && i < v1Parts.length && v1Parts[i].startsWith("b"))
            {   return -1;
            }
        }

        return Integer.compare(v1Parts.length, v2Parts.length);
    }

    private static int comparePreReleaseVersions(String v1, String v2)
    {
        if (v1.startsWith("b") && v2.startsWith("b"))
        {   return compareWithSubVersions(v1.substring(1), v2.substring(1));
        }
        return v1.compareTo(v2);
    }

    private static int compareWithSubVersions(String v1, String v2)
    {
        String[] parts1 = v1.split("(?<=\\d)(?=\\D)|(?<=\\D)(?=\\d)");
        String[] parts2 = v2.split("(?<=\\d)(?=\\D)|(?<=\\D)(?=\\d)");

        int i = 0;
        while (i < parts1.length && i < parts2.length)
        {
            if (parts1[i].matches("\\d+") && parts2[i].matches("\\d+"))
            {
                int num1 = Integer.parseInt(parts1[i]);
                int num2 = Integer.parseInt(parts2[i]);
                if (num1 != num2)
                {   return Integer.compare(num1, num2);
                }
            }
            else
            {
                int result = parts1[i].compareTo(parts2[i]);
                if (result != 0)
                {   return result;
                }
            }
            i++;
        }

        return Integer.compare(parts1.length, parts2.length);
    }

    public static boolean replaceConfigSetting(ForgeConfigSpec.ConfigValue<List<? extends List<?>>> config, String key,
                                               Consumer<List<Object>> modifier)
    {
        List<List<?>> setting = new ArrayList<>(config.get());
        for (int i = 0; i < setting.size(); i++)
        {
            List<Object> element = new ArrayList<>(setting.get(i));
            if (!element.isEmpty() && element.get(0).equals(key))
            {
                try
                {
                    modifier.accept(element);
                    setting.set(i, element);
                    config.set(setting);
                    return true;
                }
                catch (Exception e)
                {   ColdSweat.LOGGER.error("Failed to update config setting {} for key '{}'", config.getPath(), key, e);
                    return false;
                }
            }
        }
        return false;
    }

    public static void addConfigSetting(ForgeConfigSpec.ConfigValue<List<? extends List<?>>> config, List<?> newSetting)
    {
        List<List<? extends Object>> setting = new ArrayList<>(config.get());
        if (setting.stream().noneMatch(entry -> !entry.isEmpty() && entry.get(0).equals(newSetting.get(0))))
        {
            config.clearCache();
            setting.add(newSetting);
            config.set(setting);
        }
    }

    public static void removeConfigSetting(ForgeConfigSpec.ConfigValue<List<? extends List<? extends Object>>> config, String key)
    {
        List<? extends List<? extends Object>> setting = new ArrayList<>(config.get());
        setting.removeIf(entry -> !entry.isEmpty() && entry.get(0).equals(key));
        config.set(setting);
    }
}
