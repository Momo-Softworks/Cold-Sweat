package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.momosoftworks.coldsweat.client.gui.tooltip.ClientFuelTooltip;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.data.codec.configuration.FuelData;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Supplier;

public class FuelItemEditorPage extends AbstractConfigEditorPage<FuelData, Item>
{
    private static final FuelData DEFAULT = new FuelData(new NegatableList<>(), FuelData.FuelType.HEARTH, ValueGetter.constant(0));

    private final FuelData original;
    private FuelData.FuelType type;
    private ValueGetter<Integer> fuel;

    public FuelItemEditorPage(AbstractConfigListPage<FuelData, Item> parentPage, @Nullable ConfigEntry<FuelData> entry, @Nullable FuelData data)
    {
        super(parentPage, Component.translatable("cold_sweat.config.fuel.title"), entry,
              data == null ? new NegatableList<>() : data.item().merge(ItemRequirement::items),
              data == null || data.item().exclusions().isEmpty() && data.item().requirements().size() <= 1);
        this.original = data == null ? DEFAULT : data;
        this.type = original.fuelType();
        this.fuel = original.fuel();
    }

    @Override
    protected String getElementName()
    {   return "item";
    }

    @Override
    protected void addOptions()
    {
        this.addButton("fuel_type", Side.LEFT, () -> Component.translatable("cold_sweat.config.fuel.type").append(": ").append(type.getStylizedName()), value ->
        {   type = this.getNextCycle(type);
        }, false, false, false, Component.translatable("cold_sweat.config.fuel.type.desc"));

        this.addValueInput("amount", "cold_sweat.config.fuel.amount", fuel, ValueGetter.codec(Codec.INT, 0), 64, value ->
        {   fuel = value;
            return true;
        });
    }

    // Shows how much the item would fill the fuel gauge
    @Override
    protected List<ClientTooltipComponent> getPreviewTooltip()
    {
        ItemStack stack = new ItemStack(previewElements.isEmpty() ? Items.COAL : previewElements.get(0));
        return List.of(new ClientFuelTooltip(type, this.buildConfig().fuel(stack)));
    }

    private boolean hasSingleRequirement()
    {   return original.item().exclusions().isEmpty() && original.item().requirements().size() <= 1;
    }

    @Override
    protected FuelData buildConfig()
    {
        NegatableList<ItemRequirement> item = original.item();
        if (this.hasSingleRequirement())
        {
            ItemRequirement requirement = item.first().orElse(ItemRequirement.NONE);
            NegatableList<Either<TagKey<Item>, Item>> targets = this.getTargets();
            item = targets.isEmpty() ? new NegatableList<>()
                 : new NegatableList<>(new ItemRequirement(targets, requirement.count(), requirement.durability(), requirement.enchantments(),
                                                           requirement.potion(), requirement.nbt(), requirement.predicate()));
        }
        return new FuelData(item, type, fuel, original.requiredMods());
    }
}
