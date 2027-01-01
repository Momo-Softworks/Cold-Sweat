package com.momosoftworks.coldsweat.client.gui.config.pages;

import com.google.common.collect.Multimap;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractConfigListPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.BiomeTempEditorPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigElementRenderer;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigSummary;
import com.momosoftworks.coldsweat.client.gui.config.editor.SummaryBuilder;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.codec.configuration.BiomeTempData;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.world.level.biome.Biome;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

public class ConfigPageBiomeTemps extends AbstractConfigListPage<BiomeTempData, Biome>
{
    private static final List<Function<BiomeTempData, Optional<Double>>> VALUES = List.of(BiomeTempData::min, BiomeTempData::waterTemp, BiomeTempData::freezingPoint);

    public ConfigPageBiomeTemps(Screen parentScreen)
    {   super(parentScreen, new TranslatableComponent("cold_sweat.config.page.biome_temps"), ModRegistries.BIOME_TEMP_DATA, ConfigElementRenderer.BIOME);
    }

    @Override
    protected ConfigSummary getSummary(BiomeTempData data)
    {
        if (data.isDisabled())
        {   return SummaryBuilder.start().value(new TranslatableComponent("cold_sweat.config.biome_temp.disabled.summary").withStyle(ChatFormatting.GRAY)).build();
        }
        return getTemps(data, data.units());
    }

    // Shows the temperatures in the player's preferred units
    @Override
    protected List<Component> getTooltip(BiomeTempData data)
    {
        Temperature.Units units = ConfigSettings.UNITS.get();
        if (data.isDisabled() || data.units() == units) return List.of();
        return getTemps(data, units).properties().stream().<Component>map(property -> new TextComponent("").withStyle(ChatFormatting.GRAY).append(property.text())).toList();
    }

    private static ConfigSummary getTemps(BiomeTempData data, Temperature.Units units)
    {
        String unitsName = units.getFormattedName().getString();
        Function<Double, String> formatter = temp -> formatTemp(temp, data.units(), units, !data.isOffset());
        return SummaryBuilder.start()
            .property("cold_sweat.config.biome_temp.temp.summary",
                      data.min().flatMap(min -> data.max().map(max -> new TranslatableComponent("cold_sweat.config.biome_temp.temp_range.summary", formatter.apply(min), formatter.apply(max), unitsName))))
            .property("cold_sweat.config.biome_temp.water_temp.summary", data.waterTemp().map(temp -> formatter.apply(temp) + " " + unitsName))
            .property("cold_sweat.config.biome_temp.freezing_point.summary", data.freezingPoint().map(temp -> formatter.apply(temp) + " " + unitsName))
            .build();
    }

    // Each of a biome's values comes from the first entry that has it
    @Override
    protected List<EntryOverride<BiomeTempData, Biome>> getOverrides(BiomeTempData loaded)
    {
        List<EntryOverride<BiomeTempData, Biome>> overrides = new ArrayList<>();
        Registry<Biome> biomes = this.getRegistry().elementRegistry();
        Multimap<Holder<Biome>, BiomeTempData> configs = (loaded.isOffset() ? ConfigSettings.BIOME_OFFSETS : ConfigSettings.BIOME_TEMPS).get(RegistryHelper.getRegistryAccess());
        // Disabled entries only replace the temperature
        List<Function<BiomeTempData, Optional<Double>>> values = loaded.isDisabled() ? List.of(BiomeTempData::min)
                                                               : VALUES.stream().filter(value -> value.apply(loaded).isPresent()).toList();
        for (Biome biome : new LinkedHashSet<>(RegistryHelper.mapRegistryTagList(biomes, loaded.getExistingBiomes())))
        {
            List<BiomeTempData> others = configs.get(biomes.getHolderOrThrow(biomes.getResourceKey(biome).orElseThrow())).stream().takeWhile(other -> other != loaded)
                                                .filter(other -> values.stream().anyMatch(value -> overridesValue(other, value))).toList();
            boolean overridesAll = values.stream().allMatch(value -> others.stream().anyMatch(other -> overridesValue(other, value)));
            others.forEach(other -> overrides.add(new EntryOverride<>(biome, other, overridesAll ? OverrideType.FULL : OverrideType.PARTIAL)));
        }
        return overrides;
    }

    private static boolean overridesValue(BiomeTempData data, Function<BiomeTempData, Optional<Double>> value)
    {   return data.isDisabled() || value.apply(data).isPresent();
    }

    @Override
    protected boolean prefersLastToml()
    {   return true;
    }

    @Override
    protected Screen createEditor(@Nullable ConfigEntry<BiomeTempData> entry)
    {   return new BiomeTempEditorPage(this, entry, entry != null ? entry.data() : null);
    }
}
