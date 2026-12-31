package com.momosoftworks.coldsweat.client.gui.config.pages;

import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.network.chat.TextComponent;
import com.momosoftworks.coldsweat.api.insulation.ConfiguredInsulation;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractConfigListPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractElementConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigElementRenderer;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigSummary;
import com.momosoftworks.coldsweat.client.gui.config.editor.InsulationTooltipRenderer;
import com.momosoftworks.coldsweat.client.gui.config.editor.InsulatorConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.SummaryBuilder;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import net.minecraft.ChatFormatting;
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
    protected ConfigSummary getSummary(InsulatorData data)
    {
        SummaryBuilder summary = SummaryBuilder.start()
            .value(new TranslatableComponent("cold_sweat.config.insulator.slot." + data.slot().getSerializedName()));

        Map<ConfiguredInsulation, Integer> cells = new LinkedHashMap<>();
        data.insulation().forEach(insulation -> cells.merge(insulation, 1, Integer::sum));
        cells.forEach((insulation, count) ->
        {
            // The generic icon is larger than a cell
            int iconSize = insulation.isRendered() ? 6 : 8;
            summary.icon(iconSize + 3, (graphics, x, y) -> InsulationTooltipRenderer.renderIcon(graphics, insulation.withAmount(1), x, y + (8 - iconSize) / 2, iconSize),
                         AbstractElementConfigPage.formatNumber(insulation.getAmount()) + (count > 1 ? " x" + count : ""));
        });
        return summary.property("cold_sweat.config.insulator.slots.summary", data.slots()).build();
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
