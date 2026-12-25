package com.momosoftworks.coldsweat.api.temperature.modifier;

import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.codec.configuration.ItemTempData;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.EquipmentSlotType;
import net.minecraft.inventory.container.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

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
            for (ItemEffect effect : this.effectsPerTrait.getOrDefault(trait, Arrays.asList()))
            {   temp = CSMath.addWithinRange(temp, effect.temperature(), effect.minTemp(), effect.maxTemp());
            }
            return temp;
        };
    }

    @Override
    public void tick(LivingEntity entity)
    {   if (entity.level.isClientSide) return;
        effectsPerTrait.clear();

        Map<ItemTempData, ItemEffect> effectsPerItemTemp = new LinkedHashMap<>();

        // Get temperature of equipped items
        for (EquipmentSlotType slot : EquipmentSlotType.values())
        {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!stack.isEmpty())
            {
                Item item = stack.getItem();
                ConfigSettings.ITEM_TEMPERATURES.get().get(item).forEach(
                itemData ->
                {   checkAndAddItemTemp(entity, stack, -1, slot, itemData, effectsPerItemTemp);
                });
            }
        }

        // Get temperature of main inventory items
        if (entity instanceof PlayerEntity)
        {
            PlayerEntity player = (PlayerEntity) entity;
            for (Slot slot : player.inventoryMenu.slots)
            {
                ItemStack stack = slot.getItem();
                if (!stack.isEmpty())
                {
                    Item item = stack.getItem();
                    ConfigSettings.ITEM_TEMPERATURES.get().get(item).forEach(
                    itemData ->
                    {   checkAndAddItemTemp(entity, stack, slot.getSlotIndex(), null, itemData, effectsPerItemTemp);
                    });
                }
            }
        }

        for (Map.Entry<ItemTempData, ItemEffect> entry : effectsPerItemTemp.entrySet())
        {   effectsPerTrait.computeIfAbsent(entry.getKey().trait(), t -> new ArrayList<>()).add(entry.getValue());
        }
    }

    private static void checkAndAddItemTemp(LivingEntity entity, ItemStack stack, int slot, EquipmentSlotType equipmentSlot,
                                            ItemTempData itemData, Map<ItemTempData, ItemEffect> effectsPerItemTemp)
    {
        if (itemData.test(entity, stack, slot, equipmentSlot))
        {
            double temp = itemData.getTemperature(entity, stack) * stack.getCount();
            double currentEffect = effectsPerItemTemp.containsKey(itemData) ? effectsPerItemTemp.get(itemData).temperature() : 0;
            double newEffect = currentEffect + temp;
            // Clamp against maxEffect bounds
            double maxEffect = itemData.maxEffect(stack, entity);
            newEffect = temp > 0 ? Math.min(maxEffect, newEffect) : Math.max(-maxEffect, newEffect);

            effectsPerItemTemp.put(itemData, new ItemEffect(newEffect, itemData.minTemp(stack, entity), itemData.maxTemp(stack, entity)));
        }
    }

    private static class ItemEffect
    {
        private final double temperature;
        private final double minTemp;
        private final double maxTemp;

        ItemEffect(double temperature, double minTemp, double maxTemp)
        {   this.temperature = temperature;
            this.minTemp = minTemp;
            this.maxTemp = maxTemp;
        }

        public double temperature()
        {   return temperature;
        }
        public double minTemp()
        {   return minTemp;
        }
        public double maxTemp()
        {   return maxTemp;
        }

        @Override
        public boolean equals(Object other)
        {
            if (this == other) return true;
            if (!(other instanceof ItemEffect)) return false;
            ItemEffect that = (ItemEffect) other;
            return temperature == that.temperature && minTemp == that.minTemp && maxTemp == that.maxTemp;
        }

        @Override
        public int hashCode()
        {   return Objects.hash(temperature, minTemp, maxTemp);
        }
    }
}
