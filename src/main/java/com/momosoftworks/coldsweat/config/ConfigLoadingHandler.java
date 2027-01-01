package com.momosoftworks.coldsweat.config;

import com.google.common.collect.Multimap;
import com.momosoftworks.coldsweat.ColdSweat;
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
import com.momosoftworks.coldsweat.core.network.ColdSweatPacketHandler;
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
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.EventBus;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.NewRegistryEvent;
import net.minecraftforge.registries.RegistryBuilder;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import java.util.stream.Collectors;

@Mod.EventBusSubscriber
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
        Multimap<RegistryHolder<?>, Holder<? extends ConfigData>> registries = new RegistryMultiMap<>();
        for (RegistryHolder<?> registry : ModRegistries.getRegistries().values())
        {   registries.putAll(registry, registry.collect(registryAccess));
        }
        loadRegistryModifiers(registries);
        fillOptionalHolders(registryAccess);

        // Fire pre-registry-loading event
        LoadRegistriesEvent.Pre event = new LoadRegistriesEvent.Pre(registryAccess, registries, REGISTRY_MODIFIERS);
        MinecraftForge.EVENT_BUS.post(event);

        // Create registry entries, and fill config settings from them
        ColdSweat.LOGGER.info("Loading registries...");
        for (RegistryHolder registry : ModRegistries.getRegistries().values())
        {   registry.load(event.getRegistry(registry), registryAccess);
        }
        ConfigSettings.load(registryAccess, false);

        Multimap<RegistryHolder<?>, Holder<? extends ConfigData>> loaded = new RegistryMultiMap<>();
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
        MinecraftForge.EVENT_BUS.post(new LoadRegistriesEvent.Post(registryAccess, loaded));

        // Send registries to players
        TaskScheduler.scheduleServer(() ->
        {  ColdSweatPacketHandler.INSTANCE.send(PacketDistributor.ALL.noArg(), new SyncConfigSettingsMessage(registryAccess));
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
        {   registry.decodeEntries(tag.getCompound(registry.id().toString()), registryAccess);
        }
        fillOptionalHolders(registryAccess);
        ConfigSettings.REGISTRY_SETTINGS.forEach((setting, registry) ->
        {   if (registry.isSynced()) setting.load(registryAccess, true);
        });
    }

    @Mod.EventBusSubscriber(value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ClientConfigs
    {
        @SubscribeEvent
        public static void loadClientConfigs(FMLLoadCompleteEvent event)
        {   ConfigSettings.CLIENT_SETTINGS.forEach((id, holder) -> holder.load(true));
        }
    }

    @Mod.EventBusSubscriber(bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class CreateRegistries
    {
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
                boolean busWasClosed = !MinecraftForge.EVENT_BUS.post(new ProbeEventBusEvent());
                // Start the event bus temporarily
                MinecraftForge.EVENT_BUS.start();
                // Post AddRegistriesEvent to the event bus
                MinecraftForge.EVENT_BUS.post(addRegistriesEvent);
                // Re-close the event bus if it was closed before
                if (busWasClosed)
                {
                    ColdSweat.LOGGER.info("The event bus was started early to gather Cold Sweat registries; it will now be stopped again until the correct loading phase.");
                    try
                    {   Field shutdown = EventBus.class.getDeclaredField("shutdown");
                        shutdown.setAccessible(true);
                        shutdown.set(MinecraftForge.EVENT_BUS, true);
                    }
                    catch (Exception e)
                    {   ColdSweat.LOGGER.error("Failed to re-shutdown the event bus after gathering Cold Sweat registries", e);
                    }
                }

                // Add registries via dummy NewRegistry event
                NewRegistryEvent dummyEvent = new NewRegistryEvent();
                for (RegistryHolder holder : ModRegistries.getRegistries().values())
                {   dummyEvent.create(new RegistryBuilder<>().setName(holder.key().location()).dataPackRegistry(holder.codec(), holder.streamCodec()));
                }
                try
                {
                    Method process = NewRegistryEvent.class.getDeclaredMethod("fill");
                    process.setAccessible(true);
                    process.invoke(dummyEvent);
                }
                catch (Exception ignored) {}

                REGISTRIES_INITIALIZED = true;
            });
        }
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
            data.setSource(Source.CODE, BlockTempRegistry.getId(blockTemp).map(ResourceLocation::toString).orElse(""));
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
            Registry<?> registry = registries.computeIfAbsent(holder.key(), key -> registryAccess.registry(ResourceKey.createRegistryKey(holder.key().registry())).orElse(null));
            if (registry == null) continue;
            registry.getHolder((ResourceKey) holder.key()).ifPresent(h -> holder.setValue((Holder) h));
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
