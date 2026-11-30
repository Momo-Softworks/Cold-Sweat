package com.momosoftworks.coldsweat.compat.kubejs;

import com.momosoftworks.coldsweat.api.event.core.registry.RegisterInsulationBehaviorsEvent;
import com.momosoftworks.coldsweat.compat.kubejs.event.InsulationBehaviorsEventJS;
import com.momosoftworks.coldsweat.api.event.common.insulation.InsulateItemEvent;
import com.momosoftworks.coldsweat.api.event.common.temperautre.TempModifierEvent;
import com.momosoftworks.coldsweat.api.event.common.temperautre.TemperatureChangedEvent;
import com.momosoftworks.coldsweat.api.event.core.init.DefaultTempModifiersEvent;
import com.momosoftworks.coldsweat.api.event.core.registry.LoadRegistriesEvent;
import com.momosoftworks.coldsweat.api.event.core.registry.TempModifierRegisterEvent;
import com.momosoftworks.coldsweat.compat.kubejs.event.*;
import dev.latvian.kubejs.script.ScriptType;
import me.shedaniel.architectury.event.EventResult;
import net.minecraft.util.registry.DynamicRegistries;

public class KubeEventHandlers
{
    public static final String COLD_SWEAT = "cs:";

    public static final String REGISTER = event("registries");
    public static final String REGISTER_MODIFIERS = event("registerTempModifiers");
    public static final String REGISTER_INSULATION_BEHAVIORS = event("registerInsulationBehaviors");
    public static final String GATHER_DEFAULT_MODIFIERS = event("gatherDefaultModifiers");

    public static final String TEMP_CHANGED = event("temperatureChanged");
    public static final String MODIFIER_ADD = event("addModifier");

    public static final String APPLY_INSULATION = event("applyInsulation");


    public static void init()
    {
        KubeEventSignatures.REGISTRIES.register(KubeEventHandlers::buildRegistries);
        KubeEventSignatures.REGISTER_MODIFIERS.register(KubeEventHandlers::registerTempModifiers);
        KubeEventSignatures.GATHER_MODIFIERS.register(KubeEventHandlers::gatherDefaultModifiers);
        KubeEventSignatures.TEMPERATURE_CHANGED.register(KubeEventHandlers::onTemperatureChanged);
        KubeEventSignatures.INSULATE_ITEM.register(KubeEventHandlers::onInsulateItem);
        KubeEventSignatures.ADD_MODIFIER.register(KubeEventHandlers::onTempModifierAdd);
        KubeEventSignatures.REGISTER_INSULATION_BEHAVIORS.register(KubeEventHandlers::registerInsulationBehaviors);
    }

    private static void buildRegistries(LoadRegistriesEvent.Pre event)
    {   new ModRegistriesEventJS(event).post(ScriptType.SERVER, REGISTER);
    }

    private static void registerTempModifiers(TempModifierRegisterEvent event)
    {   new TempModifierRegisterEventJS(event).post(ScriptType.SERVER, REGISTER_MODIFIERS);
    }

    private static void registerInsulationBehaviors(RegisterInsulationBehaviorsEvent event)
    {   new InsulationBehaviorsEventJS(event).post(ScriptType.STARTUP, REGISTER_INSULATION_BEHAVIORS);
    }

    private static void gatherDefaultModifiers(DefaultTempModifiersEvent event)
    {   new DefaultModifiersEventJS(event).post(ScriptType.SERVER, GATHER_DEFAULT_MODIFIERS);
    }

    private static String event(String name)
    {   return COLD_SWEAT + name;
    }

    static EventResult onTemperatureChanged(TemperatureChangedEvent event)
    {   ScriptType scriptType = event.getEntity().level.isClientSide ? ScriptType.CLIENT : ScriptType.SERVER;
        return EventResult.interrupt(!new TempChangedEventJS(event).post(scriptType, TEMP_CHANGED));
    }

    private static EventResult onInsulateItem(InsulateItemEvent event)
    {   ScriptType scriptType = event.getPlayer().level.isClientSide ? ScriptType.CLIENT : ScriptType.SERVER;
        return EventResult.interrupt(!new ApplyInsulationEventJS(event).post(scriptType, APPLY_INSULATION));
    }

    private static EventResult onTempModifierAdd(TempModifierEvent.Add event)
    {   ScriptType scriptType = event.getEntity().level.isClientSide ? ScriptType.CLIENT : ScriptType.SERVER;
        return EventResult.interrupt(!new AddModifierEventJS(event).post(scriptType, MODIFIER_ADD));
    }
}
