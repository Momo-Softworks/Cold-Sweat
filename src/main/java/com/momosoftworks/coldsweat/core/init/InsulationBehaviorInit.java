package com.momosoftworks.coldsweat.core.init;

import com.momosoftworks.coldsweat.api.event.core.registry.RegisterInsulationBehaviorsEvent;
import com.momosoftworks.coldsweat.api.insulation.AdaptiveInsulationBehavior;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

@EventBusSubscriber
public class InsulationBehaviorInit
{
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void fireRegisterBehaviors(ServerAboutToStartEvent event)
    {   RegisterInsulationBehaviorsEvent.fire();
    }

    @SubscribeEvent
    public static void registerBuiltinBehaviors(RegisterInsulationBehaviorsEvent event)
    {   event.register(AdaptiveInsulationBehavior.TYPE, new AdaptiveInsulationBehavior());
    }
}
