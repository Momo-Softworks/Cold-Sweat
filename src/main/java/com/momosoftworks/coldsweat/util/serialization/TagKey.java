package com.momosoftworks.coldsweat.util.serialization;

import net.minecraft.tags.ITag;
import net.minecraft.tags.ITagCollection;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Registry;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.IForgeRegistryEntry;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * A stand-in for the class of the same name in Minecraft 1.18.2+. It refers to a tag by its ID, and is empty if the tag doesn't exist.
 */
public final class TagKey<T> implements ITag.INamedTag<T>
{
    private final RegistryKey<? extends Registry<T>> registry;
    private final ResourceLocation location;

    private TagKey(RegistryKey<? extends Registry<T>> registry, ResourceLocation location)
    {   this.registry = registry;
        this.location = location;
    }

    public static <T> TagKey<T> create(RegistryKey<? extends Registry<T>> registry, ResourceLocation location)
    {   return new TagKey<>(registry, location);
    }

    /**
     * @return The ID of any tag in the given registry
     */
    public static <T> ResourceLocation getLocation(RegistryKey<? extends Registry<T>> registry, ITag<T> tag)
    {   return tag instanceof INamedTag ? ((INamedTag<T>) tag).getName() : ConfigHelper.getTagsForRegistry(registry).getIdOrThrow(tag);
    }

    public static <T extends IForgeRegistryEntry<T>> ResourceLocation getLocation(IForgeRegistry<T> registry, ITag<T> tag)
    {   return getLocation(RegistryKey.createRegistryKey(registry.getRegistryName()), tag);
    }

    @Override
    public ResourceLocation getName()
    {   return location;
    }

    @Override
    public boolean contains(T element)
    {
        ITagCollection<T> tags = ConfigHelper.getTagsForRegistry(registry);
        return tags != null && tags.getTagOrEmpty(location).contains(element);
    }

    @Override
    public List<T> getValues()
    {
        ITagCollection<T> tags = ConfigHelper.getTagsForRegistry(registry);
        return tags != null ? tags.getTagOrEmpty(location).getValues() : Arrays.asList();
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (!(obj instanceof TagKey)) return false;
        TagKey<?> that = (TagKey<?>) obj;
        return registry.equals(that.registry) && location.equals(that.location);
    }

    @Override
    public int hashCode()
    {   return Objects.hash(registry, location);
    }

    @Override
    public String toString()
    {   return "TagKey[" + registry.location() + " / " + location + "]";
    }
}
