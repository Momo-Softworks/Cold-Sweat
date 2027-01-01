package com.momosoftworks.coldsweat.compat.kubejs;

import com.momosoftworks.coldsweat.api.event.core.registry.RegisterInsulationBehaviorsEvent;
import com.momosoftworks.coldsweat.api.event.common.insulation.InsulateItemEvent;
import com.momosoftworks.coldsweat.api.event.common.temperautre.TempModifierEvent;
import com.momosoftworks.coldsweat.api.event.common.temperautre.TemperatureChangedEvent;
import com.momosoftworks.coldsweat.api.event.core.init.DefaultTempModifiersEvent;
import com.momosoftworks.coldsweat.api.event.core.registry.LoadRegistriesEvent;
import com.momosoftworks.coldsweat.api.event.core.registry.TempModifierRegisterEvent;
import com.momosoftworks.coldsweat.compat.kubejs.util.ConfigIdJS;
import com.momosoftworks.coldsweat.compat.kubejs.util.UnitsJS;
import dev.architectury.event.EventResult;
import dev.latvian.mods.kubejs.KubeJSPlugin;
import dev.latvian.mods.kubejs.script.BindingsEvent;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.rhino.util.wrap.TypeWrappers;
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

    @Override
    public void addTypeWrappers(ScriptType type, TypeWrappers typeWrappers)
    {   typeWrappers.register(ConfigIdJS.class, id -> id instanceof CharSequence, ConfigIdJS::of);
        typeWrappers.register(UnitsJS.class, name -> name instanceof CharSequence, UnitsJS::of);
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
