package com.momosoftworks.coldsweat.util.serialization;

import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.data.codec.requirement.BlockRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.EntityRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.ITag;
import net.minecraft.util.RegistryKey;
import net.minecraft.entity.EntityType;
import net.minecraft.item.Item;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.util.registry.Registry;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.server.FMLServerAboutToStartEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class RegistryHelper
{
    private static DynamicRegistries REGISTRY_ACCESS = null;

    @Nullable
    public static <T> Registry<T> getRegistry(RegistryKey<Registry<T>> registry)
    {   return CSMath.getIfNotNull(getDynamicRegistries(), access -> ConfigHelper.getRegistry(registry, access), null);
    }

    @Mod.EventBusSubscriber
    public static class GetAccessServer
    {
        // Configs need this to load
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onServerLoading(FMLServerAboutToStartEvent event)
        {   REGISTRY_ACCESS = event.getServer().registryAccess();
        }
    }

    @Mod.EventBusSubscriber(Dist.CLIENT)
    public static class GetAccessClient
    {
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onClientLoading(ClientPlayerNetworkEvent.LoggedInEvent event)
        {
            if (!Minecraft.getInstance().hasSingleplayerServer())
            {   REGISTRY_ACCESS = event.getPlayer().connection.registryAccess();
            }
        }
    }

    @Nullable
    public static DynamicRegistries getDynamicRegistries()
    {   return REGISTRY_ACCESS;
    }

    public static <T> NegatableList<OptionalHolder<T>> getHolders(RegistryKey<Registry<T>> registryKey, NegatableList<T> values)
    {   Registry<T> registry = getRegistry(registryKey);
        return values.map(value -> new OptionalHolder<>(registry.getResourceKey(value).get()));
    }

    /**
     * @return The values that exist
     */
    public static <T> NegatableList<T> getValues(NegatableList<OptionalHolder<T>> holders)
    {
        NegatableList<T> values = new NegatableList<>();
        holders.forEach(holder -> holder.value().ifPresent(value -> values.add(value, false)),
                        holder -> holder.value().ifPresent(value -> values.add(value, true)));
        return values;
    }

    public static <T> List<T> mapTaggableList(NegatableList<Either<ITag<T>, T>> eitherList)
    {
        List<T> list = new ArrayList<>();
        for (Either<ITag<T>, T> either : eitherList.requirements())
        {
            either.ifLeft(tag ->
            {   if (tag != null) list.addAll(tag.getValues());
            });
            either.ifRight(list::add);
        }
        for (Either<ITag<T>, T> either : eitherList.exclusions())
        {
            either.ifLeft(tag ->
            {   if (tag != null) list.removeAll(tag.getValues());
            });
            either.ifRight(list::remove);
        }
        return list;
    }

    public static <T> List<T> mapTaggableList(List<Either<ITag<T>, T>> eitherList)
    {   return mapTaggableList(new NegatableList<>(eitherList));
    }

    /**
     * @return The items that the requirements could apply to. Excluded requirements are ignored, as they can have other conditions
     */
    public static List<Item> getItems(NegatableList<ItemRequirement> requirements)
    {   return requirements.requirements().stream().flatMap(requirement -> mapTaggableList(requirement.items()).stream()).collect(Collectors.toList());
    }

    public static List<Block> getBlocks(NegatableList<BlockRequirement> requirements)
    {   return requirements.requirements().stream().flatMap(requirement -> mapTaggableList(requirement.blocks()).stream()).collect(Collectors.toList());
    }

    public static List<EntityType<?>> getEntities(NegatableList<EntityRequirement> requirements)
    {   return requirements.requirements().stream().<EntityType<?>>flatMap(requirement -> mapTaggableList(requirement.entities()).stream()).collect(Collectors.toList());
    }
}
