package com.momosoftworks.coldsweat.api.event.core.registry;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.configuration.*;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.eventbus.api.Event;

import java.util.*;

/**
 * Gives subscribers unrestricted access to Cold Sweat's registries as they are being loaded.<br>
 * <br>
 * Fired on the Forge event bus when Cold Sweat's registries are gathered, but before they are committed to {@link com.momosoftworks.coldsweat.config.ConfigSettings} where they become usable.<br>
 */
public abstract class LoadRegistriesEvent extends Event
{
    DynamicRegistries registryAccess;
    Multimap<RegistryHolder<?>, ConfigData> registries;

    public LoadRegistriesEvent(DynamicRegistries registryAccess, Multimap<RegistryHolder<?>, ConfigData> registries)
    {
        this.registryAccess = registryAccess;
        this.registries = registries;
    }

    public DynamicRegistries getRegistryAccess()
    {   return registryAccess;
    }

    public Multimap<RegistryHolder<?>, ConfigData> getRegistries()
    {   return registries;
    }

    public <T extends ConfigData> Collection<T> getRegistry(RegistryHolder<T> registry)
    {   return (Collection) registries.get(registry);
    }

    /**
     * @param id Identifies the entry in the config menu. This should never change
     */
    public <T extends ConfigData> void addRegistryEntry(RegistryHolder<T> registry, ResourceLocation id, T value)
    {   value.setSource(ConfigData.Source.CODE, id.toString());
        registries.put(registry, value);
    }

    /**
     * @deprecated Use {@link #addRegistryEntry(RegistryHolder, ResourceLocation, ConfigData)}
     */
    @Deprecated
    public <T extends ConfigData> void addRegistryEntry(RegistryHolder<T> registry, T value)
    {   registries.put(registry, value);
    }

    /**
     * @deprecated Use {@link #addRegistryEntry(RegistryHolder, ResourceLocation, ConfigData)}
     */
    @Deprecated
    public <T extends ConfigData> void addRegistryEntries(RegistryHolder<T> registry, Collection<T> values)
    {   registries.putAll(registry, values);
    }

    /**
     * Fired directly after registries have been gathered, before registry removals are processed.<br>
     * <br>
     * Registry entries can be modified during this event, and they will be committed to Cold Sweat's runtime configs.
     */
    public static class Pre extends LoadRegistriesEvent
    {
        private final Multimap<RegistryKey<Registry<? extends ConfigData>>, RegistryModifierData<?>> modifiers;

        public Pre(DynamicRegistries registryAccess,
                   Multimap<RegistryHolder<?>, ConfigData> registries,
                   Multimap<RegistryHolder<?>, RegistryModifierData<?>> modifiers)
        {
            super(registryAccess, registries);
            ImmutableMultimap.Builder<RegistryKey<Registry<? extends ConfigData>>, RegistryModifierData<?>> builder = ImmutableMultimap.builder();
            modifiers.forEach((registry, modifier) -> builder.put((RegistryKey) registry.key(), modifier));
            this.modifiers = builder.build();
        }

        /**
         * @return An IMMUTABLE multimap of registry modifiers.
         */
        public Multimap<RegistryKey<Registry<? extends ConfigData>>, RegistryModifierData<?>> getRegistryModifiers()
        {   return modifiers;
        }
    }

    /**
     * Fired after Cold Sweat's registries have been gathered and committed to {@link com.momosoftworks.coldsweat.config.ConfigSettings}.<br>
     * Registry removals have been processed, and all other configs have been loaded at this point.<br>
     * <br>
     * <b>Use this event to commit your custom registries.</b>
     */
    public static class Post extends LoadRegistriesEvent
    {
        public Post(DynamicRegistries registryAccess, Multimap<RegistryHolder<?>, ConfigData> registries)
        {   super(registryAccess, registries);
        }
    }
}
