package com.momosoftworks.coldsweat.client.gui.config.pages;

import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.network.chat.TextComponent;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractConfigListPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractElementConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.BlockTempConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigElementRenderer;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.codec.configuration.BlockTempData;
import com.momosoftworks.coldsweat.data.codec.requirement.BlockRequirement;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;
import java.util.Map;

public class ConfigPageBlockTemps extends AbstractConfigListPage<BlockTempData, Block>
{
    public ConfigPageBlockTemps(Screen parentScreen)
    {   super(parentScreen, new TranslatableComponent("cold_sweat.config.page.block_temps"), ModRegistries.BLOCK_TEMP_DATA, ConfigElementRenderer.BLOCK);
    }

    @Override
    protected void renderSummary(GuiGraphics graphics, BlockTempData data, int x, int y, int maxWidth, int color)
    {
        // Java block temps are 0, as their temperature is defined in code
        MutableComponent summary = data.temperature().isConstant() && data.temperature().constantSign() != 0
                                   ? new TextComponent(AbstractElementConfigPage.formatNumber(data.temperature().get(Map.of())) + " ").append(data.units().getFormattedName())
                                   : new TranslatableComponent("cold_sweat.config.block_temp.varies");
        if (!Double.isInfinite(data.range()))
        {   summary.append(" \u2022 ").append(new TranslatableComponent("cold_sweat.config.block_temp.range.summary", AbstractElementConfigPage.formatNumber(data.range())));
        }
        String predicates = data.block().first().map(BlockRequirement::state).map(BlockTempConfigPage::formatPredicates).orElse("");
        if (!predicates.isEmpty())
        {   summary.append(" \u2022 [" + predicates + "]");
        }
        this.drawText(graphics, summary, x, y, maxWidth, color);
    }

    @Override
    protected Screen createEditor(@Nullable ConfigEntry<BlockTempData> entry)
    {   return new BlockTempConfigPage(this, entry, entry != null ? entry.data() : null);
    }
}
