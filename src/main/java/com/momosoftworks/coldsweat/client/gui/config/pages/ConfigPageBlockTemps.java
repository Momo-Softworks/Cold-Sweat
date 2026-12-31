package com.momosoftworks.coldsweat.client.gui.config.pages;

import com.momosoftworks.coldsweat.api.util.Temperature;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.network.chat.TextComponent;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractConfigListPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractElementConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.BlockTempConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigElementRenderer;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigSummary;
import com.momosoftworks.coldsweat.client.gui.config.editor.SummaryBuilder;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.codec.configuration.BlockTempData;
import com.momosoftworks.coldsweat.data.codec.requirement.BlockRequirement;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;
import java.util.List;

public class ConfigPageBlockTemps extends AbstractConfigListPage<BlockTempData, Block>
{
    public ConfigPageBlockTemps(Screen parentScreen)
    {   super(parentScreen, new TranslatableComponent("cold_sweat.config.page.block_temps"), ModRegistries.BLOCK_TEMP_DATA, ConfigElementRenderer.BLOCK);
    }

    @Override
    protected ConfigSummary getSummary(BlockTempData data)
    {
        String predicates = data.block().first().map(BlockRequirement::state).map(BlockTempConfigPage::formatPredicates).orElse("");
        return SummaryBuilder.start()
            // Static block temperature
            .property("cold_sweat.config.block_temp.temp.summary",
                      () -> new TextComponent(AbstractElementConfigPage.formatNumber(data.temperature().get()) + " ").append(data.units().getFormattedName()),
                      () -> data.temperature().constantSign() != 0)
                // Block temp defined with code or expressions
                .orElse(() -> new TranslatableComponent("cold_sweat.config.entries.varies"))
            .property("cold_sweat.config.block_temp.range.summary", data::range, () -> !Double.isInfinite(data.range()))
            .property("cold_sweat.config.block_temp.state.summary", () -> new TextComponent("[" + predicates + "]"), () -> !predicates.isEmpty())
            .build();
    }

    // Shows the temperature in the player's preferred units
    @Override
    protected List<Component> getTooltip(BlockTempData data)
    {
        Temperature.Units units = ConfigSettings.UNITS.get();
        if (data.units() == units || data.temperature().constantSign() == 0) return List.of();
        return List.of(new TextComponent(formatTemp(data.temperature().get(), data.units(), units, false) + " ").append(units.getFormattedName()).withStyle(ChatFormatting.GRAY));
    }

    @Override
    protected Screen createEditor(@Nullable ConfigEntry<BlockTempData> entry)
    {   return new BlockTempConfigPage(this, entry, entry != null ? entry.data() : null);
    }
}
