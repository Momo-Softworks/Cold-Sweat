package com.momosoftworks.coldsweat.api.insulation;

import com.momosoftworks.coldsweat.compat.CompatManager;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulationTypeData;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import com.momosoftworks.coldsweat.data.codec.util.AttributeModifierMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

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
    private final EquipmentSlot slot;
    private final Insulation insulation;
    @Nullable
    private final Position position;
    @Nullable
    private String key;

    /**
     * @param entity The entity wearing the insulation, or the player viewing it in a tooltip
     * @param armor The armor piece or curio holding the insulation
     * @param insulator The insulator item sewn onto the armor, or null if the insulation is built-in
     * @param slot The armor's equipment slot, or null for curios and tooltips
     * @param position Where the instance is stored on the armor, or null if it isn't stored on it
     */
    public InsulationContext(LivingEntity entity, ItemStack armor, @Nullable ItemStack insulator,
                             @Nullable EquipmentSlot slot, Insulation insulation, @Nullable Position position)
    {
        this.entity = entity;
        this.armor = armor;
        this.insulator = insulator;
        this.slot = slot;
        this.insulation = insulation;
        this.position = position;
    }

    public InsulationContext(LivingEntity entity, ItemStack armor, @Nullable ItemStack insulator,
                             @Nullable EquipmentSlot slot, Insulation insulation)
    {   this(entity, armor, insulator, slot, insulation, null);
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
    public EquipmentSlot slot()
    {   return slot;
    }

    public Insulation insulation()
    {   return insulation;
    }

    @Nullable
    public Position position()
    {   return position;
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
    {   return entity.level().isClientSide();
    }

    /**
     * @return True if both contexts hold the same insulation instance.<br>
     * Instances are recreated from the item's data when read, so they are compared by position instead.
     */
    public boolean isSameInstance(InsulationContext other)
    {
        if (insulation == other.insulation) return true;
        return key().equals(other.key())
            && insulation.getTypeId().equals(other.insulation.getTypeId())
            // Client stacks are recreated when synced
            && (isClientSide() ? armor.getItem() == other.armor.getItem() : armor == other.armor)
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
            key = holderKey != null && position != null
                  ? holderKey + "/" + position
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
    {   return insulation.getType().map(type -> type.getModifierImmunities(getSources(), insulation.getAmount())).orElseGet(Map::of);
    }

    public Map<InsulationTypeData.DamageTypeKey, Double> getDamageMultiplierOffsets()
    {   return insulation.getType().map(type -> type.getDamageMultiplierOffsets(getSources(), insulation.getAmount())).orElseGet(Map::of);
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        return obj instanceof InsulationContext other
            && Objects.equals(entity, other.entity)
            && Objects.equals(armor, other.armor)
            && Objects.equals(insulator, other.insulator)
            && slot == other.slot
            && Objects.equals(insulation, other.insulation)
            && Objects.equals(position, other.position);
    }

    @Override
    public int hashCode()
    {   return Objects.hash(entity, armor, insulator, slot, insulation, position);
    }

    @Override
    public String toString()
    {   return "InsulationContext{entity=" + entity + ", armor=" + armor + ", insulator=" + insulator + ", slot=" + slot + ", insulation=" + insulation + ", position=" + position + "}";
    }

    /**
     * Where an instance is stored on its armor
     * @param sewnIndex The index of the sewn insulator item holding the instance, or -1 if it is built-in
     * @param index The instance's index in its insulator's (or the armor's built-in) insulation
     */
    public record Position(int sewnIndex, int index)
    {
        public static Position builtin(int index)
        {   return new Position(-1, index);
        }

        public static Position sewn(int sewnIndex, int index)
        {   return new Position(sewnIndex, index);
        }

        public boolean isBuiltin()
        {   return sewnIndex < 0;
        }

        @Override
        public String toString()
        {   return isBuiltin() ? "builtin/" + index : "sewn/" + sewnIndex + "/" + index;
        }
    }
}
