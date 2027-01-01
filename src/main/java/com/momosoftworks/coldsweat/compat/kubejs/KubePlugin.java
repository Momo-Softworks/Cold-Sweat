package com.momosoftworks.coldsweat.compat.kubejs;

import com.momosoftworks.coldsweat.compat.kubejs.util.ConfigIdJS;
import com.momosoftworks.coldsweat.compat.kubejs.util.UnitsJS;
import dev.latvian.mods.kubejs.event.EventGroupRegistry;
import dev.latvian.mods.kubejs.plugin.KubeJSPlugin;
import dev.latvian.mods.kubejs.script.BindingRegistry;
import dev.latvian.mods.kubejs.script.TypeWrapperRegistry;
import net.neoforged.neoforge.common.NeoForge;

public class KubePlugin implements KubeJSPlugin
{
    @Override
    public void registerEvents(EventGroupRegistry registry)
    {
        registry.register(KubeEventHandlers.COLD_SWEAT);
        NeoForge.EVENT_BUS.register(KubeEventHandlers.class);
    }

    @Override
    public void registerBindings(BindingRegistry bindings)
    {
        bindings.add("coldsweat", new KubeBindings());
    }

    @Override
    public void registerTypeWrappers(TypeWrapperRegistry registry)
    {   registry.register(ConfigIdJS.class, (id, type) -> id instanceof CharSequence, ConfigIdJS::of);
        registry.register(UnitsJS.class, (name, type) -> name instanceof CharSequence, UnitsJS::of);
    }
}
