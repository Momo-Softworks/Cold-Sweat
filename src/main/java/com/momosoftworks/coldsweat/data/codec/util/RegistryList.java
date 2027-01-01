package com.momosoftworks.coldsweat.data.codec.util;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

import java.util.function.Function;
import java.util.function.Predicate;

/**
 * A list of IDs, where those that don't exist are kept so they can be written again
 * @param entries Tags, and elements that exist
 * @param missing Elements that don't exist, such as those from missing mods
 */
public record RegistryList<T>(NegatableList<Either<TagKey<T>, T>> entries, NegatableList<ResourceKey<T>> missing)
{
    public RegistryList()
    {   this(new NegatableList<>());
    }

    public RegistryList(NegatableList<Either<TagKey<T>, T>> existing)
    {   this(existing, new NegatableList<>());
    }

    /**
     * @param codec The codec for tags and elements that exist
     */
    public static <T> Codec<RegistryList<T>> codec(ResourceKey<Registry<T>> registry, Codec<Either<TagKey<T>, T>> codec)
    {   return NegatableList.listCodec(Codec.either(codec, ResourceKey.codec(registry))).xmap(RegistryList::split, RegistryList::join);
    }

    public static <T> RegistryList<T> split(NegatableList<Either<Either<TagKey<T>, T>, ResourceKey<T>>> ids)
    {   return new RegistryList<>(ids.filterMap(id -> id.left()), ids.filterMap(id -> id.right()));
    }

    public NegatableList<Either<Either<TagKey<T>, T>, ResourceKey<T>>> join()
    {
        NegatableList<Either<Either<TagKey<T>, T>, ResourceKey<T>>> ids = entries.map(id -> Either.left(id));
        missing.forEach(id -> ids.add(Either.right(id), false), id -> ids.add(Either.right(id), true));
        return ids;
    }

    /**
     * Combines the IDs of every requirement in the list
     */
    public static <R, T> RegistryList<T> merge(NegatableList<R> requirements, Function<R, RegistryList<T>> getter)
    {   return new RegistryList<>(requirements.merge(requirement -> getter.apply(requirement).entries), requirements.merge(requirement -> getter.apply(requirement).missing));
    }

    public boolean isEmpty()
    {   return entries.isEmpty() && missing.isEmpty();
    }

    /**
     * Missing elements never match
     */
    public boolean test(Predicate<Either<TagKey<T>, T>> test)
    {   return missing.isEmpty() ? entries.test(test) : this.join().test(id -> id.map(test::test, key -> false));
    }
}
