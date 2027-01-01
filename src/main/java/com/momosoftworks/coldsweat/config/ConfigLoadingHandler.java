package com.momosoftworks.coldsweat.config;

import com.google.common.collect.Multimap;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.event.core.registry.AddRegistriesEvent;
import com.momosoftworks.coldsweat.api.event.core.registry.LoadRegistriesEvent;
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
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.fml.event.server.FMLServerAboutToStartEvent;
import net.minecraftforge.fml.network.PacketDistributor;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

@Mod.EventBusSubscriber
public class ConfigLoadingHandler
{
    public static final Multimap<RegistryHolder<?>, RegistryModifierData<?>> REGISTRY_MODIFIERS = new RegistryMultiMap<>();

    // Entity spawns are added after this
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void loadConfigsEvent(FMLServerAboutToStartEvent event)
    {
        // Codecs use the current registries, which might not have been set yet
        RegistryHelper.GetAccessServer.onServerLoading(event);
        loadConfigs(event.getServer().registryAccess());
    }

    public static void loadConfigs(DynamicRegistries registryAccess)
    {
        // Configs can refer to TempModifiers
        TempModifierRegistry.rebuild();

        ConfigSettings.clear();
        BlockTempRegistry.flush();
        EntryOrder.load();

        // JSON configs (config folder & data resources)
        ColdSweat.LOGGER.info("Gathering registry entries...");
        Multimap<RegistryHolder<?>, ConfigData> registries = new RegistryMultiMap<>();
        for (RegistryHolder<?> registry : ModRegistries.getRegistries().values())
        {   registries.putAll(registry, registry.collect(registryAccess));
        }
        loadRegistryModifiers(registries);

        // Fire pre-registry-loading event
        LoadRegistriesEvent.Pre event = new LoadRegistriesEvent.Pre(registryAccess, registries, REGISTRY_MODIFIERS);
        MinecraftForge.EVENT_BUS.post(event);

        // Create registry entries, and fill config settings from them
        ColdSweat.LOGGER.info("Loading registries...");
        for (RegistryHolder registry : ModRegistries.getRegistries().values())
        {   registry.load(event.getRegistry(registry), registryAccess);
        }
        ConfigSettings.load(registryAccess, false);

        Multimap<RegistryHolder<?>, ConfigData> loaded = new RegistryMultiMap<>();
        for (RegistryHolder<?> registry : ModRegistries.getRegistries().values())
        {   loaded.putAll(registry, registry.getLoaded(registryAccess));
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

    public static CompoundNBT encodeEntries(DynamicRegistries registryAccess)
    {
        CompoundNBT tag = new CompoundNBT();
        for (RegistryHolder<?> registry : ModRegistries.getRegistries().values())
        {   if (registry.isSynced()) tag.put(registry.id().toString(), registry.encodeEntries(registryAccess));
        }
        return tag;
    }

    public static void decodeEntries(CompoundNBT tag, DynamicRegistries registryAccess)
    {
        for (RegistryHolder<?> registry : ModRegistries.getRegistries().values())
        {   registry.decodeEntries(tag.getCompound(registry.id().toString()), registryAccess);
        }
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

    private static boolean REGISTRIES_INITIALIZED = false;
    @SubscribeEvent
    public static void initRegistries(FMLServerAboutToStartEvent event)
    {
        if (REGISTRIES_INITIALIZED) return;

        ColdSweat.LOGGER.info("Gathering Cold Sweat registries");
        // Gather modded registries
        AddRegistriesEvent addRegistriesEvent = new AddRegistriesEvent();
        MinecraftForge.EVENT_BUS.start();
        MinecraftForge.EVENT_BUS.post(addRegistriesEvent);

        REGISTRIES_INITIALIZED = true;
    }

    private static void loadRegistryModifiers(Multimap<RegistryHolder<?>, ConfigData> registries)
    {
        REGISTRY_MODIFIERS.clear();
        for (ConfigData data : registries.get(ModRegistries.REGISTRY_MODIFIER_DATA))
        {   RegistryModifierData<?> modifier = (RegistryModifierData<?>) data;
            REGISTRY_MODIFIERS.put(ModRegistries.getRegistry(modifier.registry()), modifier);
        }
    }

    // Lists BlockTemps that were registered directly, before or after the configs depending on which are used first
    private static void addJavaBlockTemps(DynamicRegistries registryAccess)
    {
        Set<BlockTemp> loaded = ModRegistries.BLOCK_TEMP_DATA.getLoaded(registryAccess).stream().filter(data -> data.blockTemp().isPresent()).map(data -> data.blockTemp().get()).collect(Collectors.toSet());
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
    {   return !registry.applyModifiers(entry).isPresent();
    }

    public static <T extends ConfigData> Collection<RegistryModifierData<T>> getRegistryModifiers(RegistryHolder<T> registry)
    {   return (Collection<RegistryModifierData<T>>) (Collection) REGISTRY_MODIFIERS.get(registry);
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
