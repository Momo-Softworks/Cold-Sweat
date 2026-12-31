package com.momosoftworks.coldsweat.client.gui.config.pages;

import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractConfigListPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractElementConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.BiomeTempConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigElementRenderer;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.codec.configuration.BiomeTempData;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.IFormattableTextComponent;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.world.biome.Biome;

import javax.annotation.Nullable;

public class ConfigPageBiomeTemps extends AbstractConfigListPage<BiomeTempData, Biome>
{
    public ConfigPageBiomeTemps(Screen parentScreen)
    {   super(parentScreen, new TranslationTextComponent("cold_sweat.config.page.biome_temps"), ModRegistries.BIOME_TEMP_DATA, ConfigElementRenderer.BIOME);
    }

    @Override
    protected void renderSummary(GuiGraphics graphics, BiomeTempData data, int x, int y, int maxWidth, int color)
    {
        IFormattableTextComponent summary = new StringTextComponent("");
        // Draw disabled text if disabled
        if (data.isDisabled())
        {   summary.append(new TranslationTextComponent("cold_sweat.config.biome_temp.disabled.summary").withStyle(TextFormatting.GRAY));
            this.drawText(graphics, summary, x, y, maxWidth, color);
            return;
        }

        Temperature.Units preferredUnits = ConfigSettings.UNITS.get();
        ITextComponent unitsName = preferredUnits.getFormattedName();
        // Temperature
        summary.append(new TranslationTextComponent("cold_sweat.config.biome_temp.temp_range.summary", formatTemp(data.getMinTemp(), data), formatTemp(data.getMaxTemp(), data), unitsName));
        // Water temp
        if (data.waterTemp().isPresent())
        {   summary.append(" \u2022 ").append(new TranslationTextComponent("cold_sweat.config.biome_temp.water_temp.summary", formatTemp(data.getWaterTemp().get(), data), unitsName));
        }
        // Freezing point
        if (data.freezingPoint().isPresent())
        {   summary.append(" \u2022 ").append(new TranslationTextComponent("cold_sweat.config.biome_temp.freezing_point.summary", formatTemp(data.getFreezingPoint().get(), data), unitsName));
        }

        this.drawText(graphics, summary, x, y, maxWidth, color);
    }

    // Conversions can leave long decimals
    private static String formatTemp(double temp, BiomeTempData data)
    {   double converted = Temperature.convert(temp, Temperature.Units.MC, ConfigSettings.UNITS.get(), !data.isOffset());
        return AbstractElementConfigPage.formatNumber(Math.round(converted * 100) / 100.0);
    }

    @Override
    protected Screen createEditor(@Nullable ConfigEntry<BiomeTempData> entry)
    {   return new BiomeTempConfigPage(this, entry, entry != null ? entry.data() : null);
    }
}
