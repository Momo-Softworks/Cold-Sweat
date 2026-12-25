package com.momosoftworks.coldsweat.api.temperature.modifier;

import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.common.capability.handler.EntityTempManager;
import com.momosoftworks.coldsweat.data.codec.configuration.ItemTempData;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.function.Function;

public class InventoryItemsTempModifier extends TempModifier
{
    private final Map<Temperature.Trait, List<ItemEffect>> effectsPerTrait = new EnumMap<>(Temperature.Trait.class);

    public InventoryItemsTempModifier(double temp)
    {   this.getNBT().putDouble("Effect", temp);
    }

    public InventoryItemsTempModifier()
    {   this(0);
    }

    @Override
    protected Function<Double, Double> calculate(LivingEntity entity, Temperature.Trait trait)
    {
        return temp ->
        {
            for (ItemEffect effect : this.effectsPerTrait.getOrDefault(trait, List.of()))
            {   temp = CSMath.addWithinRange(temp, effect.temperature(), effect.minTemp(), effect.maxTemp());
            }
            return temp;
        };
    }

    @Override
    public void tick(LivingEntity entity)
    {
        if (entity.level.isClientSide) return;
        effectsPerTrait.clear();

        Map<ItemTempData, ItemEffect> effectsPerItemTemp = new LinkedHashMap<>();

        // Get temperature of equipped items
        EntityTempManager.getItemTemperaturesOnEntity(entity).forEach((stack, data) ->
        {   addItemTemp(entity, stack, data, effectsPerItemTemp);
        });

        for (Map.Entry<ItemTempData, ItemEffect> entry : effectsPerItemTemp.entrySet())
        {   effectsPerTrait.computeIfAbsent(entry.getKey().trait(), t -> new ArrayList<>()).add(entry.getValue());
        }
    }

    private static void addItemTemp(LivingEntity entity, ItemStack stack, ItemTempData itemData, Map<ItemTempData, ItemEffect> effectsPerItemTemp)
    {
        double temp = itemData.getTemperature(entity, stack) * stack.getCount();
        double currentEffect = effectsPerItemTemp.containsKey(itemData) ? effectsPerItemTemp.get(itemData).temperature() : 0;
        double newEffect = currentEffect + temp;
        // Clamp against maxEffect bounds
        double maxEffect = itemData.maxEffect(stack, entity);
        newEffect = temp > 0 ? Math.min(maxEffect, newEffect) : Math.max(-maxEffect, newEffect);

        effectsPerItemTemp.put(itemData, new ItemEffect(newEffect, itemData.minTemp(stack, entity), itemData.maxTemp(stack, entity)));
    }

    private record ItemEffect(double temperature, double minTemp, double maxTemp) {}
}
