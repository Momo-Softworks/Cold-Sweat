package com.momosoftworks.coldsweat.common.capability.handler;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.Multimap;
import com.mojang.datafixers.util.Pair;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.ConfiguredInsulation;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.compat.CompatManager;
import com.momosoftworks.coldsweat.data.codec.impl.RequirementHolder;
import com.momosoftworks.coldsweat.common.capability.ModCapabilities;
import com.momosoftworks.coldsweat.common.capability.SidedCapabilityCache;
import com.momosoftworks.coldsweat.common.capability.insulation.IInsulatableCap;
import com.momosoftworks.coldsweat.common.capability.insulation.ItemInsulationCap;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import com.momosoftworks.coldsweat.data.codec.configuration.ItemInsulationSlotsData;
import net.minecraft.entity.LivingEntity;
import net.minecraft.nbt.INBT;
import com.momosoftworks.coldsweat.util.TypedField;
import net.minecraft.enchantment.IArmorVanishable;
import net.minecraft.entity.Entity;
import net.minecraft.entity.MobEntity;
import net.minecraft.entity.ai.attributes.Attribute;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.inventory.EquipmentSlotType;
import net.minecraft.inventory.container.Container;
import net.minecraft.inventory.container.IContainerListener;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.Direction;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.*;
import java.util.stream.Collectors;

public class ItemInsulationManager
{
    public static SidedCapabilityCache<IInsulatableCap, ItemStack> CAP_CACHE = new SidedCapabilityCache<>(() -> ModCapabilities.ITEM_INSULATION);

    @Mod.EventBusSubscriber
    public static class Events
    {
        @SubscribeEvent
        public static void attachCapabilityToItemHandler(AttachCapabilitiesEvent<ItemStack> event)
        {
            ItemStack stack = event.getObject();
            if (givesInsulation(stack))
            {
                // Make a new capability instance to attach to the item
                ItemInsulationCap itemInsulationCap = new ItemInsulationCap(stack);
                // Optional that holds the capability instance
                LazyOptional<IInsulatableCap> capOptional = LazyOptional.of(() -> itemInsulationCap);
                Capability<IInsulatableCap> capability = ModCapabilities.ITEM_INSULATION;

                ICapabilityProvider provider = new ICapabilitySerializable<CompoundNBT>()
                {
                    @Nonnull
                    @Override
                    public <T> LazyOptional<T> getCapability(@Nonnull Capability<T> cap, @Nullable Direction direction)
                    {
                        // If the requested cap is the insulation cap, return the insulation cap
                        if (cap == capability)
                        {   return capOptional.cast();
                        }
                        return LazyOptional.empty();
                    }

                    @Override
                    public CompoundNBT serializeNBT()
                    {   return itemInsulationCap.serializeNBT();
                    }

                    @Override
                    public void deserializeNBT(CompoundNBT nbt)
                    {   itemInsulationCap.deserializeNBT(nbt);
                    }
                };

                // Attach the capability to the item
                event.addCapability(new ResourceLocation(ColdSweat.MOD_ID, "item_insulation"), provider);
            }
        }

        @SubscribeEvent
        public static void handleInventoryOpen(PlayerContainerEvent event)
        {   event.getPlayer().getPersistentData().putBoolean("InventoryOpen", event instanceof PlayerContainerEvent.Open);
        }

        @SubscribeEvent
        public static void clearCachePeriodically(TickEvent.WorldTickEvent event)
        {
            if (event.phase == TickEvent.Phase.END && event.world.getGameTime() % 200 == 0)
            {   CAP_CACHE.clear();
            }
        }

        static IContainerListener INSULATION_LISTENER = new IContainerListener()
        {
            @Override
            public void slotChanged(Container sendingContainer, int slot, ItemStack stack)
            {
                ItemStack containerStack = sendingContainer.getSlot(slot).getItem();
                getInsulationCap(containerStack).ifPresent(cap ->
                {
                    // Serialize insulation for syncing to client
                    if (containerStack.getTag() != null) containerStack.getTag().remove("Insulation");
                    syncInsulationToStack(containerStack, cap);
                });
            }

            @Override
            public void refreshContainer(Container pContainerToSend, NonNullList<ItemStack> pItemsList)
            {}

            @Override
            public void setContainerData(Container pContainer, int pVarToUpdate, int pNewValue)
            {}
        };

        @SubscribeEvent
        public static void onContainerOpen(PlayerContainerEvent.Open event)
        {   event.getContainer().addSlotListener(INSULATION_LISTENER);
        }

        static final TypedField<List<IContainerListener>> SLOT_LISTENERS = TypedField.of(ObfuscationReflectionHelper.findField(Container.class, "field_75149_d"));
        static
        {   SLOT_LISTENERS.field().setAccessible(true);
        }
        @SubscribeEvent
        public static void onContainerClose(PlayerContainerEvent.Close event)
        {
            SLOT_LISTENERS.get(event.getContainer()).remove(INSULATION_LISTENER);
            event.getContainer().broadcastChanges();
        }
    }

    public static LazyOptional<IInsulatableCap> getInsulationCap(ItemStack stack)
    {
        if (givesInsulation(stack))
        {
            LazyOptional<IInsulatableCap> cap = CAP_CACHE.get(stack);
            if (cap.isPresent()) return cap;
            else return LazyOptional.of(() -> new ItemInsulationCap(stack));
        }
        return LazyOptional.empty();
    }

    /**
     * @return The item's insulation cap, or a temporary one read from its NBT if it has none
     */
    public static IInsulatableCap getOrParseInsulationCap(ItemStack stack)
    {   return getInsulationCap(stack).resolve().orElseGet(() -> new ItemInsulationCap(stack));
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
            else return ConfigSettings.INSULATION_SLOTS.get().getSlots(MobEntity.getEquipmentSlotForItem(stack), stack);
        }
        else return 0;
    }

    /**
     * Checks if the item is allowed to receive insulation from sewing.<br>
     * The item must be equipable and not have any built-in insulation.
     */
    public static boolean isInsulatable(ItemStack stack)
    {
        return stack.getItem() instanceof IArmorVanishable
            && !ConfigSettings.INSULATION_BLACKLIST.get().contains(stack.getItem())
            && getInsulatorInsulation(stack).isEmpty();
    }

    public static int getSlotsFilled(ItemStack armor)
    {
        int slots = getInsulatorsForItem(armor, Insulation.Slot.ARMOR).stream().mapToInt(InsulatorData::slots).sum();
        slots += getSewnSlotsFilled(armor);
        return slots;
    }

    public static int getSewnSlotsFilled(ItemStack armor)
    {
        if (!isInsulatable(armor)) return 0;
        return getInsulationCap(armor).map(cap -> cap.getInsulators().stream().mapToInt(InsulatorData::slots).sum()).orElse(0);
    }

    public static List<InsulatorData> getInsulatorsForItem(ItemStack stack, Insulation.Slot slot)
    {
        if (stack.isEmpty()) return Arrays.asList();
        return RequirementHolder.filterValid(new ArrayList<>(getInsulatorsForSlotType(slot).get(stack.getItem())), stack);
    }

    /**
     * Includes instances with unmet requirements (see {@link InsulationContext#isActive()}).
     * @return The entity's equipped insulation
     */
    public static List<InsulationContext> getInsulationContexts(LivingEntity entity)
    {
        List<InsulationContext> contexts = new ArrayList<>();
        for (EquipmentSlotType slot : EquipmentSlotType.values())
        {
            if (slot.getType() == EquipmentSlotType.Group.ARMOR)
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
    public static List<InsulationContext> getInsulationContexts(LivingEntity entity, EquipmentSlotType slot)
    {
        List<InsulationContext> contexts = new ArrayList<>();
        ItemStack armor = entity.getItemBySlot(slot);
        if (!armor.isEmpty())
        {   addContexts(contexts, entity, armor, slot, Insulation.Slot.ARMOR);
        }
        return contexts;
    }

    // A null slotType includes insulation for all slot types
    private static void addContexts(List<InsulationContext> contexts, LivingEntity entity, ItemStack holder, @Nullable EquipmentSlotType slot, @Nullable Insulation.Slot slotType)
    {
        getInsulationCap(holder).ifPresent(cap ->
        {
            for (Insulation insulation : slotType == null ? cap.getBuiltinInsulation() : cap.getBuiltinInsulation(slotType))
            {   contexts.add(new InsulationContext(entity, holder, null, slot, insulation));
            }
            // Sewn insulation only applies to armor
            if (slotType == Insulation.Slot.CURIO) return;
            for (Pair<ItemStack, List<Insulation>> pair : cap.getInsulation())
            {
                for (Insulation insulation : pair.getSecond())
                {   contexts.add(new InsulationContext(entity, holder, pair.getFirst(), slot, insulation));
                }
            }
        });
    }

    /**
     * Copies changed insulation data into the item's NBT, to sync it to clients.
     */
    public static void syncInsulationToStack(ItemStack stack, IInsulatableCap cap)
    {
        CompoundNBT serialized = cap.serializeNBT();
        for (String key : Arrays.asList(ItemInsulationCap.INSULATION_KEY, ItemInsulationCap.BUILTIN_INSULATION_KEY))
        {
            CompoundNBT tag = stack.getTag();
            INBT value = serialized.get(key);
            if (value == null)
            {
                if (tag != null && tag.contains(key))
                {   tag.remove(key);
                    if (tag.isEmpty()) stack.setTag(null);
                }
            }
            else if (tag == null || !value.equals(tag.get(key)))
            {   stack.getOrCreateTag().put(key, value);
            }
        }
    }

    public static Multimap<Item, InsulatorData> getInsulatorsForSlotType(Insulation.Slot slot)
    {
        switch (slot)
        {
            case ITEM : return ConfigSettings.INSULATION_ITEMS.get();
            case ARMOR : return ConfigSettings.INSULATING_ARMORS.get();
            case CURIO : return ConfigSettings.INSULATING_CURIOS.get();
        }
        return HashMultimap.create();
    }

    /**
     * Gives a collection of all insulation that the item can grant to armor.
     * @return an IMMUTABLE list of insulation the item has.
     */
    public static List<ConfiguredInsulation> getInsulatorInsulation(ItemStack stack)
    {
        if (!ConfigSettings.INSULATION_ITEMS.get().containsKey(stack.getItem()))
        {   return ImmutableList.of();
        }
        return ConfigSettings.INSULATION_ITEMS.get().get(stack.getItem()).stream().map(InsulatorData::insulation).flatMap(Collection::stream).collect(Collectors.toList());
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
            {
                getInsulationCap(stack).ifPresent(cap ->
                {   insulators.addAll(getAppliedArmorInsulators(stack));
                });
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
    {   return ItemInsulationManager.getInsulationCap(armor).map(IInsulatableCap::getInsulators).orElse(Arrays.asList());
    }

    /**
     * Gathers a list of modifiers for the given attribute that are on this stack, from its insulation
     * @param operation Optional. Filters the output to only include modifiers with the given operation.
     * @param owner Optional. The entity wearing the item. This will be used to check the validity of the insulation before its modifiers are added to the list.
     */
    public static List<AttributeModifier> getArmorInsulationAttributes(ItemStack stack, Attribute attribute, @Nullable AttributeModifier.Operation operation, @Nullable Entity owner)
    {
        List<AttributeModifier> modifiers = new ArrayList<>();
        if (!givesInsulation(stack)) return modifiers;
        LivingEntity entity = owner instanceof LivingEntity ? ((LivingEntity) owner) : null;
        for (InsulationContext context : getArmorInsulationContexts(stack, entity))
        {
            if (!context.isActive()) continue;
            context.getAttributeModifiers().get(attribute).stream()
                   .filter(mod -> operation == null || mod.getOperation() == operation)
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
    public static List<AttributeModifier> getAttributeModifiersForSlot(ItemStack stack, Attribute attribute, EquipmentSlotType slot, @Nullable AttributeModifier.Operation operation, @Nullable Entity owner)
    {
        List<AttributeModifier> modifiers = new ArrayList<>(operation != null
                                                  ? stack.getAttributeModifiers(slot).get(attribute)
                                                         .stream()
                                                         .filter(mod -> mod.getOperation() == operation)
                                                         .collect(Collectors.toList())
                                                  : stack.getAttributeModifiers(slot).get(attribute));
        modifiers.addAll(getArmorInsulationAttributes(stack, attribute, operation, owner));
        return modifiers;
    }

    public static List<AttributeModifier> getAttributeModifiersForSlot(ItemStack stack, Attribute attribute, EquipmentSlotType slot)
    {   return getAttributeModifiersForSlot(stack, attribute, slot, null, null);
    }
}
