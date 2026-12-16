package com.momosoftworks.coldsweat.common.capability.handler;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.Multimap;
import com.mojang.datafixers.util.Pair;
import com.momosoftworks.coldsweat.api.insulation.ConfiguredInsulation;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.common.capability.insulation.ItemInsulationCap;
import com.momosoftworks.coldsweat.compat.CompatManager;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.core.init.ModItemComponents;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import com.momosoftworks.coldsweat.data.codec.configuration.ItemInsulationSlotsData;
import com.momosoftworks.coldsweat.data.codec.impl.RequirementHolder;
import com.momosoftworks.coldsweat.util.item.ItemStackHelper;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;

import javax.annotation.Nullable;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

public class ItemInsulationManager
{
    @EventBusSubscriber
    public static class Events
    {
        @SubscribeEvent
        public static void handleInventoryOpen(PlayerContainerEvent event)
        {   event.getEntity().getPersistentData().putBoolean("InventoryOpen", event instanceof PlayerContainerEvent.Open);
        }
    }

    public static Optional<ItemInsulationCap> getInsulationCap(ItemStack stack)
    {
        if (!givesInsulation(stack)) return Optional.empty();
        return Optional.of(stack.getOrDefault(ModItemComponents.ARMOR_INSULATION, ItemInsulationCap.EMPTY));
    }

    public static void setInsulationCap(ItemStack stack, ItemInsulationCap cap)
    {
        if (cap.isEmpty()) stack.remove(ModItemComponents.ARMOR_INSULATION);
        else stack.set(ModItemComponents.ARMOR_INSULATION, cap);
    }

    public static void modifyInsulationCap(ItemStack stack, UnaryOperator<ItemInsulationCap> function)
    {   getInsulationCap(stack).ifPresent(cap -> setInsulationCap(stack, function.apply(cap)));
    }

    public static boolean givesInsulation(ItemStack stack)
    {
        return isInsulatable(stack)
            || ConfigSettings.INSULATING_ARMORS.get().containsKey(stack.getItem())
            || ConfigSettings.INSULATING_CURIOS.get().containsKey(stack.getItem());
    }

    /**
     * @return The number of insulation slots on this armor item, or 0 if it does not support insulation
     */
    public static int getInsulationSlots(ItemStack stack)
    {
        if (isInsulatable(stack))
        {
            Item item = stack.getItem();
            Optional<ItemInsulationSlotsData> slotOverride = ConfigSettings.INSULATION_SLOT_OVERRIDES.get().get(item).stream().findFirst();
            if (slotOverride.isPresent() && slotOverride.get().test(stack))
            {   return slotOverride.get().slots();
            }
            else return ConfigSettings.INSULATION_SLOTS.get().getSlots(stack.get(DataComponents.EQUIPPABLE).slot(), stack);
        }
        else return 0;
    }

    /**
     * Checks if the item is allowed to receive insulation from sewing.<br>
     * The item must be equipable and not have any built-in insulation.
     */
    public static boolean isInsulatable(ItemStack stack)
    {   return isInsulatable(stack.getItem(), stack.getComponents());
    }
    public static boolean isInsulatable(Item item, DataComponentGetter components)
    {
        Equippable equippable = components.get(DataComponents.EQUIPPABLE);
        return equippable != null
            && equippable.slot().isArmor()
            && !ConfigSettings.INSULATION_BLACKLIST.get().contains(item)
            && getInsulatorInsulation(item).isEmpty();
    }

    public static int getSlotsFilled(ItemStack armor)
    {   return getBuiltinSlotsFilled(armor) + getSewnSlotsFilled(armor);
    }

    public static int getBuiltinSlotsFilled(ItemStack armor)
    {   return getInsulatorsForItem(armor, Insulation.Slot.ARMOR).stream().mapToInt(InsulatorData::slots).sum();
    }

    public static int getSewnSlotsFilled(ItemStack armor)
    {
        if (!isInsulatable(armor)) return 0;
        return getInsulationCap(armor).map(ItemInsulationCap::getSewnSlotsFilled).orElse(0);
    }

    public static List<InsulatorData> getInsulatorsForItem(ItemStack stack, Insulation.Slot slot)
    {
        if (stack.isEmpty()) return List.of();
        return RequirementHolder.filterValid(List.copyOf(getInsulatorsForSlotType(slot).get(stack.getItem())), stack);
    }

    /**
     * @return New instances of the item's built-in insulation, with its saved data
     */
    public static List<Insulation> getBuiltinInsulation(ItemStack stack)
    {
        if (stack.isEmpty()) return List.of();
        List<InsulatorData> builtinInsulators = new ArrayList<>(getInsulatorsForSlotType(Insulation.Slot.ARMOR).get(stack.getItem()));
        builtinInsulators.addAll(getInsulatorsForSlotType(Insulation.Slot.CURIO).get(stack.getItem()));
        if (builtinInsulators.isEmpty()) return List.of();
        return ItemInsulationCap.linkInstances(builtinInsulators, getSavedBuiltinInsulation(stack));
    }

    public static List<Insulation> getBuiltinInsulation(ItemStack stack, Insulation.Slot slot)
    {   return getBuiltinInsulation(stack).stream().filter(insul -> insul.getInsulatorParent().slot() == slot).toList();
    }

    private static List<CompoundTag> getSavedBuiltinInsulation(ItemStack stack)
    {
        List<CompoundTag> saved = stack.getOrDefault(ModItemComponents.ARMOR_INSULATION, ItemInsulationCap.EMPTY).builtinInsulation();
        // Migrate the legacy adaptation factor of built-in insulation
        Double legacyFactor = stack.get(ModItemComponents.ARMOR_ADAPTATION);
        if (saved.isEmpty() && legacyFactor != null)
        {   return List.of(ItemInsulationCap.legacyAdaptive(legacyFactor));
        }
        return saved;
    }

    /**
     * Includes instances with unmet requirements (see {@link InsulationContext#isActive()}).
     * @return The entity's equipped insulation
     */
    public static List<InsulationContext> getInsulationContexts(LivingEntity entity)
    {
        List<InsulationContext> contexts = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            if (slot.isArmor())
            {   contexts.addAll(getInsulationContexts(entity, slot));
            }
        }
        List<ItemStack> curios = CompatManager.Curios.getCurios(entity);
        for (int i = 0; i < curios.size(); i++)
        {
            if (!curios.get(i).isEmpty())
            {   addContexts(contexts, entity, curios.get(i), null, Insulation.Slot.CURIO);
            }
        }
        return contexts;
    }

    /**
     * Includes instances with unmet requirements (see {@link InsulationContext#isActive()}).
     * @return The insulation on the armor in the given slot
     */
    public static List<InsulationContext> getInsulationContexts(LivingEntity entity, EquipmentSlot slot)
    {
        List<InsulationContext> contexts = new ArrayList<>();
        ItemStack armor = entity.getItemBySlot(slot);
        if (!armor.isEmpty())
        {   addContexts(contexts, entity, armor, slot, Insulation.Slot.ARMOR);
        }
        return contexts;
    }

    // A null slotType includes insulation for all slot types
    private static void addContexts(List<InsulationContext> contexts, LivingEntity entity, ItemStack holder, @Nullable EquipmentSlot slot, @Nullable Insulation.Slot slotType)
    {
        if (!givesInsulation(holder)) return;
        List<Insulation> builtin = getBuiltinInsulation(holder);
        for (int i = 0; i < builtin.size(); i++)
        {
            Insulation insulation = builtin.get(i);
            if (slotType == null || insulation.getInsulatorParent().slot() == slotType)
            {   contexts.add(new InsulationContext(entity, holder, null, slot, insulation, InsulationContext.Position.builtin(i)));
            }
        }
        // Sewn insulation only applies to armor
        if (slotType == Insulation.Slot.CURIO) return;
        List<Pair<ItemStack, List<Insulation>>> sewn = getInsulationCap(holder).map(ItemInsulationCap::getInsulation).orElse(List.of());
        for (int i = 0; i < sewn.size(); i++)
        {
            Pair<ItemStack, List<Insulation>> pair = sewn.get(i);
            for (int j = 0; j < pair.getSecond().size(); j++)
            {   contexts.add(new InsulationContext(entity, holder, pair.getFirst(), slot, pair.getSecond().get(j), InsulationContext.Position.sewn(i, j)));
            }
        }
    }

    /**
     * Saves changes to the context's instance data onto its item
     */
    public static void saveInstance(InsulationContext context)
    {
        InsulationContext.Position position = context.position();
        ItemStack holder = context.armor();
        if (position == null || !givesInsulation(holder)) return;
        ItemInsulationCap cap = getInsulationCap(holder).orElse(ItemInsulationCap.EMPTY);
        Insulation instance = context.insulation();

        if (position.isBuiltin())
        {
            List<Insulation> instances = new ArrayList<>(getBuiltinInsulation(holder));
            if (replaceInstance(instances, position.index(), instance))
            {   setInsulationCap(holder, cap.withBuiltinInstances(instances, getSavedBuiltinInsulation(holder)));
                holder.remove(ModItemComponents.ARMOR_ADAPTATION);
            }
        }
        else
        {
            List<Pair<ItemStack, List<Insulation>>> sewn = cap.getInsulation();
            if (position.sewnIndex() >= sewn.size()) return;
            List<Insulation> instances = new ArrayList<>(sewn.get(position.sewnIndex()).getSecond());
            if (replaceInstance(instances, position.index(), instance))
            {   setInsulationCap(holder, cap.withSewnInstances(position.sewnIndex(), instances));
            }
        }
    }

    /**
     * @return True if the instance replaced one of the same type with different data
     */
    private static boolean replaceInstance(List<Insulation> instances, int index, Insulation instance)
    {
        if (index >= instances.size()) return false;
        Insulation existing = instances.get(index);
        if (!existing.getTypeId().equals(instance.getTypeId()) || existing.getNBT().equals(instance.getNBT()))
        {   return false;
        }
        instances.set(index, instance);
        return true;
    }

    public static Multimap<Item, InsulatorData> getInsulatorsForSlotType(Insulation.Slot slot)
    {
        return switch (slot)
        {
            case ITEM -> ConfigSettings.INSULATION_ITEMS.get();
            case ARMOR -> ConfigSettings.INSULATING_ARMORS.get();
            case CURIO -> ConfigSettings.INSULATING_CURIOS.get();
        };
    }

    /**
     * Gives a collection of all insulation that the item can grant to armor.
     * @return an IMMUTABLE list of insulation the item has.
     */
    public static List<ConfiguredInsulation> getInsulatorInsulation(Item item)
    {
        if (!ConfigSettings.INSULATION_ITEMS.get().containsKey(item))
        {   return ImmutableList.of();
        }
        return ConfigSettings.INSULATION_ITEMS.get().get(item).stream().map(InsulatorData::insulation).flatMap(Collection::stream).toList();
    }

    public static List<ConfiguredInsulation> getInsulatorInsulation(ItemStack stack)
    {   return getInsulatorInsulation(stack.getItem());
    }

    /**
     * Returns a list of {@link InsulatorData} on the item, for the given slot.<br>
     * Use {@link com.momosoftworks.coldsweat.data.codec.impl.RequirementHolder#filterValid(List, ItemStack)} to restrict the results to only valid/active insulators.
     * @param slots Filter results to only insulation applied when the item is in these slots. If omitted, gets insulation for all slots.
     * @return an IMMUTABLE list of insulation the item has.
     */
    public static List<InsulatorData> getInsulatorsForStack(ItemStack stack, Insulation.Slot... slots)
    {
        if (stack.isEmpty()) return new ArrayList<>();

        List<InsulatorData> insulators = new ArrayList<>();
        // If no slots specified, get all insulators
        if (slots.length == 0)
        {
            for (int i = 0; i < Insulation.Slot.values().length; i++)
            {   Insulation.Slot slot = Insulation.Slot.values()[i];
                insulators.addAll(getInsulatorsForStack(stack, slot));
            }
            return ImmutableList.copyOf(insulators);
        }
        // Get insulators for specified slots
        for (int i = 0; i < slots.length; i++)
        {
            Insulation.Slot slot = slots[i];
            // Get applied armor insulation
            if (slot == Insulation.Slot.ARMOR && isInsulatable(stack))
            {   insulators.addAll(getAppliedArmorInsulators(stack));
            }
            insulators.addAll(getInsulatorsForSlotType(slot).get(stack.getItem()));
        }

        return ImmutableList.copyOf(insulators);
    }

    /**
     * Returns a list of all valid insulation applied to the given armor item.<br>
     * Insulation is considered valid if its requirement passes for the given armor and entity.
     * @param armor The armor item from which to get insulation.
     * @return an IMMUTABLE list of valid insulation on the armor item
     */
    public static List<InsulatorData> getAppliedArmorInsulators(ItemStack armor)
    {   return ItemInsulationManager.getInsulationCap(armor).map(ItemInsulationCap::getInsulators).orElse(List.of());
    }

    /**
     * Gathers a list of modifiers for the given attribute that are on this stack, from its insulation
     * @param operation Optional. Filters the output to only include modifiers with the given operation.
     * @param owner Optional. The entity wearing the item. This will be used to check the validity of the insulation before its modifiers are added to the list.
     */
    public static List<AttributeModifier> getArmorInsulationAttributes(ItemStack stack, Holder<Attribute> attribute, @Nullable AttributeModifier.Operation operation, @Nullable Entity owner)
    {
        List<AttributeModifier> modifiers = new ArrayList<>();
        if (!givesInsulation(stack)) return modifiers;
        LivingEntity entity = owner instanceof LivingEntity living ? living : null;
        for (InsulationContext context : getArmorInsulationContexts(stack, entity))
        {
            if (!context.isActive()) continue;
            context.getAttributeModifiers().get(attribute).stream()
                   .filter(mod -> operation == null || mod.operation() == operation)
                   .forEach(modifiers::add);
        }
        return modifiers;
    }

    /**
     * @return Contexts for the given insulators, using the item's own instances where it has them, and new instances otherwise
     */
    public static List<InsulationContext> getTooltipContexts(ItemStack stack, Collection<InsulatorData> insulators, @Nullable LivingEntity entity)
    {
        List<InsulationContext> contexts = new ArrayList<>();
        Set<InsulatorData> listed = Collections.newSetFromMap(new IdentityHashMap<>());
        listed.addAll(insulators);
        Set<InsulatorData> covered = Collections.newSetFromMap(new IdentityHashMap<>());
        for (InsulationContext context : getArmorInsulationContexts(stack, entity))
        {
            InsulatorData parent = context.insulation().getInsulatorParent();
            if (listed.contains(parent))
            {   contexts.add(context);
                covered.add(parent);
            }
        }
        for (InsulatorData insulator : insulators)
        {
            if (!covered.contains(insulator))
            {   contexts.addAll(insulator.createTooltipContexts(entity, stack, null));
            }
        }
        return contexts;
    }

    public static List<InsulationContext> getArmorInsulationContexts(ItemStack stack, @Nullable LivingEntity entity)
    {
        List<InsulationContext> contexts = new ArrayList<>();
        addContexts(contexts, entity, stack, null, null);
        return contexts;
    }

    /**
     * Gets all attribute modifiers for the given attribute that this item has, provided it is in the given slot. This includes modifiers from the item itself and from its insulation.
     */
    public static List<AttributeModifier> getAttributeModifiersForSlot(ItemStack stack, Holder<Attribute> attribute, EquipmentSlot slot, @Nullable AttributeModifier.Operation operation, @Nullable Entity owner)
    {
        List<AttributeModifier> modifiers = new ArrayList<>((operation != null
                                                             ? ItemStackHelper.getAttributeModifiers(stack, slot)
                                                                              .filter(entry -> entry.attribute().equals(Holder.direct(attribute)))
                                                                              .filter(entry -> entry.modifier().operation() == operation)
                                                             : ItemStackHelper.getAttributeModifiers(stack, slot)
                                                                              .filter(entry -> entry.attribute().equals(Holder.direct(attribute))))
                                                             .map(ItemAttributeModifiers.Entry::modifier)
                                                             .toList());
        modifiers.addAll(getArmorInsulationAttributes(stack, attribute, operation, owner));
        return modifiers;
    }

    public static List<AttributeModifier> getAttributeModifiersForSlot(ItemStack stack, Holder<Attribute> attribute, EquipmentSlot slot)
    {   return getAttributeModifiersForSlot(stack, attribute, slot, null, null);
    }
}
