package com.momosoftworks.coldsweat.common.container;

import com.mojang.datafixers.util.Pair;
import com.momosoftworks.coldsweat.api.event.common.insulation.InsulateItemEvent;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.common.capability.handler.ItemInsulationManager;
import com.momosoftworks.coldsweat.common.capability.insulation.IInsulatableCap;
import com.momosoftworks.coldsweat.common.event.ProcessEquipmentInsulation;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.core.advancement.trigger.ModAdvancementTriggers;
import com.momosoftworks.coldsweat.core.init.ContainerInit;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import com.momosoftworks.coldsweat.util.registries.ModBlocks;
import com.momosoftworks.coldsweat.util.world.WorldHelper;
import net.minecraft.block.BlockState;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.IArmorVanishable;
import net.minecraft.entity.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.inventory.container.AbstractRepairContainer;
import net.minecraft.inventory.container.ContainerType;
import net.minecraft.inventory.container.Slot;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.Tags;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Map;

public class SewingContainer extends AbstractRepairContainer
{
    protected boolean quickMoving = false;
    // Sewn insulators on the armor before the result was created; later ones are new
    protected int sewnBefore = 0;
    protected PlayerInventory playerInventory;

    public SewingContainer(int containerId, PlayerInventory inventory)
    {   this(ContainerInit.SEWING_CONTAINER_TYPE.get(), containerId, inventory, IWorldPosCallable.NULL);
    }

    public SewingContainer(int i, PlayerInventory inventory, PacketBuffer friendlyByteBuf)
    {   this(i, inventory);
    }

    public SewingContainer(ContainerType<?> menuType, int containerId, PlayerInventory inventory, IWorldPosCallable chunkAccess)
    {
        super(menuType, containerId, inventory, chunkAccess);
        this.playerInventory = inventory;

        this.slots.set(0, new Slot(this.inputSlots, 0, 43, 26)
        {
            {   this.index = 0;
            }
            public boolean mayPlace(ItemStack stack)
            {   return ItemInsulationManager.isInsulatable(stack);
            }
        });
        this.slots.set(1, new Slot(this.inputSlots, 1, 43, 53)
        {
            {   this.index = 1;
            }
            public boolean mayPlace(ItemStack stack)
            {
                return ConfigSettings.INSULATION_ITEMS.get().containsKey(stack.getItem())
                    || Tags.Items.SHEARS.contains(stack.getItem());
            }
        });
        this.slots.set(2, new Slot(this.resultSlots, 2, 121, 39)
        {
            {   this.index = 2;
            }
            public boolean mayPlace(ItemStack stack)
            {   return false;
            }
            public boolean mayPickup(PlayerEntity player)
            {   return SewingContainer.this.mayPickup(player, this.hasItem());
            }
            public ItemStack onTake(PlayerEntity player, ItemStack stack)
            {   return SewingContainer.this.onTake(player, stack);
            }
        });
    }

    public int getResultSlot()
    {   return 2;
    }

    public ItemStack getItem(int index)
    {   return this.getSlot(index).getItem();
    }

    public void growItem(int index, int amount)
    {
        ItemStack stack = this.getItem(index);
        stack.grow(amount);
        this.setItem(index, stack);
    }

    @Override
    protected boolean mayPickup(PlayerEntity player, boolean hasStack)
    {   return true;
    }

    /**
     * Calculates the result of taking the output item.<br>
     * <br>
     * Sewing: Takes ingredients from input slots<br>
     * Shearing: Removes insulator(s) from the armor item
     */
    @Override
    protected ItemStack onTake(PlayerEntity player, ItemStack stack)
    {
        ItemStack input1 = this.getItem(0);
        ItemStack input2 = this.getItem(1);

        // If insulation is being removed
        if (isRemovingInsulation())
        {
            ItemInsulationManager.getInsulationCap(input1).ifPresent(cap ->
            {
                if (!cap.getInsulation().isEmpty())
                {   // Damage shears
                    if (!player.abilities.instabuild)
                    {   input2.hurtAndBreak(1, player, item -> {});
                    }

                    // Remove the last insulation item added
                    Pair<ItemStack, List<Insulation>> removed = cap.getInsulation().get(cap.getInsulation().size() - 1);
                    if (!player.level.isClientSide)
                    {
                        for (Insulation insulation : removed.getSecond())
                        {
                            InsulationContext context = new InsulationContext(player, input1, removed.getFirst(), null, insulation);
                            ProcessEquipmentInsulation.runBehaviors(context, behavior -> behavior.onRemoved(context));
                        }
                    }
                    cap.removeInsulationItem(removed.getFirst());
                    // Play shear sound
                    WorldHelper.playEntitySound(SoundEvents.SHEEP_SHEAR, player, SoundCategory.PLAYERS, 0.8F, 1.0F);
                }
            });
            this.createResult();
            this.broadcastChanges();
        }
        // If insulation is being added
        else if (ItemInsulationManager.isInsulatable(stack))
        {
            if (!quickMoving)
            {
                this.growItem(0, -1);
                this.growItem(1, -1);
                this.runAppliedBehaviors(player, stack);
            }
            // Play insulation sound
            WorldHelper.playEntitySound(SoundEvents.LLAMA_SWAG, player, SoundCategory.BLOCKS, 0.5f, 1f);

            // Trigger advancement criteria
            if (player instanceof ServerPlayerEntity)
                ModAdvancementTriggers.ARMOR_INSULATED.trigger(((ServerPlayerEntity) player), input1, input2);
        }

        // Get equip sound for the armor item
        if (stack.getItem() instanceof ArmorItem)
        {   SoundEvent equipSound = ((ArmorItem) stack.getItem()).getMaterial().getEquipSound();
            WorldHelper.playEntitySound(equipSound, player, SoundCategory.BLOCKS, 1f, 1f);
        }
        this.createResult();
        return stack;
    }

    @Override
    protected boolean isValidBlock(BlockState state)
    {   return state.is(ModBlocks.SEWING_TABLE);
    }

    /**
     * Creates the result (output item) from the input items.<br>
     * <br>
     * Sewing: Outputs the armor item + the insulator<br>
     * Shearing: Outputs the last-applied insulator on the armor piece
     */
    @Override
    public void createResult()
    {
        if (this.quickMoving) return;
        ItemStack wearableItem = this.getItem(0);
        ItemStack insulatorItem = this.getItem(1);

        // If either input slot is taken, remove the result
        if (wearableItem.isEmpty() || insulatorItem.isEmpty() || !ItemInsulationManager.isInsulatable(wearableItem))
        {   this.setItem(this.getResultSlot(), ItemStack.EMPTY);
            return;
        }

        if (ItemInsulationManager.isInsulatable(wearableItem))
        {
            // Shears are used to remove insulation
            if (isRemovingInsulation())
            {
                ItemInsulationManager.getInsulationCap(wearableItem).ifPresent(cap ->
                {
                    if (!cap.getInsulation().isEmpty())
                    {   this.setItem(this.getResultSlot(), cap.getInsulationItem(cap.getInsulation().size() - 1).copy());
                    }
                    else this.setItem(this.getResultSlot(), ItemStack.EMPTY);
                });
            }
            // Item is for insulation
            else if (!ConfigSettings.INSULATION_ITEMS.get().get(insulatorItem.getItem()).isEmpty()
            && (!(insulatorItem.getItem() instanceof IArmorVanishable) || MobEntity.getEquipmentSlotForItem(wearableItem) == MobEntity.getEquipmentSlotForItem(insulatorItem)))
            {
                ItemStack processed = wearableItem.copy();
                this.sewnBefore = ItemInsulationManager.getInsulationCap(wearableItem).map(cap -> cap.getInsulation().size()).orElse(0);
                if (insulateArmorItem(processed, insulatorItem))
                {
                    // Serialize insulation data for client syncing
                    ItemInsulationManager.getInsulationCap(wearableItem).ifPresent(cap ->
                    {   processed.getOrCreateTag().merge(cap.serializeNBT());
                    });
                    // Set slot to result
                    this.setItem(this.getResultSlot(), processed);
                }
                else this.setItem(this.getResultSlot(), ItemStack.EMPTY);
            }
        }
    }

    /**
     * Tries to apply the given insulator to the armor item.<br>
     * Fails if the
     * @param armorItem
     * @param insulatorItem
     * @return
     */
    private boolean insulateArmorItem(ItemStack armorItem, ItemStack insulatorItem)
    {
        if (!ItemInsulationManager.isInsulatable(armorItem)) return false;

        InsulateItemEvent insulateEvent = new InsulateItemEvent(armorItem, insulatorItem, this.player);
        MinecraftForge.EVENT_BUS.post(insulateEvent);
        if (insulateEvent.isCanceled())
        {   return false;
        }
        insulatorItem = insulateEvent.getInsulator();

        IInsulatableCap insulCap = ItemInsulationManager.getInsulationCap(armorItem).orElseThrow(() -> new IllegalStateException(String.format("Item %s does not have insulation capability", armorItem)));
        ItemStack insulator = insulatorItem.copy();
        insulator.setCount(1);
        // Prevent exceeding the armor item's insulation capacity
        if (!insulCap.canAddInsulationItem(armorItem, insulator))
        {   return false;
        }
        for (InsulatorData insulatorData : ItemInsulationManager.getInsulatorsForItem(insulator, Insulation.Slot.ITEM))
        {
            for (InsulationContext context : insulatorData.createTooltipContexts(this.player, armorItem, insulator))
            {
                if (!ProcessEquipmentInsulation.testBehaviors(context, behavior -> behavior.canApply(context)))
                {   return false;
                }
            }
        }

        insulCap.addInsulationItem(insulator);

        // Transfer enchantments
        if (armorItem.isEnchantable())
        {
            Map<Enchantment, Integer> armorEnch = EnchantmentHelper.getEnchantments(armorItem);
            insulator.getEnchantmentTags().removeIf(nbt ->
            {
                CompoundNBT enchantTag = ((CompoundNBT) nbt);
                Enchantment ench = ForgeRegistries.ENCHANTMENTS.getValue(new ResourceLocation(enchantTag.getString("id")));
                if (ench == null) return false;

                if (ench.canEnchant(armorItem) && armorEnch.keySet().stream().allMatch(ench2 -> ench2.isCompatibleWith(ench)))
                {
                    armorItem.enchant(ench, enchantTag.getInt("lvl"));
                    return true;
                }
                return false;
            });
        }
        return true;
    }

    public boolean isRemovingInsulation()
    {   return Tags.Items.SHEARS.contains(this.getItem(1).getItem());
    }

    private void runAppliedBehaviors(PlayerEntity player, ItemStack armor)
    {
        if (player.level.isClientSide) return;
        ItemInsulationManager.getInsulationCap(armor).ifPresent(cap ->
        {
            List<Pair<ItemStack, List<Insulation>>> sewn = cap.getInsulation();
            for (int i = sewnBefore; i < sewn.size(); i++)
            {
                for (Insulation insulation : sewn.get(i).getSecond())
                {
                    InsulationContext context = new InsulationContext(player, armor, sewn.get(i).getFirst(), null, insulation);
                    ProcessEquipmentInsulation.runBehaviors(context, behavior -> behavior.onApplied(context));
                }
            }
            ItemInsulationManager.syncInsulationToStack(armor, cap);
        });
    }

    @Override
    public void removed(PlayerEntity player)
    {
        // Drop the contents of the input slots
        if (player instanceof ServerPlayerEntity)
        {
            ServerPlayerEntity serverPlayer = ((ServerPlayerEntity) player);
            for (int i = 0; i < this.inputSlots.getContainerSize(); i++)
            {
                ItemStack itemStack = this.getSlot(i).getItem();
                if (!itemStack.isEmpty())
                {
                    if (player.isAlive() && !serverPlayer.hasDisconnected())
                    {   player.inventory.placeItemBackInInventory(player.level, itemStack);
                    }
                    else player.drop(itemStack, true);
                }
                this.getSlot(i).set(ItemStack.EMPTY);
            }
        }
        super.removed(player);
    }

    @Override
    public ItemStack quickMoveStack(PlayerEntity player, int index)
    {
        try
        {
            if (index == this.getResultSlot() && !isRemovingInsulation())
            {
                this.quickMoving = true;
                Slot resultSlot = this.slots.get(index);
                ItemStack result = resultSlot.getItem();
                if (result.isEmpty())
                {   return result;
                }
                do
                {
                    this.growItem(0, -1);
                    this.growItem(1, -1);
                }
                while (this.insulateArmorItem(result, this.getItem(1)));
                // Before moving, which copies the result
                this.runAppliedBehaviors(player, result);
            }
        }
        finally
        {   this.quickMoving = false;
        }
        return super.quickMoveStack(player, index);
    }
}
