package com.momosoftworks.coldsweat.client.gui.config.pages;

import com.momosoftworks.coldsweat.client.gui.config.editor.*;
import com.momosoftworks.coldsweat.client.gui.tooltip.Icon;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.codec.configuration.FuelData.FuelType;
import com.momosoftworks.coldsweat.data.codec.configuration.FuelData;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import javax.annotation.Nullable;

public class ConfigPageFuelItems extends AbstractConfigListPage<FuelData, Item>
{
    private static final ResourceLocation ICONS = new ResourceLocation("cold_sweat:textures/gui/screen/fuel_type_icons.png");
    private static final Icon HOT_ICON = new Icon(ICONS, 8, 8, 0, 0, 16, 8);
    private static final Icon COLD_ICON = new Icon(ICONS, 8, 8, 8, 0, 16, 8);

    public ConfigPageFuelItems(Screen parentScreen)
    {   super(parentScreen, new TranslatableComponent("cold_sweat.config.page.fuel"), ModRegistries.FUEL_DATA, ConfigElementRenderer.ITEM);
    }

    @Override
    protected ConfigSummary getSummary(FuelData data)
    {
        FuelType type = data.fuelType();
        ValueGetter<Integer> fuel = data.fuel();
        SummaryBuilder summary = SummaryBuilder.start().property("cold_sweat.config.fuel.type.summary", type.getStylizedName());

        // Hearth fuel can be hot or cold, so it needs a known amount
        if (type == FuelType.SOUL_LAMP || type == FuelType.HEARTH && !fuel.isConstant())
        {   return summary.property("cold_sweat.config.fuel.amount.summary", fuel).build();
        }
        int amount = fuel.isConstant() ? fuel.get() : 0;
        Icon icon = type.isCold(amount) ? COLD_ICON : HOT_ICON;
        return summary.icon(new TranslatableComponent("cold_sweat.config.fuel.amount.summary", ""), icon.width() + 3, (graphics, x, y) -> icon.render(graphics, x, y, 0),
                            type == FuelType.HEARTH ? Math.abs(amount) : fuel).build();
    }

    @Override
    protected Screen createEditor(@Nullable ConfigEntry<FuelData> entry)
    {   return new FuelItemEditorPage(this, entry, entry != null ? entry.data() : null);
    }
}
