package com.momosoftworks.coldsweat.core.init;

import com.mojang.serialization.MapCodec;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.common.block.SoulStalkBlock;
import com.momosoftworks.coldsweat.common.item.FilledWaterskinItem;
import com.momosoftworks.coldsweat.common.item.SoulSproutItem;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

public class ModDispenseBehaviors
{
    public static final DeferredRegister<MapCodec<? extends DispenseBehavior>> DISPENSE_BEHAVIORS = DeferredRegister.create(Registries.DISPENSE_BEHAVIOR_TYPE, ColdSweat.MOD_ID);

    public static final DeferredHolder<MapCodec<? extends DispenseBehavior>, MapCodec<SoulSproutItem.PlantDispenseBehavior>> PLANT_SOUL_SPROUT = DISPENSE_BEHAVIORS.register("plant_soul_sprout", () -> SoulSproutItem.PlantDispenseBehavior.MAP_CODEC);
    public static final DeferredHolder<MapCodec<? extends DispenseBehavior>, MapCodec<SoulStalkBlock.GrowDispenseBehavior>> GROW_SOUL_STALK = DISPENSE_BEHAVIORS.register("grow_soul_stalk", () -> SoulStalkBlock.GrowDispenseBehavior.MAP_CODEC);
    public static final DeferredHolder<MapCodec<? extends DispenseBehavior>, MapCodec<FilledWaterskinItem.PourDispenseBehavior>> POUR_WATERSKIN = DISPENSE_BEHAVIORS.register("pour_waterskin", () -> FilledWaterskinItem.PourDispenseBehavior.MAP_CODEC);

    /*
     Behavior lists used by items, defined in data/cold_sweat/dispense_behavior
     */
    public static final ResourceKey<List<DispenseBehavior>> SOUL_SPROUT = ResourceKey.create(Registries.DISPENSE_BEHAVIOR, ColdSweat.createKey("soul_sprout"));
    public static final ResourceKey<List<DispenseBehavior>> FILLED_WATERSKIN = ResourceKey.create(Registries.DISPENSE_BEHAVIOR, ColdSweat.createKey("filled_waterskin"));
}
