package com.momosoftworks.coldsweat.common.event;

import com.mojang.datafixers.util.Pair;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.api.event.core.registry.RegisterInsulationBehaviorsEvent;
import com.momosoftworks.coldsweat.api.event.vanilla.ItemBreakEvent;
import com.momosoftworks.coldsweat.api.insulation.AdaptiveInsulationBehavior;
import com.momosoftworks.coldsweat.api.insulation.InsulationBehavior;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.common.capability.handler.EntityTempManager;
import com.momosoftworks.coldsweat.common.capability.handler.ItemInsulationManager;
import com.momosoftworks.coldsweat.common.capability.insulation.IInsulatableCap;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulationTypeData;
import com.momosoftworks.coldsweat.util.math.SidedMappedCache;
import com.momosoftworks.coldsweat.util.registries.ModItems;
import com.momosoftworks.coldsweat.util.world.WorldHelper;
import net.minecraft.advancements.Advancement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;

@Mod.EventBusSubscriber
public class ProcessEquipmentInsulation
{
    private static final Map<LivingEntity, Map<UUID, AppliedModifier>> APPLIED_MODIFIERS = new WeakHashMap<>();
    private static final SidedMappedCache<LivingEntity, Map<String, InsulationContext>> ACTIVE_INSTANCES = new SidedMappedCache<>(entity -> Map.of(), LivingEntity::isRemoved);

    private record AppliedModifier(Attribute attribute, AttributeModifier modifier)
    {
        boolean isEquivalent(AppliedModifier other)
        {   return attribute == other.attribute
                && modifier.getAmount() == other.modifier.getAmount()
                && modifier.getOperation() == other.modifier.getOperation();
        }
    }

    @SubscribeEvent
    public static void tickArmorInsulation(TickEvent.PlayerTickEvent event)
    {
        Player player = event.player;
        if (event.phase != TickEvent.Phase.END || player.tickCount % 20 != 0)
        {   return;
        }
        if (player.level().isClientSide())
        {
            if (player.isLocalPlayer())
            {   updateInsulation(player, true);
            }
            return;
        }
        if (player instanceof ServerPlayer serverPlayer)
        {
            updateInsulation(player, true);

            int fullyInsulatedSlots = 0;
            for (ItemStack armorStack : player.getArmorSlots())
            {
                if (!(armorStack.getItem() instanceof ArmorItem)) continue;
                int slots = ItemInsulationManager.getInsulationSlots(armorStack);
                ItemInsulationManager.getInsulationCap(armorStack).ifPresent(cap -> popExtraInsulation(cap, armorStack, player));
                // Used for tracking "fully_insulated" advancement
                if (slots > 0 && ItemInsulationManager.getSewnSlotsFilled(armorStack) >= slots)
                {   fullyInsulatedSlots++;
                }
            }

            // Award advancement for full insulation
            if (fullyInsulatedSlots >= 4 && serverPlayer.getServer() != null)
            {
                Advancement advancement = serverPlayer.getServer().getAdvancements().getAdvancement(new ResourceLocation("cold_sweat:full_insulation"));
                if (advancement != null)
                {   serverPlayer.getAdvancements().award(advancement, "requirement");
                }
            }
        }
    }

    @SubscribeEvent
    public static void tickMobInsulation(LivingEvent.LivingTickEvent event)
    {
        LivingEntity entity = event.getEntity();
        if (entity instanceof Player || entity.level().isClientSide() || entity.tickCount % 20 != 0) return;
        if (EntityTempManager.isTemperatureEnabled(entity))
        {   updateInsulation(entity, true);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event)
    {   ACTIVE_INSTANCES.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event)
    {
        if (event.getEntity() instanceof LivingEntity entity && !(entity instanceof Player))
        {   ACTIVE_INSTANCES.remove(entity);
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event)
    {   ACTIVE_INSTANCES.removeIf(entity -> entity.level() == event.getLevel());
    }

    @SubscribeEvent
    public static void onEquipmentChanged(LivingEquipmentChangeEvent event)
    {   updateOnEquipmentChange(event.getEntity());
    }

    public static void updateOnEquipmentChange(LivingEntity entity)
    {
        if (!entity.level().isClientSide() && EntityTempManager.isTemperatureEnabled(entity))
        {   updateInsulation(entity, false);
        }
    }

    public static void updateInsulation(LivingEntity entity, boolean tickBehaviors)
    {
        boolean clientSide = entity.level().isClientSide();
        List<InsulationContext> contexts = ItemInsulationManager.getInsulationContexts(entity);
        Map<String, InsulationContext> active = new LinkedHashMap<>();
        for (InsulationContext context : contexts)
        {
            if (context.isActive())
            {   active.put(context.key(), context);
            }
        }
        Map<String, InsulationContext> previous = ACTIVE_INSTANCES.get(entity);

        // Equip/unequip behaviors
        for (InsulationContext context : previous.values())
        {
            if (active.values().stream().noneMatch(context::isSameInstance))
            {   runBehaviors(context, behavior -> behavior.onUnequip(context));
            }
        }
        for (InsulationContext context : active.values())
        {
            if (previous.values().stream().noneMatch(context::isSameInstance))
            {   runBehaviors(context, behavior -> behavior.onEquip(context));
            }
        }
        // Tick behaviors
        if (tickBehaviors)
        {
            for (InsulationContext context : active.values())
            {   runBehaviors(context, behavior -> behavior.tick(context));
            }
        }
        ACTIVE_INSTANCES.set(entity, active);
        if (clientSide) return;

        // Sync changed instance data to clients
        Set<ItemStack> holders = Collections.newSetFromMap(new IdentityHashMap<>());
        contexts.forEach(context -> holders.add(context.armor()));
        for (ItemStack holder : holders)
        {   ItemInsulationManager.getInsulationCap(holder).ifPresent(cap -> ItemInsulationManager.syncInsulationToStack(holder, cap));
        }
        updateModifiers(entity, active);
    }

    public static void runBehaviors(InsulationContext context, Consumer<InsulationBehavior> action)
    {
        ResourceLocation type = context.insulation().getTypeId();
        for (InsulationBehavior behavior : RegisterInsulationBehaviorsEvent.getBehaviors(type))
        {
            try
            {   action.accept(behavior);
            }
            catch (Exception e)
            {   ColdSweat.LOGGER.error("Error running behavior for insulation type {}", type, e);
            }
        }
    }

    /**
     * @return False if any of the insulation type's behaviors fail the check
     */
    public static boolean testBehaviors(InsulationContext context, Predicate<InsulationBehavior> check)
    {
        ResourceLocation type = context.insulation().getTypeId();
        for (InsulationBehavior behavior : RegisterInsulationBehaviorsEvent.getBehaviors(type))
        {
            try
            {   if (!check.test(behavior)) return false;
            }
            catch (Exception e)
            {   ColdSweat.LOGGER.error("Error running behavior for insulation type {}", type, e);
            }
        }
        return true;
    }

    private static void runActiveBehaviors(LivingEntity entity, Consumer<InsulationContext> action)
    {
        if (entity.level().isClientSide() || !EntityTempManager.isTemperatureEnabled(entity)) return;
        for (InsulationContext context : ItemInsulationManager.getInsulationContexts(entity))
        {
            if (context.isActive())
            {   action.accept(context);
            }
        }
    }

    private static void updateModifiers(LivingEntity entity, Map<String, InsulationContext> active)
    {
        Map<UUID, AppliedModifier> previous = APPLIED_MODIFIERS.getOrDefault(entity, Map.of());
        Map<UUID, AppliedModifier> current = new HashMap<>();
        for (InsulationContext context : active.values())
        {
            context.getAttributeModifiers().getMap().forEach((attribute, modifier) ->
            {   current.put(modifier.getId(), new AppliedModifier(attribute, modifier));
            });
        }

        // Remove modifiers that are gone or changed
        previous.forEach((uuid, applied) ->
        {
            AppliedModifier replacement = current.get(uuid);
            if (replacement == null || !replacement.isEquivalent(applied))
            {
                AttributeInstance instance = entity.getAttribute(applied.attribute());
                if (instance != null)
                {   instance.removeModifier(uuid);
                }
            }
        });
        // Add modifiers that are new or changed
        current.forEach((uuid, applied) ->
        {
            AppliedModifier existing = previous.get(uuid);
            AttributeInstance instance = entity.getAttribute(applied.attribute());
            if (instance != null && (existing == null || !existing.isEquivalent(applied) || instance.getModifier(uuid) == null))
            {
                if (instance.getModifier(uuid) != null)
                {   instance.removeModifier(uuid);
                }
                instance.addTransientModifier(applied.modifier());
            }
        });
        APPLIED_MODIFIERS.put(entity, current);
    }

    private static void popExtraInsulation(IInsulatableCap cap, ItemStack armorStack, Player player)
    {
        int maxSlots = ItemInsulationManager.getInsulationSlots(armorStack);
        if (ItemInsulationManager.getSlotsFilled(armorStack) <= maxSlots || cap.getInsulation().isEmpty())
        {   return;
        }
        WorldHelper.playEntitySound(SoundEvents.ITEM_FRAME_REMOVE_ITEM, player, SoundSource.PLAYERS, 1.0F, 1.0F);
        while (ItemInsulationManager.getSlotsFilled(armorStack) > maxSlots && !cap.getInsulation().isEmpty())
        {
            List<Pair<ItemStack, List<Insulation>>> applied = cap.getInsulation();
            Pair<ItemStack, List<Insulation>> removed = applied.get(applied.size() - 1);
            for (Insulation insulation : removed.getSecond())
            {
                InsulationContext context = new InsulationContext(player, armorStack, removed.getFirst(), LivingEntity.getEquipmentSlotForItem(armorStack), insulation);
                runBehaviors(context, behavior -> behavior.onRemoved(context));
            }
            ItemStack removedItem = cap.removeInsulationItem(removed.getFirst());
            WorldHelper.entityDropItem(player, removedItem);
        }
        ItemInsulationManager.syncInsulationToStack(armorStack, cap);
    }

    @SubscribeEvent
    public static void onArmorBroken(ItemBreakEvent event)
    {
        ItemStack stack = event.getItemStack();
        LivingEntity entity = event.getEntity();
        if (ItemInsulationManager.isInsulatable(stack))
        {
            ItemInsulationManager.getInsulationCap(stack).ifPresent(cap ->
            {
                for (Pair<ItemStack, List<Insulation>> applied : cap.getInsulation())
                {
                    ItemEntity itemEntity = WorldHelper.entityDropItem(entity, applied.getFirst());
                    itemEntity.setPickUpDelay(8);
                }
            });
        }
    }

    public static double getDamageMultiplier(LivingEntity entity, DamageSource source)
    {
        if (entity.level().isClientSide() || !EntityTempManager.isTemperatureEnabled(entity))
        {   return 1;
        }
        double multiplier = 1;
        for (InsulationContext context : ItemInsulationManager.getInsulationContexts(entity))
        {
            Optional<InsulationTypeData> type = context.insulation().getType();
            if (type.isEmpty() || type.get().damageMultipliers().isEmpty() || !context.isActive()) continue;
            multiplier += type.get().getDamageMultiplierOffset(source, context.getSources(), context.insulation().getAmount());
        }
        return multiplier;
    }

    @SubscribeEvent
    public static void cancelNegatedDamage(LivingAttackEvent event)
    {
        // Cancel fully negated damage early, preventing the hurt animation and knockback
        if (getDamageMultiplier(event.getEntity(), event.getSource()) <= 0)
        {   event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void applyDamageMultipliers(LivingHurtEvent event)
    {
        double multiplier = getDamageMultiplier(event.getEntity(), event.getSource());
        if (multiplier != 1)
        {   event.setAmount((float) (event.getAmount() * Math.max(0, multiplier)));
        }
    }

    // Runs after damage multipliers
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void runDamageBehaviors(LivingHurtEvent event)
    {
        runActiveBehaviors(event.getEntity(), context -> runBehaviors(context, behavior -> behavior.onDamage(context, event)));
        if (event.getSource().getEntity() instanceof LivingEntity attacker)
        {   runActiveBehaviors(attacker, context -> runBehaviors(context, behavior -> behavior.onAttack(context, event)));
        }
    }

    @SubscribeEvent
    public static void runDeathBehaviors(LivingDeathEvent event)
    {   runActiveBehaviors(event.getEntity(), context -> runBehaviors(context, behavior -> behavior.onDeath(context, event)));
    }

    /**
     * Prevent damage by magma blocks if the player has hoglin hooves
     */
    @SubscribeEvent
    public static void onDamageTaken(LivingAttackEvent event)
    {
        DamageSource source = event.getSource();
        if (source.is(DamageTypes.HOT_FLOOR) && event.getEntity().getItemBySlot(EquipmentSlot.FEET).is(ModItems.HOGLIN_BOOTS))
        {   event.setCanceled(true);
        }
    }
}
