package com.momosoftworks.coldsweat.api.insulation;

import com.mojang.datafixers.util.Pair;
import com.momosoftworks.coldsweat.common.capability.handler.ItemInsulationManager;
import com.momosoftworks.coldsweat.common.capability.insulation.IInsulatableCap;
import com.momosoftworks.coldsweat.compat.CompatManager;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulationTypeData;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import com.momosoftworks.coldsweat.data.codec.util.AttributeModifierMap;
import net.minecraft.util.ResourceLocation;
import net.minecraft.inventory.EquipmentSlotType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * An {@link Insulation} instance on an item, along with where it is
 */
public final class InsulationContext
{
    private final LivingEntity entity;
    private final ItemStack armor;
    @Nullable
    private final ItemStack insulator;
    @Nullable
    private final EquipmentSlotType slot;
    private final Insulation insulation;
    @Nullable
    private String key;

    /**
     * @param entity The entity wearing the insulation, or the player viewing it in a tooltip
     * @param armor The armor piece or curio holding the insulation
     * @param insulator The insulator item sewn onto the armor, or null if the insulation is built-in
     * @param slot The armor's equipment slot, or null for curios and tooltips
     */
    public InsulationContext(LivingEntity entity, ItemStack armor, @Nullable ItemStack insulator,
                             @Nullable EquipmentSlotType slot, Insulation insulation)
    {
        this.entity = entity;
        this.armor = armor;
        this.insulator = insulator;
        this.slot = slot;
        this.insulation = insulation;
    }

    public LivingEntity entity()
    {   return entity;
    }

    public ItemStack armor()
    {   return armor;
    }

    @Nullable
    public ItemStack insulator()
    {   return insulator;
    }

    @Nullable
    public EquipmentSlotType slot()
    {   return slot;
    }

    public Insulation insulation()
    {   return insulation;
    }

    /**
     * @return True if the insulator's item and entity requirements are met
     */
    public boolean isActive()
    {
        InsulatorData insulatorData = insulation.getInsulatorParent();
        return insulatorData != null
            && insulatorData.test(insulator != null ? insulator : armor)
            && insulatorData.test(entity);
    }

    public boolean isClientSide()
    {   return entity.level.isClientSide;
    }

    /**
     * @return True if both contexts hold the same insulation instance.<br>
     * Client stacks are recreated when synced, so client contexts are compared by position instead.
     */
    public boolean isSameInstance(InsulationContext other)
    {
        if (insulation == other.insulation) return true;
        return isClientSide() && key().equals(other.key())
            && insulation.getTypeId().equals(other.insulation.getTypeId())
            && armor.getItem() == other.armor.getItem()
            && (insulator == null ? other.insulator == null : other.insulator != null && insulator.getItem() == other.insulator.getItem());
    }

    /**
     * @return An ID that is unique on the wearer and stable while the insulation stays in the same place.<br>
     * Insulation that isn't worn gets an ID that is only unique.
     */
    public String key()
    {
        if (key == null)
        {
            String holderKey = getHolderKey();
            String positionKey = holderKey != null ? getPositionKey() : null;
            key = positionKey != null
                  ? holderKey + "/" + positionKey
                  : "unworn/" + insulation.getTypeId() + "/" + System.identityHashCode(insulation);
        }
        return key;
    }

    @Nullable
    private String getHolderKey()
    {
        if (slot != null) return "armor/" + slot.getName();
        if (entity == null) return null;
        List<ItemStack> curios = CompatManager.Curios.getCurios(entity);
        for (int i = 0; i < curios.size(); i++)
        {
            if (curios.get(i) == armor)
            {   return "curio/" + i;
            }
        }
        return null;
    }

    @Nullable
    private String getPositionKey()
    {
        IInsulatableCap cap = ItemInsulationManager.getInsulationCap(armor).resolve().orElse(null);
        if (cap == null) return null;
        List<Insulation> builtin = cap.getBuiltinInsulation();
        for (int i = 0; i < builtin.size(); i++)
        {
            if (builtin.get(i) == insulation)
            {   return "builtin/" + i;
            }
        }
        List<Pair<ItemStack, List<Insulation>>> sewn = cap.getInsulation();
        for (int i = 0; i < sewn.size(); i++)
        {
            List<Insulation> instances = sewn.get(i).getSecond();
            for (int j = 0; j < instances.size(); j++)
            {
                if (instances.get(j) == insulation)
                {   return "sewn/" + i + "/" + j;
                }
            }
        }
        return null;
    }

    /**
     * @return The ValueGetter sources available to the insulation type's attribute modifiers
     */
    public Map<String, Object> getSources()
    {
        Map<String, Object> sources = new HashMap<>();
        sources.put(InsulationTypeData.SOURCE_ENTITY, entity);
        sources.put(InsulationTypeData.SOURCE_ARMOR, armor);
        if (insulator != null)
        {   sources.put(InsulationTypeData.SOURCE_ITEM, insulator);
        }
        sources.put(InsulationTypeData.SOURCE_DATA, insulation.getMergedNBT());
        return sources;
    }

    public AttributeModifierMap getAttributeModifiers()
    {   return insulation.getType().map(type -> type.getAttributeModifiers(getSources(), insulation.getAmount(), key())).orElseGet(AttributeModifierMap::new);
    }

    public Map<ResourceLocation, Double> getModifierImmunities()
    {   return insulation.getType().map(type -> type.getModifierImmunities(getSources(), insulation.getAmount())).orElseGet(HashMap::new);
    }

    public Map<InsulationTypeData.DamageTypeKey, Double> getDamageMultiplierOffsets()
    {   return insulation.getType().map(type -> type.getDamageMultiplierOffsets(getSources(), insulation.getAmount())).orElseGet(HashMap::new);
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        return obj instanceof InsulationContext
            && Objects.equals(entity, ((InsulationContext) obj).entity)
            && Objects.equals(armor, ((InsulationContext) obj).armor)
            && Objects.equals(insulator, ((InsulationContext) obj).insulator)
            && slot == ((InsulationContext) obj).slot
            && Objects.equals(insulation, ((InsulationContext) obj).insulation);
    }

    @Override
    public int hashCode()
    {   return Objects.hash(entity, armor, insulator, slot, insulation);
    }

    @Override
    public String toString()
    {   return "InsulationContext{entity=" + entity + ", armor=" + armor + ", insulator=" + insulator + ", slot=" + slot + ", insulation=" + insulation + "}";
    }
}
