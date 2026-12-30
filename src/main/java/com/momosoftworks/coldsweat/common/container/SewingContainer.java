package com.momosoftworks.coldsweat.common.container;

import net.minecraft.util.Prediction;
import com.mojang.datafixers.util.Pair;
import net.minecraft.world.item.equipment.Equippable;
import com.momosoftworks.coldsweat.api.event.common.insulation.InsulateItemEvent;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.common.capability.handler.ItemInsulationManager;
import com.momosoftworks.coldsweat.common.capability.insulation.ItemInsulationCap;
import com.momosoftworks.coldsweat.common.event.ProcessEquipmentInsulation;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.core.init.ModAdvancementTriggers;
import com.momosoftworks.coldsweat.core.init.ModBlocks;
import com.momosoftworks.coldsweat.core.init.ModMenus;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import com.momosoftworks.coldsweat.util.item.ItemStackHelper;
import com.momosoftworks.coldsweat.util.world.WorldHelper;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

public class SewingContainer extends ItemCombinerMenu
{
    protected boolean quickMoving = false;
    // Sewn insulators on the armor before the result was created; later ones are new
    protected int sewnBefore = 0;
    protected Inventory playerInventory;

    public SewingContainer(int containerId, Inventory inventory)
    {   this(ModMenus.SEWING_CONTAINER_TYPE.get(), containerId, inventory, ContainerLevelAccess.NULL);
    }

    public SewingContainer(int i, Inventory inventory, FriendlyByteBuf friendlyByteBuf)
    {   this(i, inventory);
    }

    public SewingContainer(@Nullable MenuType<?> menuType, int containerId, Inventory inventory, ContainerLevelAccess chunkAccess)
    {
        super(menuType, containerId, inventory, chunkAccess, createInputSlotDefinitions());
        this.playerInventory = inventory;
    }

    private static ItemCombinerMenuSlotDefinition createInputSlotDefinitions()
    {
        return ItemCombinerMenuSlotDefinition.create()
        .withSlot(0, 43, 26, ItemInsulationManager::isInsulatable)
        .withSlot(1, 43, 53, (stack) ->
        {   return ConfigSettings.INSULATION_ITEMS.get().containsKey(stack.getItem())
                || stack.is(Tags.Items.TOOLS_SHEAR);
        })
        .withResultSlot(2, 121, 39).build();
    }

    public ItemStack getItem(int index)
    {   return this.getContainerForSlot(index).getItem(index);
    }

    public void setItem(int index, ItemStack stack)
    {   this.getContainerForSlot(index).setItem(index, stack);
    }

    protected Container getContainerForSlot(int index)
    {   return index == this.getResultSlot() ? this.resultSlots : this.inputSlots;
    }

    public void growItem(int index, int amount)
    {
        ItemStack stack = this.getItem(index);
        stack.grow(amount);
        this.setItem(index, stack);
    }

    @Override
    protected boolean mayPickup(Player player, boolean hasStack)
    {   return true;
    }

    /**
     * Calculates the result of taking the output item.<br>
     * <br>
     * Sewing: Takes ingredients from input slots<br>
     * Shearing: Removes insulator(s) from the armor item
     */
    @Override
    protected void onTake(Player player, ItemStack stack)
    {
        ItemStack input1 = this.getItem(0);
        ItemStack input2 = this.getItem(1);

        // If insulation is being removed
        if (isRemovingInsulation())
        {
            ItemInsulationManager.modifyInsulationCap(input1, cap ->
            {
                if (!cap.getInsulation().isEmpty())
                {   // Damage shears
                    if (!player.getAbilities().instabuild && player instanceof ServerPlayer serverPlayer)
                    {   input2.hurtAndBreak(1, (ServerLevel) serverPlayer.level(), serverPlayer, item -> {});
                    }
                    // Remove the last insulation item added
                    Pair<ItemStack, List<Insulation>> removed = cap.getInsulation().get(cap.getInsulation().size() - 1);
                    if (!player.level().isClientSide())
                    {
                        for (Insulation insulation : removed.getSecond())
                        {
                            InsulationContext context = new InsulationContext(player, input1, removed.getFirst(), null, insulation);
                            ProcessEquipmentInsulation.runBehaviors(context, behavior -> behavior.onRemoved(context));
                        }
                    }
                    cap = cap.removeInsulationItem(removed.getFirst());
                    // Play shear sound
                    WorldHelper.playEntitySound(SoundEvents.SHEEP_SHEAR, player, SoundSource.PLAYERS, 0.8F, 1.0F);
                }
                return cap;
            });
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
            WorldHelper.playEntitySound(SoundEvents.LLAMA_SWAG.value(), player, SoundSource.BLOCKS, 0.5f, 1f);

            // Trigger advancement criteria
            if (player instanceof ServerPlayer serverPlayer)
                ModAdvancementTriggers.ARMOR_INSULATED.value().trigger(serverPlayer, input1, input2);
        }

        // Get equip sound for the armor item
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        if (equippable != null)
        {   equippable.equipSound().ifPresent(equipSound -> WorldHelper.playEntitySound(equipSound.value(), player, SoundSource.BLOCKS, 1f, 1f));
        }
        this.createResult();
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
            && (!insulatorItem.has(DataComponents.EQUIPPABLE) || ItemStackHelper.getEquipmentSlot(wearableItem) == insulatorItem.get(DataComponents.EQUIPPABLE).slot()))
            {
                ItemStack processed = wearableItem.copy();
                this.sewnBefore = ItemInsulationManager.getInsulationCap(wearableItem).map(cap -> cap.getInsulation().size()).orElse(0);
                if (insulateArmorItem(processed, insulatorItem))
                {   // Set slot to result
                    this.setItem(this.getResultSlot(), processed);
                }
                else this.setItem(this.getResultSlot(), ItemStack.EMPTY);
            }
        }
    }

    /**
     * Tries to apply the given insulator to the armor item.<br>
     * Fails if the
     * @param armorItem The armor item to insulate
     * @param insulatorItem The insulator item to apply
     * @return True if the insulator was applied, false otherwise
     */
    private boolean insulateArmorItem(ItemStack armorItem, ItemStack insulatorItem)
    {
        if (!ItemInsulationManager.isInsulatable(armorItem)) return false;

        InsulateItemEvent insulateEvent = new InsulateItemEvent(armorItem, insulatorItem, this.player);
        NeoForge.EVENT_BUS.post(insulateEvent);
        if (insulateEvent.isCanceled())
        {   return false;
        }
        insulatorItem = insulateEvent.getInsulator();

        Optional<ItemInsulationCap> insulCap = ItemInsulationManager.getInsulationCap(armorItem);
        if (insulCap.isEmpty()) return false;
        ItemInsulationCap cap = insulCap.get();

        ItemStack insulator = insulatorItem.copy();
        insulator.setCount(1);
        // Prevent exceeding the armor item's insulation capacity
        if (!cap.canAddInsulationItem(armorItem, insulator))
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

        cap = cap.addInsulationItem(insulator);

        // Transfer enchantments
        if (armorItem.isEnchantable())
        {
            if (armorItem.has(DataComponents.ENCHANTMENTS) && insulator.has(DataComponents.ENCHANTMENTS))
            {
                ItemEnchantments.Mutable insulatorEnch = new ItemEnchantments.Mutable(ItemStackHelper.getOrCreateComponent(insulator, DataComponents.ENCHANTMENTS, () -> ItemEnchantments.EMPTY));
                insulatorEnch.removeIf(ench ->
                {
                    if (ench == null) return false;

                    if (armorItem.supportsEnchantment(ench) && ItemStackHelper.canApplyEnchantment(armorItem, ench))
                    {   armorItem.enchant(ench, insulatorEnch.getLevel(ench));
                        return true;
                    }
                    return false;
                });
            }
        }

        ItemInsulationManager.setInsulationCap(armorItem, cap);
        return true;
    }

    public boolean isRemovingInsulation()
    {
        return this.getItem(1).is(Tags.Items.TOOLS_SHEAR);
    }

    private void runAppliedBehaviors(Player player, ItemStack armor)
    {
        if (player.level().isClientSide()) return;
        List<Pair<ItemStack, List<Insulation>>> sewn = ItemInsulationManager.getInsulationCap(armor).map(ItemInsulationCap::getInsulation).orElse(List.of());
        for (int i = sewnBefore; i < sewn.size(); i++)
        {
            List<Insulation> instances = sewn.get(i).getSecond();
            for (int j = 0; j < instances.size(); j++)
            {
                InsulationContext context = new InsulationContext(player, armor, sewn.get(i).getFirst(), null, instances.get(j), InsulationContext.Position.sewn(i, j));
                ProcessEquipmentInsulation.runBehaviors(context, behavior -> behavior.onApplied(context));
                ItemInsulationManager.saveInstance(context);
            }
        }
    }

    @Override
    public void removed(Player player)
    {
        // Drop the contents of the input slots
        if (player instanceof ServerPlayer serverPlayer)
        {
            for (int i = 0; i < this.inputSlots.getContainerSize(); i++)
            {
                ItemStack itemStack = this.getSlot(i).getItem();
                if (!itemStack.isEmpty())
                {
                    if (player.isAlive() && !serverPlayer.hasDisconnected())
                    {   player.getInventory().placeItemBackInInventory(itemStack, Prediction.SERVER_ONLY);
                    }
                    else player.drop(itemStack, true, Prediction.SERVER_ONLY);
                }
            }
        }
        super.removed(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index)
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
