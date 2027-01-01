package com.momosoftworks.coldsweat.client.gui.config.pages;

import com.google.common.collect.Multimap;
import com.momosoftworks.coldsweat.client.gui.config.editor.*;
import com.momosoftworks.coldsweat.client.gui.tooltip.Icon;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.codec.configuration.FuelData.FuelType;
import com.momosoftworks.coldsweat.data.codec.configuration.FuelData;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.NbtRequirement;
import com.momosoftworks.coldsweat.data.codec.util.IntegerBounds;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TranslationTextComponent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

public class ConfigPageFuelItems extends AbstractConfigListPage<FuelData, Item>
{
    private static final ResourceLocation ICONS = new ResourceLocation("cold_sweat:textures/gui/screen/fuel_type_icons.png");
    private static final Icon HOT_ICON = new Icon(ICONS, 8, 8, 0, 0, 16, 8);
    private static final Icon COLD_ICON = new Icon(ICONS, 8, 8, 8, 0, 16, 8);

    public ConfigPageFuelItems(Screen parentScreen)
    {   super(parentScreen, new TranslationTextComponent("cold_sweat.config.page.fuel"), ModRegistries.FUEL_DATA, ConfigElementRenderer.ITEM);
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
        return summary.icon(new TranslationTextComponent("cold_sweat.config.fuel.amount.summary", ""), icon.width() + 3, (graphics, x, y) -> icon.render(graphics, x, y, 0),
                            type == FuelType.HEARTH ? Math.abs(amount) : fuel).build();
    }

    // Items use the first fuel entry that matches them
    @Override
    protected List<EntryOverride<FuelData, Item>> getOverrides(FuelData loaded)
    {
        FuelType type = loaded.fuelType();
        Multimap<Item, FuelData> fuels = (type == FuelType.BOILER ? ConfigSettings.BOILER_FUEL
                                        : type == FuelType.ICEBOX ? ConfigSettings.ICEBOX_FUEL
                                        : type == FuelType.HEARTH ? ConfigSettings.HEARTH_FUEL
                                        : ConfigSettings.SOULSPRING_LAMP_FUEL).get();
        List<EntryOverride<FuelData, Item>> overrides = new ArrayList<>();
        for (Item item : new LinkedHashSet<>(RegistryHelper.getItems(loaded.item())))
        {
            for (FuelData fuel : fuels.get(item))
            {
                if (fuel == loaded) break;
                overrides.add(new EntryOverride<>(item, fuel, fuel.item().equals(loaded.item()) || matchesAnyStack(fuel) ? OverrideType.FULL : OverrideType.CONDITIONAL));
            }
        }
        return overrides;
    }

    // Whether the entry only depends on the type of item. Count is ignored for fuel
    private static boolean matchesAnyStack(FuelData data)
    {
        return data.item().exclusions().isEmpty()
            && data.item().requirements().stream().allMatch(item -> item.equals(new ItemRequirement(item.items(), item.count(), IntegerBounds.NONE,
                                                                                                    new NegatableList<>(), Optional.empty(), NbtRequirement.NONE)));
    }

    @Override
    protected Screen createEditor(@Nullable ConfigEntry<FuelData> entry)
    {   return new FuelItemEditorPage(this, entry, entry != null ? entry.data() : null);
    }
}
