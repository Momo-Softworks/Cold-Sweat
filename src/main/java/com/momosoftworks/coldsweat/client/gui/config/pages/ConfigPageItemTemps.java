package com.momosoftworks.coldsweat.client.gui.config.pages;

import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.event.TooltipHandler;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractConfigListPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractElementConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigElementRenderer;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigSummary;
import com.momosoftworks.coldsweat.client.gui.config.editor.ItemTempConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.SummaryBuilder;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.codec.configuration.ItemTempData.SlotType;
import com.momosoftworks.coldsweat.data.codec.configuration.ItemTempData;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.NbtRequirement;
import com.momosoftworks.coldsweat.data.codec.util.IntegerBounds;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.Item;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class ConfigPageItemTemps extends AbstractConfigListPage<ItemTempData, Item>
{
    public ConfigPageItemTemps(Screen parentScreen)
    {   super(parentScreen, new TranslationTextComponent("cold_sweat.config.page.item_temps"), ModRegistries.ITEM_TEMP_DATA, ConfigElementRenderer.ITEM);
    }

    @Override
    protected ConfigSummary getSummary(ItemTempData data)
    {
        return SummaryBuilder.start()
            .property(new StringTextComponent(data.trait().getFormattedName()),
                      () -> new TranslationTextComponent("cold_sweat.config.item_temp.per_tick.summary", getTempText(data, Temperature.Units.MC)),
                      () -> data.temperature().isConstant() && data.trait() == Temperature.Trait.CORE)
                .orElse(() -> getTempText(data, Temperature.Units.MC), data.temperature()::isConstant)
                .orElse(data::temperature)
            .property("cold_sweat.config.item_temp.slots.summary",
                      data.slots().stream().map(slot -> slot.map(IntegerBounds::toRangeString, SlotType::getFormattedName)).collect(Collectors.joining(", ")))
            .property("cold_sweat.config.entries.nbt", data.item().first().map(ItemRequirement::nbt).filter(nbt -> !nbt.isEmpty()).map(NbtRequirement::tag))
            .build();
    }

    @Override
    protected List<ITextComponent> getTooltip(ItemTempData data)
    {
        List<ITextComponent> tooltip = new ArrayList<>();
        // Show the temperature as it appears in game
        if (data.temperature().isConstant())
        {
            Temperature.Units units = ConfigSettings.UNITS.get();
            if (data.trait() == Temperature.Trait.CORE)
            {   tooltip.add(TooltipHandler.getItemTempTooltip(data.temperature().get(), data.trait()).setStyle(Style.EMPTY.withColor(TextFormatting.GRAY)));
            }
            else if (data.trait().isForWorld() && units != Temperature.Units.MC)
            {   tooltip.add(new StringTextComponent(getTempText(data, units) + " " + data.trait().getFormattedName()).withStyle(TextFormatting.GRAY));
            }
        }
        Stream.concat(data.attributeModifiers().getMap().keySet().stream().map(ForgeRegistries.ATTRIBUTES::getKey), data.immuneTempModifiers().keySet().stream())
              .forEach(id -> tooltip.add(new StringTextComponent(String.valueOf(id)).withStyle(TextFormatting.BLUE)));
        return tooltip;
    }

    // Environment temperatures are stored in Minecraft units, and other traits don't have units
    private static String getTempText(ItemTempData data, Temperature.Units units)
    {
        double temp = data.temperature().get();
        String text = data.trait().isForWorld() ? formatTemp(temp, Temperature.Units.MC, units, false) + " " + units.getFormattedName().getString()
                                                : AbstractElementConfigPage.formatNumber(temp);
        return (temp > 0 ? "+" : "") + text;
    }

    @Override
    protected Screen createEditor(@Nullable ConfigEntry<ItemTempData> entry)
    {   return new ItemTempConfigPage(this, entry, entry != null ? entry.data() : null);
    }
}
