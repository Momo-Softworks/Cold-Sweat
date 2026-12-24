package com.momosoftworks.coldsweat.client.gui.config.pages;

import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.util.text.StringTextComponent;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractConfigListPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractElementConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.BlockTempConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigElementRenderer;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.codec.configuration.BlockTempData;
import com.momosoftworks.coldsweat.data.codec.requirement.BlockRequirement;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.IFormattableTextComponent;
import net.minecraft.block.Block;

import javax.annotation.Nullable;

public class ConfigPageBlockTemps extends AbstractConfigListPage<BlockTempData, Block>
{
    public ConfigPageBlockTemps(Screen parentScreen)
    {   super(parentScreen, new TranslationTextComponent("cold_sweat.config.page.block_temps"), ModRegistries.BLOCK_TEMP_DATA, ConfigElementRenderer.BLOCK);
    }

    @Override
    protected void renderSummary(GuiGraphics graphics, BlockTempData data, int x, int y, int maxWidth, int color)
    {
        // Java block temps are 0, as their temperature is defined in code
        IFormattableTextComponent summary = data.temperature().isConstant() && data.temperature().constantSign() != 0
                                   ? new StringTextComponent(AbstractElementConfigPage.formatNumber(data.temperature().get(CSMath.mapOf())) + " ").append(data.units().getFormattedName())
                                   : new TranslationTextComponent("cold_sweat.config.block_temp.varies");
        if (!Double.isInfinite(data.range()))
        {   summary.append(" \u2022 ").append(new TranslationTextComponent("cold_sweat.config.block_temp.range.summary", AbstractElementConfigPage.formatNumber(data.range())));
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
