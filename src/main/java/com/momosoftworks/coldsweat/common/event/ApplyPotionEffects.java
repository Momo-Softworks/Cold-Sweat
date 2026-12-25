package com.momosoftworks.coldsweat.common.event;

import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.config.enums.GraceMode;
import com.momosoftworks.coldsweat.core.init.ModEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@EventBusSubscriber
public class ApplyPotionEffects
{
    @SubscribeEvent
    public static void onSpawn(EntityJoinLevelEvent event)
    {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        GraceMode setting = ConfigSettings.GRACE_SETTING.get();
        // Not kept after death, so it only blocks repeated joins
        if (setting == GraceMode.OFF || player.getPersistentData().getBooleanOr("GivenGracePeriod", false)) return;
        // Playtime is kept after death, so it's only 0 when the player is new to the world
        if (setting == GraceMode.JOIN && player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) > 0) return;

        player.getPersistentData().putBoolean("GivenGracePeriod", true);
        player.addEffect(new MobEffectInstance(ModEffects.GRACE, ConfigSettings.GRACE_LENGTH.get(), 0, false, false, true));
    }

    /**
     * Returning from the End replaces the player like a respawn does, but shouldn't give another grace period
     */
    @SubscribeEvent
    public static void onReturnFromEnd(PlayerEvent.Clone event)
    {
        if (!event.isWasDeath())
        {   event.getEntity().getPersistentData().putBoolean("GivenGracePeriod", true);
        }
    }

    @SubscribeEvent
    public static void onGoldenAppleEaten(LivingEntityUseItemEvent.Finish event)
    {
        ItemStack item = event.getItem();
        if (item.is(Items.ENCHANTED_GOLDEN_APPLE))
        {   event.getEntity().addEffect(new MobEffectInstance(ModEffects.ICE_RESISTANCE, 6000, 0));
        }
    }
}
