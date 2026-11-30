package com.momosoftworks.coldsweat.compat.kubejs;

import com.momosoftworks.coldsweat.api.event.core.registry.RegisterInsulationBehaviorsEvent;
import com.momosoftworks.coldsweat.api.event.common.insulation.InsulateItemEvent;
import com.momosoftworks.coldsweat.api.event.common.temperautre.TempModifierEvent;
import com.momosoftworks.coldsweat.api.event.common.temperautre.TemperatureChangedEvent;
import com.momosoftworks.coldsweat.api.event.core.init.DefaultTempModifiersEvent;
import com.momosoftworks.coldsweat.api.event.core.registry.LoadRegistriesEvent;
import com.momosoftworks.coldsweat.api.event.core.registry.TempModifierRegisterEvent;
import dev.architectury.event.EventResult;
import dev.latvian.mods.kubejs.KubeJSPlugin;
import dev.latvian.mods.kubejs.script.BindingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public class KubePlugin extends KubeJSPlugin
{
    @Override
    public void init()
    {
        KubeEventHandlers.init();
        MinecraftForge.EVENT_BUS.register(KubePlugin.class);
    }

    @Override
    public void addBindings(BindingsEvent event)
    {   event.add("coldsweat", new KubeBindings());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void fireRegistries(LoadRegistriesEvent.Pre event)
    {   KubeEventSignatures.REGISTRIES.invoker().buildRegistries(event);
    }

    @SubscribeEvent
    public static void registerTempModifiers(TempModifierRegisterEvent event)
    {   KubeEventSignatures.REGISTER_MODIFIERS.invoker().registerTempModifiers(event);
    }

    @SubscribeEvent
    public static void registerInsulationBehaviors(RegisterInsulationBehaviorsEvent event)
    {   KubeEventSignatures.REGISTER_INSULATION_BEHAVIORS.invoker().registerInsulationBehaviors(event);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void gatherDefaultModifiers(DefaultTempModifiersEvent event)
    {
        if (!event.getEntity().level.isClientSide())
        {   KubeEventSignatures.GATHER_MODIFIERS.invoker().gatherDefaultModifiers(event);
        }
    }

    @SubscribeEvent
    public static void onTempChanged(TemperatureChangedEvent event)
    {
        EventResult result = KubeEventSignatures.TEMPERATURE_CHANGED.invoker().onTemperatureChanged(event);
        if (result.isTrue())
        {   event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onItemInsulated(InsulateItemEvent event)
    {
        if (!event.getPlayer().level.isClientSide())
        {
            EventResult result = KubeEventSignatures.INSULATE_ITEM.invoker().insulateItem(event);
            if (result.isTrue())
            {   event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onModifierAdded(TempModifierEvent.Add event)
    {
        if (!event.getEntity().level.isClientSide())
        {
            EventResult result = KubeEventSignatures.ADD_MODIFIER.invoker().addModifier(event);
            if (result.isTrue())
            {   event.setCanceled(true);
            }
        }
    }
}
