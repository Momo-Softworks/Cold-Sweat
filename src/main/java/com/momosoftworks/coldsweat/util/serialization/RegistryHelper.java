package com.momosoftworks.coldsweat.util.serialization;

import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.api.event.vanilla.ServerConfigsLoadedEvent;
import com.momosoftworks.coldsweat.data.codec.requirement.BlockRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.EntityRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import java.util.function.Function;

public class RegistryHelper
{
    private static RegistryAccess REGISTRY_ACCESS = null;

    @Nullable
    public static <T> Registry<T> getRegistry(ResourceKey<Registry<T>> registry)
    {   return CSMath.getIfNotNull(getRegistryAccess(), access -> access.registryOrThrow(registry), null);
    }

    @EventBusSubscriber
    public static class GetAccessServer
    {
        // Configs need this to load
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onServerLoading(ServerConfigsLoadedEvent event)
        {   REGISTRY_ACCESS = event.getServer().registryAccess();
        }
    }

    @EventBusSubscriber(Dist.CLIENT)
    public static class GetAccessClient
    {
        @SubscribeEvent
        public static void onClientLoading(ClientPlayerNetworkEvent.LoggingIn event)
        {
            if (!Minecraft.getInstance().hasSingleplayerServer())
            {   REGISTRY_ACCESS = event.getPlayer().connection.registryAccess();
            }
        }
    }

    @Nullable
    public static RegistryAccess getRegistryAccess()
    {   return REGISTRY_ACCESS;
    }

    public static <T> List<T> mapRegistryTagList(Registry<T> registry, List<Either<TagKey<T>, T>> eitherList)
    {   return mapRegistryTagList(registry, new NegatableList<>(eitherList));
    }

    public static <T> List<T> mapRegistryTagList(Registry<T> registry, NegatableList<Either<TagKey<T>, T>> eitherList)
    {
        List<T> list = new ArrayList<>();
        Function<Either<TagKey<T>, T>, List<T>> getValues = either -> either.map(tag -> registry.getTag(tag).stream().flatMap(HolderSet::stream).map(Holder::value).toList(),
                                                                                 Collections::singletonList);
        eitherList.forEach(either -> list.addAll(getValues.apply(either)), either -> list.removeAll(getValues.apply(either)));
        return list;
    }

    public static <T> List<OptionalHolder<T>> mapVanillaRegistryTagList(ResourceKey<Registry<T>> registry, NegatableList<Either<TagKey<T>, OptionalHolder<T>>> eitherList, @Nullable RegistryAccess registryAccess)
    {
        Registry<T> reg = registryAccess != null ? registryAccess.registryOrThrow(registry) : getRegistry(registry);
        List<OptionalHolder<T>> list = new ArrayList<>();
        if (reg == null) return list;

        for (Either<TagKey<T>, OptionalHolder<T>> either : eitherList.requirements())
        {
            either.ifLeft(tagKey ->
            {
                Optional<HolderSet.Named<T>> tag = reg.getTag(tagKey);
                tag.ifPresent(tag1 -> list.addAll(tag1.stream().map(OptionalHolder::ofHolder).toList()));
            });
            either.ifRight(list::add);
        }
        for (Either<TagKey<T>, OptionalHolder<T>> either : eitherList.exclusions())
        {
            either.ifLeft(tagKey ->
            {
                Optional<HolderSet.Named<T>> tag = reg.getTag(tagKey);
                tag.ifPresent(tag1 -> list.removeAll(tag1.stream().map(OptionalHolder::ofHolder).toList()));
            });
            either.ifRight(list::remove);
        }
        return list;
    }

    public static <T> List<OptionalHolder<T>> mapVanillaRegistryTagList(ResourceKey<Registry<T>> registry, List<Either<TagKey<T>, OptionalHolder<T>>> eitherList, @Nullable RegistryAccess registryAccess)
    {   return mapVanillaRegistryTagList(registry, new NegatableList<>(eitherList), registryAccess);
    }

    /**
     * @return The items that the requirements could apply to. Excluded requirements are ignored, as they can have other conditions
     */
    public static List<Item> getItems(NegatableList<ItemRequirement> requirements)
    {   return requirements.requirements().stream().flatMap(requirement -> mapRegistryTagList(BuiltInRegistries.ITEM, requirement.items()).stream()).toList();
    }

    public static List<Block> getBlocks(NegatableList<BlockRequirement> requirements)
    {   return requirements.requirements().stream().flatMap(requirement -> mapRegistryTagList(BuiltInRegistries.BLOCK, requirement.blocks()).stream()).toList();
    }

    public static List<EntityType<?>> getEntities(NegatableList<EntityRequirement> requirements)
    {   return requirements.requirements().stream().<EntityType<?>>flatMap(requirement -> mapRegistryTagList(BuiltInRegistries.ENTITY_TYPE, requirement.entities()).stream()).toList();
    }

    public static <T> List<Holder<T>> getHolders(ResourceKey<Registry<T>> registry, NegatableList<Either<TagKey<T>, OptionalHolder<T>>> elements, @Nullable RegistryAccess registryAccess)
    {   return mapVanillaRegistryTagList(registry, elements, registryAccess).stream().flatMap(holder -> holder.value().stream()).toList();
    }

    public static <T> Optional<T> getVanillaRegistryValue(ResourceKey<Registry<T>> registry, ResourceLocation id)
    {
        try
        {   return Optional.ofNullable(getRegistry(registry)).map(reg -> reg.get(id));
        }
        catch (Exception e)
        {   return Optional.empty();
        }
    }

    @Nullable
    public static ResourceLocation getKey(Holder<?> holder)
    {   return holder.unwrapKey().map(ResourceKey::location).orElse(null);
    }

    private static final Field OWNER_FIELD = ObfuscationReflectionHelper.findField(Holder.Reference.class, "owner");
    private static final Method BIND_KEY = ObfuscationReflectionHelper.findMethod(Holder.Reference.class, "bindKey", ResourceKey.class);
    private static final Method BIND_TAGS = ObfuscationReflectionHelper.findMethod(Holder.Reference.class, "bindTags", Collection.class);
    static {
        OWNER_FIELD.setAccessible(true);
        BIND_KEY.setAccessible(true);
        BIND_TAGS.setAccessible(true);
    }
    public static <T> Holder.Reference<T> modifyHolder(Holder.Reference<T> original, T value)
    {
        try
        {
            HolderOwner<T> owner = (HolderOwner<T>) OWNER_FIELD.get(original);
            Holder.Reference<T> newHolder = Holder.Reference.createIntrusive(owner, value);
            BIND_KEY.invoke(newHolder, original.unwrapKey().orElse(null));
            BIND_TAGS.invoke(newHolder, original.tags().toList());

            return newHolder;
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return original;
        }
    }
}
