package com.momosoftworks.coldsweat.client.event;

import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.core.init.ModEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(value = Dist.CLIENT)
public class RegisterClientExtensions
{
    @SubscribeEvent
    public static void registerClientExtensions(RegisterClientExtensionsEvent event)
    {
        event.registerMobEffect(new IClientMobEffectExtensions()
        {
            @Override
            public boolean isVisibleInInventory(MobEffectInstance effect)
            {   return ConfigSettings.SHOW_GRACE.get();
            }

            @Override
            public boolean isVisibleInGui(MobEffectInstance effect)
            {   return ConfigSettings.SHOW_GRACE.get();
            }
        }, ModEffects.GRACE.value());
    }
}
