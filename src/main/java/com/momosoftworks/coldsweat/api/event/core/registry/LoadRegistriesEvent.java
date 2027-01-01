package com.momosoftworks.coldsweat.api.event.core.registry;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.configuration.*;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.util.math.RegistryMultiMap;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;

import java.util.*;

/**
 * Gives subscribers unrestricted access to Cold Sweat's registries as they are being loaded.<br>
 * <br>
 * Fired on the Forge event bus when Cold Sweat's registries are gathered, but before they are committed to {@link com.momosoftworks.coldsweat.config.ConfigSettings} where they become usable.<br>
 * <br>
 * This is not an {@link net.neoforged.bus.api.ICancellableEvent}.
 */
public abstract class LoadRegistriesEvent extends Event
{
    RegistryAccess registryAccess;
    RegistryMultiMap<RegistryHolder<?>, Holder<? extends ConfigData>> registries;

    public LoadRegistriesEvent(RegistryAccess registryAccess, RegistryMultiMap<RegistryHolder<?>, Holder<? extends ConfigData>> registries)
    {
        this.registryAccess = registryAccess;
        this.registries = registries;
    }

    public RegistryAccess getRegistryAccess()
    {   return registryAccess;
    }

    public RegistryMultiMap<RegistryHolder<?>, Holder<? extends ConfigData>> getRegistries()
    {   return registries;
    }

    public <T extends ConfigData> Collection<Holder<T>> getRegistry(RegistryHolder<T> registry)
    {   return (Collection) registries.get(registry);
    }

    /**
     * @param id Identifies the entry in the config menu. This should never change
     */
    public <T extends ConfigData> void addRegistryEntry(RegistryHolder<T> registry, ResourceLocation id, T value)
    {   value.setSource(ConfigData.Source.CODE, id.toString());
        registries.put(registry, Holder.direct(value));
    }

    /**
     * @deprecated Use {@link #addRegistryEntry(RegistryHolder, ResourceLocation, ConfigData)}
     */
    @Deprecated
    public <T extends ConfigData> void addRegistryEntry(RegistryHolder<T> registry, Holder<T> value)
    {   registries.put(registry, value);
    }

    /**
     * @deprecated Use {@link #addRegistryEntry(RegistryHolder, ResourceLocation, ConfigData)}
     */
    @Deprecated
    public <T extends ConfigData> void addRegistryEntry(RegistryHolder<T> registry, T value)
    {   registries.put(registry, Holder.direct(value));
    }

    /**
     * @deprecated Use {@link #addRegistryEntry(RegistryHolder, ResourceLocation, ConfigData)}
     */
    @Deprecated
    public <T extends ConfigData> void addRegistryEntries(RegistryHolder<T> registry, Collection<Holder<T>> values)
    {   registries.putAll(registry, values);
    }

    /**
     * Fired directly after registries have been gathered, before registry removals are processed.<br>
     * <br>
     * Registry entries can be modified during this event, and they will be committed to Cold Sweat's runtime configs.
     */
    public static class Pre extends LoadRegistriesEvent
    {
        private final Multimap<ResourceKey<Registry<? extends ConfigData>>, RegistryModifierData<?>> modifiers;

        public Pre(RegistryAccess registryAccess,
                   RegistryMultiMap<RegistryHolder<?>, Holder<? extends ConfigData>> registries,
                   Multimap<RegistryHolder<?>, Holder<RegistryModifierData<?>>> modifiers)
        {
            super(registryAccess, registries);
            ImmutableMultimap.Builder<ResourceKey<Registry<? extends ConfigData>>, RegistryModifierData<?>> builder = ImmutableMultimap.builder();
            modifiers.forEach((registry, modifier) -> builder.put((ResourceKey) registry.key(), modifier.value()));
            this.modifiers = builder.build();
        }

        /**
         * @return An IMMUTABLE multimap of registry modifiers.
         */
        public Multimap<ResourceKey<Registry<? extends ConfigData>>, RegistryModifierData<?>> getRegistryModifiers()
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
        public Post(RegistryAccess registryAccess, RegistryMultiMap<RegistryHolder<?>, Holder<? extends ConfigData>> registries)
        {   super(registryAccess, registries);
        }
    }
}
