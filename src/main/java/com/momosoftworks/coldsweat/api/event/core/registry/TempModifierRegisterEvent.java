package com.momosoftworks.coldsweat.api.event.core.registry;

import com.google.common.collect.BiMap;
import com.google.common.collect.HashBiMap;
import com.google.common.collect.Maps;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.registry.TempModifierRegistry;
import com.momosoftworks.coldsweat.api.temperature.modifier.TempModifier;
import com.momosoftworks.coldsweat.util.exceptions.RegistryFailureException;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.Event;

import java.lang.reflect.Constructor;
import java.util.Arrays;
import java.util.function.Supplier;

/**
 * Fired during the construction of the {@link TempModifierRegistry}. Register {@link TempModifier}s here.<br>
 * The event is fired during {@link net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent FMLCommonSetupEvent}. <br>
 * <br>
 * This event is NOT {@link net.minecraftforge.eventbus.api.Cancelable Cancelable}. <br>
 * <br>
 * This event is fired on the {@link MinecraftForge#EVENT_BUS}.
 */
public class TempModifierRegisterEvent extends Event
{
    private final BiMap<ResourceLocation, TempModifierRegistry.TempModifierHolder> modifiers = HashBiMap.create();

    /**
     * Adds a new {@link TempModifier} to the registry.
     *
     * @param modifier the {@link TempModifier} to add.
     */
    public void register(ResourceLocation id, Supplier<TempModifier> modifier)
    {
        TempModifierRegistry.TempModifierHolder holder = new TempModifierRegistry.TempModifierHolder(modifier, id);
        TempModifierRegistry.assertUnique(modifiers, holder);
        modifiers.put(id, holder);
    }

    /**
     * @return the TempModifiers registered so far by this event.
     */
    public BiMap<ResourceLocation, TempModifierRegistry.TempModifierHolder> getModifiers()
    {   return Maps.unmodifiableBiMap(modifiers);
    }

    /**
     * A way of indirectly registering TempModifiers by class name.<br>
     * Useful for adding compat for other mods, where unconditionally loading the TempModifier's class would cause an error.<br>
     * The class must have a no-arg constructor for this to work.
     * @param id The ID of the TempModifier. Should use your mod ID as the namespace
     * @param classPath The path to the TempModifier class, e.g. "com.examplemod.TempModifier"
     * @param initArgs Arguments to pass to the TempModifier's constructor.
     */
    public void registerByClassName(ResourceLocation id, String classPath, Object... initArgs)
    {
        try
        {
            Constructor<?> clazz = Class.forName(classPath).getConstructor(Arrays.stream(initArgs).map(Object::getClass).toArray(Class[]::new));
            this.register(id, () ->
            {
                try
                {   return (TempModifier) clazz.newInstance(initArgs);
                }
                catch (Exception e)
                {   throw ColdSweat.LOGGER.throwing(new RegistryFailureException(id, "TempModifier", "Failed to instantiate class " + classPath, e));
                }
            });
        }
        catch (Exception e)
        {   throw ColdSweat.LOGGER.throwing(new RegistryFailureException(id, "TempModifier", e.getMessage(), e));
        }
    }
}
