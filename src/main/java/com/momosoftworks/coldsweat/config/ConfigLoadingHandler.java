package com.momosoftworks.coldsweat.config;

import java.lang.reflect.Constructor;
import net.neoforged.neoforge.registries.NewDatapackRegistryEvent;
import com.google.common.collect.Multimap;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.event.core.MissingMappingsEvent;
import com.momosoftworks.coldsweat.api.event.core.registry.AddRegistriesEvent;
import com.momosoftworks.coldsweat.api.event.core.registry.LoadRegistriesEvent;
import com.momosoftworks.coldsweat.api.event.vanilla.ProbeEventBusEvent;
import com.momosoftworks.coldsweat.api.event.vanilla.ServerConfigsLoadedEvent;
import com.momosoftworks.coldsweat.api.registry.BlockTempRegistry;
import com.momosoftworks.coldsweat.api.registry.TempModifierRegistry;
import com.momosoftworks.coldsweat.api.temperature.block_temp.BlockTemp;
import com.momosoftworks.coldsweat.api.temperature.block_temp.ConfiguredBlockTemp;
import com.momosoftworks.coldsweat.config.ConfigEntry.State;
import com.momosoftworks.coldsweat.core.event.TaskScheduler;
import com.momosoftworks.coldsweat.core.init.TempModifierInit;
import com.momosoftworks.coldsweat.core.network.message.SyncConfigSettingsMessage;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.configuration.*;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData.Source;
import com.momosoftworks.coldsweat.util.math.RegistryMultiMap;
import com.momosoftworks.coldsweat.util.serialization.OptionalHolder;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.EventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLConstructModEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import java.util.stream.Collectors;

@EventBusSubscriber
public class ConfigLoadingHandler
{
    public static final Multimap<RegistryHolder<?>, Holder<RegistryModifierData<?>>> REGISTRY_MODIFIERS = new RegistryMultiMap<>();
    private static final List<OptionalHolder<?>> OPTIONAL_HOLDERS = new ArrayList<>();

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void loadConfigsEvent(ServerConfigsLoadedEvent event)
    {   loadConfigs(event.getServer().registryAccess());
    }

    public static void loadConfigs(RegistryAccess registryAccess)
    {
        // Configs can refer to TempModifiers
        TempModifierRegistry.rebuild();

        ConfigSettings.clear();
        BlockTempRegistry.flush();
        EntryOrder.load();

        // JSON configs (config folder & data resources)
        ColdSweat.LOGGER.info("Gathering registry entries...");
        RegistryMultiMap<RegistryHolder<?>, Holder<? extends ConfigData>> registries = new RegistryMultiMap<>();
        for (RegistryHolder<?> registry : ModRegistries.getRegistries().values())
        {   registries.putAll(registry, registry.collect(registryAccess));
        }
        loadRegistryModifiers(registries);
        fillOptionalHolders(registryAccess);

        // Fire pre-registry-loading event
        LoadRegistriesEvent.Pre event = new LoadRegistriesEvent.Pre(registryAccess, registries, REGISTRY_MODIFIERS);
        NeoForge.EVENT_BUS.post(event);

        // Create registry entries, and fill config settings from them
        ColdSweat.LOGGER.info("Loading registries...");
        for (RegistryHolder registry : ModRegistries.getRegistries().values())
        {   registry.load(event.getRegistry(registry), registryAccess);
        }
        ConfigSettings.load(registryAccess, false);

        RegistryMultiMap<RegistryHolder<?>, Holder<? extends ConfigData>> loaded = new RegistryMultiMap<>();
        for (RegistryHolder<?> registry : ModRegistries.getRegistries().values())
        {   registry.getLoaded(registryAccess).forEach(data -> loaded.put(registry, data.<ConfigData>holder().orElseGet(() -> Holder.direct(data))));
        }

        // Java BlockTemps
        ColdSweat.LOGGER.info("Loading BlockTemps...");
        TempModifierInit.buildBlockRegistries();
        addJavaBlockTemps(registryAccess);
        // Java BlockTemps can be reordered like any other entry
        BlockTempRegistry.sort(ModRegistries.BLOCK_TEMP_DATA.getLoaded(registryAccess));

        try
        {   EntryOrder.save();
        }
        catch (IOException e)
        {   ColdSweat.LOGGER.error("Failed to save the order of entries from code", e);
        }

        // Fire post-registry-loading event
        NeoForge.EVENT_BUS.post(new LoadRegistriesEvent.Post(registryAccess, loaded));

        // Send registries to players
        TaskScheduler.scheduleServer(() ->
        {  PacketDistributor.sendToAllPlayers(new SyncConfigSettingsMessage(registryAccess));
        }, 1);
    }

    public static CompoundTag encodeEntries(RegistryAccess registryAccess)
    {
        CompoundTag tag = new CompoundTag();
        for (RegistryHolder<?> registry : ModRegistries.getRegistries().values())
        {   if (registry.isSynced()) tag.put(registry.id().toString(), registry.encodeEntries(registryAccess));
        }
        return tag;
    }

    public static void decodeEntries(CompoundTag tag, RegistryAccess registryAccess)
    {
        for (RegistryHolder<?> registry : ModRegistries.getRegistries().values())
        {   registry.decodeEntries(tag.getCompoundOrEmpty(registry.id().toString()), registryAccess);
        }
        fillOptionalHolders(registryAccess);
        ConfigSettings.REGISTRY_SETTINGS.forEach((setting, registry) ->
        {   if (registry.isSynced()) setting.load(registryAccess, true);
        });
    }

    @EventBusSubscriber(value = Dist.CLIENT)
    public static final class ClientConfigs
    {
        @SubscribeEvent
        public static void loadClientConfigs(FMLLoadCompleteEvent event)
        {   ConfigSettings.CLIENT_SETTINGS.forEach((id, holder) -> holder.load(true));
        }
    }

    private static boolean REGISTRIES_INITIALIZED = false;

    @SubscribeEvent
    public static void initRegistries(FMLConstructModEvent event)
    {
        event.enqueueWork(() ->
        {
            if (REGISTRIES_INITIALIZED) return;

            ColdSweat.LOGGER.info("Gathering Cold Sweat registries");
            // Gather modded registries
            AddRegistriesEvent addRegistriesEvent = new AddRegistriesEvent();

            // Check if the event bus is closed
            boolean busWasClosed = !NeoForge.EVENT_BUS.post(new ProbeEventBusEvent()).isBusEnabled();
            // Start the event bus temporarily
            NeoForge.EVENT_BUS.start();
            // Post AddRegistriesEvent to the event bus
            NeoForge.EVENT_BUS.post(addRegistriesEvent);
            // Re-close the event bus if it was closed before
            if (busWasClosed)
            {
                ColdSweat.LOGGER.info("The event bus was started early to gather Cold Sweat registries; it will now be stopped again until the correct loading phase.");
                try
                {   Field shutdown = EventBus.class.getDeclaredField("shutdown");
                    shutdown.setAccessible(true);
                    shutdown.set(NeoForge.EVENT_BUS, true);
                }
                catch (Exception e)
                {   ColdSweat.LOGGER.error("Failed to re-shutdown the event bus after gathering Cold Sweat registries", e);
                }
            }

            // Add registries via dummy NewDatapackRegistryEvent
            try
            {
                Constructor<NewDatapackRegistryEvent> constructor = NewDatapackRegistryEvent.class.getDeclaredConstructor();
                constructor.setAccessible(true);
                NewDatapackRegistryEvent dummyEvent = constructor.newInstance();
                for (RegistryHolder holder : ModRegistries.getRegistries().values())
                {   dummyEvent.worldRegistry(holder.key(), holder.codec(), holder.streamCodec());
                }
                Method process = NewDatapackRegistryEvent.class.getDeclaredMethod("process");
                process.setAccessible(true);
                process.invoke(dummyEvent);
            }
            catch (Exception e)
            {   ColdSweat.LOGGER.error("Failed to register Cold Sweat datapack registries", e);
            }

            MissingMappingsEvent missingMappingsEvent = new MissingMappingsEvent();
            NeoForge.EVENT_BUS.post(missingMappingsEvent);

            REGISTRIES_INITIALIZED = true;
        });
    }

    private static void loadRegistryModifiers(Multimap<RegistryHolder<?>, Holder<? extends ConfigData>> registries)
    {
        REGISTRY_MODIFIERS.clear();
        for (Holder<? extends ConfigData> holder : registries.get(ModRegistries.REGISTRY_MODIFIER_DATA))
        {   Holder<RegistryModifierData<?>> modifier = (Holder<RegistryModifierData<?>>) holder;
            REGISTRY_MODIFIERS.put(ModRegistries.getRegistry(modifier.value().registry()), modifier);
        }
    }

    // Lists BlockTemps that were registered directly, before or after the configs depending on which are used first
    private static void addJavaBlockTemps(RegistryAccess registryAccess)
    {
        Set<BlockTemp> loaded = ModRegistries.BLOCK_TEMP_DATA.getLoaded(registryAccess).stream().flatMap(data -> data.blockTemp().stream()).collect(Collectors.toSet());
        List<ConfigEntry<BlockTempData>> first = new ArrayList<>();
        List<ConfigEntry<BlockTempData>> last = new ArrayList<>();
        boolean isFirst = true;
        for (BlockTemp blockTemp : BlockTempRegistry.BLOCK_TEMPS)
        {
            if (blockTemp instanceof ConfiguredBlockTemp || loaded.contains(blockTemp))
            {   isFirst = false;
                continue;
            }
            BlockTempData data = new BlockTempData(blockTemp);
            data.setSource(Source.CODE, BlockTempRegistry.getId(blockTemp).map(Identifier::toString).orElse(""));
            (isFirst ? first : last).add(new ConfigEntry<>(ModRegistries.BLOCK_TEMP_DATA, State.ACTIVE, data, data));
        }
        ModRegistries.BLOCK_TEMP_DATA.addCodeEntries(first, last, registryAccess);
    }

    public static <T extends ConfigData> boolean isRemoved(T entry, RegistryHolder<T> registry)
    {   return registry.applyModifiers(Holder.direct(entry)).isEmpty();
    }

    public static <T extends ConfigData> Collection<Holder<RegistryModifierData<T>>> getRegistryModifiers(RegistryHolder<T> registry)
    {   return (Collection<Holder<RegistryModifierData<T>>>) (Collection) REGISTRY_MODIFIERS.get(registry);
    }

    public static void addOptionalHolder(OptionalHolder<?> holder)
    {   OPTIONAL_HOLDERS.add(holder);
    }

    public static void fillOptionalHolders(RegistryAccess registryAccess)
    {
        Map<ResourceKey<?>, Registry<?>> registries = new HashMap<>();
        for (int i = 0; i < OPTIONAL_HOLDERS.size(); i++)
        {
            OptionalHolder<?> holder = OPTIONAL_HOLDERS.get(i);
            Registry<?> registry = registries.computeIfAbsent(holder.key(), key -> registryAccess.lookup(ResourceKey.createRegistryKey(holder.key().registry())).orElse(null));
            if (registry == null) continue;
            registry.get((ResourceKey) holder.key()).ifPresent(h -> holder.setValue((Holder) h));
        }
    }

    public static void destroyOptionalHolders()
    {   OPTIONAL_HOLDERS.clear();
    }

    public static List<File> findFilesRecursive(File directory)
    {
        List<File> files = new ArrayList<>();
        File[] filesInDirectory = directory.listFiles();
        if (filesInDirectory == null)
        {   return files;
        }
        for (File file : filesInDirectory)
        {
            if (file.isDirectory())
            {   files.addAll(findFilesRecursive(file));
            }
            else
            {   files.add(file);
            }
        }
        return files;
    }
}
