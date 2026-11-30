package com.momosoftworks.coldsweat.core.init;

import com.momosoftworks.coldsweat.api.event.core.registry.RegisterInsulationBehaviorsEvent;
import com.momosoftworks.coldsweat.api.insulation.AdaptiveInsulationBehavior;
import net.minecraftforge.fml.event.server.FMLServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber
public class InsulationBehaviorInit
{
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void fireRegisterBehaviors(FMLServerAboutToStartEvent event)
    {   RegisterInsulationBehaviorsEvent.fire();
    }

    @SubscribeEvent
    public static void registerBuiltinBehaviors(RegisterInsulationBehaviorsEvent event)
    {   event.register(AdaptiveInsulationBehavior.TYPE, new AdaptiveInsulationBehavior());
    }
}
