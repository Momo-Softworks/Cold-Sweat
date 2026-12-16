package com.momosoftworks.coldsweat.common.event;

import com.mojang.datafixers.util.Pair;
import com.momosoftworks.coldsweat.util.entity.EntityHelper;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.event.core.registry.RegisterInsulationBehaviorsEvent;
import com.momosoftworks.coldsweat.api.event.vanilla.ItemBreakEvent;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.api.insulation.InsulationBehavior;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.common.capability.handler.EntityTempManager;
import com.momosoftworks.coldsweat.common.capability.handler.ItemInsulationManager;
import com.momosoftworks.coldsweat.common.capability.insulation.ItemInsulationCap;
import com.momosoftworks.coldsweat.core.init.ModItems;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulationTypeData;
import com.momosoftworks.coldsweat.util.math.SidedMappedCache;
import com.momosoftworks.coldsweat.util.world.WorldHelper;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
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
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;

@EventBusSubscriber
public class ProcessEquipmentInsulation
{
    private static final Map<LivingEntity, Map<Identifier, AppliedModifier>> APPLIED_MODIFIERS = new WeakHashMap<>();
    private static final SidedMappedCache<LivingEntity, Map<String, InsulationContext>> ACTIVE_INSTANCES = new SidedMappedCache<>(entity -> Map.of(), LivingEntity::isRemoved);

    private record AppliedModifier(Holder<Attribute> attribute, AttributeModifier modifier)
    {
        boolean isEquivalent(AppliedModifier other)
        {   return attribute.equals(other.attribute)
                && modifier.amount() == other.modifier.amount()
                && modifier.operation() == other.modifier.operation();
        }
    }

    @SubscribeEvent
    public static void tickArmorInsulation(PlayerTickEvent.Post event)
    {
        Player player = event.getEntity();
        if (player.tickCount % 20 != 0)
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
            for (ItemStack armorStack : EntityHelper.getArmorItems(player))
            {
                if (!armorStack.has(DataComponents.EQUIPPABLE)) continue;
                int slots = ItemInsulationManager.getInsulationSlots(armorStack);
                popExtraInsulation(armorStack, player);
                // Used for tracking "fully_insulated" advancement
                if (slots > 0 && ItemInsulationManager.getSewnSlotsFilled(armorStack) >= slots)
                {   fullyInsulatedSlots++;
                }
            }

            // Award advancement for full insulation
            if (fullyInsulatedSlots >= 4 && serverPlayer.level().getServer() != null)
            {
                AdvancementHolder advancement = serverPlayer.level().getServer().getAdvancements().get(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "full_insulation"));
                if (advancement != null)
                {   serverPlayer.getAdvancements().award(advancement, "requirement");
                }
            }
        }
    }

    @SubscribeEvent
    public static void tickMobInsulation(EntityTickEvent.Pre event)
    {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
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
        List<InsulationContext> unequipped = new ArrayList<>();

        // Equip/unequip behaviors
        for (InsulationContext context : previous.values())
        {
            if (active.values().stream().noneMatch(context::isSameInstance))
            {   runBehaviors(context, behavior -> behavior.onUnequip(context));
                unequipped.add(context);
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

        // Save changed instance data to the items, which syncs it to clients
        for (InsulationContext context : unequipped)
        {   ItemInsulationManager.saveInstance(context);
        }
        for (InsulationContext context : active.values())
        {   ItemInsulationManager.saveInstance(context);
        }
        updateModifiers(entity, active);
    }

    public static void runBehaviors(InsulationContext context, Consumer<InsulationBehavior> action)
    {
        Identifier type = context.insulation().getTypeId();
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
        Identifier type = context.insulation().getTypeId();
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
                ItemInsulationManager.saveInstance(context);
            }
        }
    }

    private static void updateModifiers(LivingEntity entity, Map<String, InsulationContext> active)
    {
        Map<Identifier, AppliedModifier> previous = APPLIED_MODIFIERS.getOrDefault(entity, Map.of());
        Map<Identifier, AppliedModifier> current = new HashMap<>();
        for (InsulationContext context : active.values())
        {
            context.getAttributeModifiers().getMap().forEach((attribute, modifier) ->
            {   current.put(modifier.id(), new AppliedModifier(attribute, modifier));
            });
        }

        // Remove modifiers that are gone or changed
        previous.forEach((id, applied) ->
        {
            AppliedModifier replacement = current.get(id);
            if (replacement == null || !replacement.isEquivalent(applied))
            {
                AttributeInstance instance = entity.getAttribute(applied.attribute());
                if (instance != null)
                {   instance.removeModifier(id);
                }
            }
        });
        // Add modifiers that are new or changed
        current.forEach((id, applied) ->
        {
            AppliedModifier existing = previous.get(id);
            AttributeInstance instance = entity.getAttribute(applied.attribute());
            if (instance != null && (existing == null || !existing.isEquivalent(applied) || instance.getModifier(id) == null))
            {
                if (instance.getModifier(id) != null)
                {   instance.removeModifier(id);
                }
                instance.addTransientModifier(applied.modifier());
            }
        });
        APPLIED_MODIFIERS.put(entity, current);
    }

    private static void popExtraInsulation(ItemStack armorStack, Player player)
    {
        Optional<ItemInsulationCap> icap = ItemInsulationManager.getInsulationCap(armorStack);
        if (icap.isEmpty()) return;
        ItemInsulationCap cap = icap.get();
        int maxSlots = ItemInsulationManager.getInsulationSlots(armorStack);
        if (ItemInsulationManager.getSlotsFilled(armorStack) <= maxSlots || cap.insulation().isEmpty())
        {   return;
        }
        WorldHelper.playEntitySound(SoundEvents.ITEM_FRAME_REMOVE_ITEM, player, SoundSource.PLAYERS, 1.0F, 1.0F);
        while (ItemInsulationManager.getSlotsFilled(armorStack) > maxSlots && !cap.insulation().isEmpty())
        {
            int last = cap.insulation().size() - 1;
            Pair<ItemStack, List<Insulation>> removed = cap.getInsulation().get(last);
            for (Insulation insulation : removed.getSecond())
            {
                InsulationContext context = new InsulationContext(player, armorStack, removed.getFirst(), player.getEquipmentSlotForItem(armorStack), insulation);
                runBehaviors(context, behavior -> behavior.onRemoved(context));
            }
            ItemStack removedItem = cap.getInsulationItem(last);
            cap = cap.removeInsulationItem(last);
            ItemInsulationManager.setInsulationCap(armorStack, cap);
            WorldHelper.entityDropItem(player, removedItem);
        }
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
                for (int i = 0; i < cap.insulation().size(); i++)
                {
                    ItemEntity itemEntity = WorldHelper.entityDropItem(entity, cap.getInsulationItem(i));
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
    public static void applyDamageMultipliers(LivingIncomingDamageEvent event)
    {
        double multiplier = getDamageMultiplier(event.getEntity(), event.getSource());
        // Cancel fully negated damage early, preventing the hurt animation and knockback
        if (multiplier <= 0)
        {   event.setCanceled(true);
        }
        else if (multiplier != 1)
        {   event.setAmount((float) (event.getAmount() * multiplier));
        }
    }

    // Runs after damage multipliers
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void runDamageBehaviors(LivingIncomingDamageEvent event)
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
    public static void onDamageTaken(LivingIncomingDamageEvent event)
    {
        DamageSource source = event.getSource();
        if (source.is(DamageTypes.HOT_FLOOR) && event.getEntity().getItemBySlot(EquipmentSlot.FEET).is(ModItems.HOGLIN_BOOTS))
        {   event.setCanceled(true);
        }
    }
}
