package com.momosoftworks.coldsweat.client.gui.config.pages;

import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.network.chat.TextComponent;
import com.momosoftworks.coldsweat.api.insulation.ConfiguredInsulation;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractConfigListPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractElementConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigElementRenderer;
import com.momosoftworks.coldsweat.client.gui.config.editor.InsulationTooltipRenderer;
import com.momosoftworks.coldsweat.client.gui.config.editor.InsulatorConfigPage;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import net.minecraft.ChatFormatting;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ConfigPageInsulators extends AbstractConfigListPage<InsulatorData, Item>
{
    public ConfigPageInsulators(Screen parentScreen)
    {   super(parentScreen, new TranslatableComponent("cold_sweat.config.page.insulators"), ModRegistries.INSULATOR_DATA, ConfigElementRenderer.ITEM);
    }

    @Override
    protected void renderSummary(GuiGraphics graphics, InsulatorData data, int x, int y, int maxWidth, int color)
    {
        int right = x + maxWidth;
        x = this.drawText(graphics, new TranslatableComponent("cold_sweat.config.insulator.slot." + data.slot().getSerializedName()).append(" \u2022 "), x, y, maxWidth, color);

        Map<ConfiguredInsulation, Integer> cells = new LinkedHashMap<>();
        data.insulation().forEach(insulation -> cells.merge(insulation, 1, Integer::sum));
        for (Map.Entry<ConfiguredInsulation, Integer> entry : cells.entrySet())
        {
            ConfiguredInsulation insulation = entry.getKey();
            // The generic icon is larger than a cell
            int iconSize = insulation.isRendered() ? 6 : 8;
            if (x + iconSize <= right)
            {   InsulationTooltipRenderer.renderIcon(graphics, insulation.withAmount(1), x, y + (8 - iconSize) / 2, iconSize);
                x += iconSize + 3;
            }
            String amount = AbstractElementConfigPage.formatNumber(insulation.getAmount()) + (entry.getValue() > 1 ? " x" + entry.getValue() : "");
            x = this.drawText(graphics, new TextComponent(amount + " \u2022 "), x, y, right - x, color);
        }
        this.drawText(graphics, new TranslatableComponent("cold_sweat.config.insulator.slots.summary", data.slots()), x, y, right - x, color);
    }

    // Types without an icon look the same, so show their ID
    @Override
    protected List<Component> getTooltip(InsulatorData data)
    {
        return data.insulation().stream().filter(insulation -> !insulation.isRendered()).map(insulation -> insulation.getTypeId().toString()).distinct()
                   .<Component>map(id -> new TextComponent(id).withStyle(ChatFormatting.BLUE)).toList();
    }

    @Override
    protected Screen createEditor(@Nullable ConfigEntry<InsulatorData> entry)
    {   return new InsulatorConfigPage(this, entry, entry != null ? entry.data() : null);
    }
}
