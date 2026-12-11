package com.momosoftworks.coldsweat.common.event;

import com.momosoftworks.coldsweat.api.temperature.effect.TempEffect;
import com.momosoftworks.coldsweat.api.temperature.effect.TempEffectType;
import com.momosoftworks.coldsweat.common.capability.handler.EntityTempManager;
import com.momosoftworks.coldsweat.common.capability.temperature.ITemperatureCap;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.codec.configuration.TempEffectsData;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.entity.LivingEntity;
import net.minecraftforge.event.entity.EntityLeaveWorldEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber
public class HandleTempEffects
{
    @SubscribeEvent
    public static void addTempEffects(LivingEvent.LivingUpdateEvent event)
    {
        LivingEntity living = event.getEntityLiving();
        if (living.tickCount % 20 == 0)
        {
            EntityTempManager.getTemperatureCap(living).ifPresent(cap ->
            {
                TempEffectsData effectsData = ConfigHelper.getFirstOrNull(ConfigSettings.ENTITY_TEMP_EFFECTS, living.getType(), data -> data.test(living));
                // Clear effects from entities that have no config
                if (effectsData == null)
                {   if (!cap.getTempEffects().isEmpty())
                    {   cap.clearTempEffects();
                    }
                    return;
                }

                List<TempEffectType<?>> addedEffects = new ArrayList<>();
                // Add temp effects
                effectsData.effects().forEach(holder ->
                {
                    TempEffectType effectType = holder.effect();
                    TempEffect existing = cap.getTempEffects().get(effectType);
                    // Add effect, or replace if bounds have changed
                    if (existing == null || !existing.bounds().equals(holder.bounds()))
                    {   cap.removeTempEffect(effectType);
                        cap.addTempEffect(effectType.create(effectType, holder.bounds()), living.level.isClientSide);
                    }
                    // Mark effect as added
                    addedEffects.add(effectType);
                });
                // Remove effects that are not applicable to the entity
                for (TempEffectType<?> type : new ArrayList<>(cap.getTempEffects().keySet()))
                {
                    if (!addedEffects.contains(type))
                    {   cap.removeTempEffect(type);
                    }
                }
            });
        }
    }

    @SubscribeEvent
    public static void clearTempEffects(EntityLeaveWorldEvent event)
    {
        if (event.getEntity() instanceof LivingEntity)
        {   EntityTempManager.getTemperatureCap(event.getEntity()).ifPresent(ITemperatureCap::clearTempEffects);
        }
    }
}
