package com.momosoftworks.coldsweat.data.codec.util;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import net.minecraft.tags.ITag;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Registry;

import java.util.function.Function;
import java.util.function.Predicate;

/**
 * A list of IDs, where those that don't exist are kept so they can be written again
 * @param entries Tags, and elements that exist
 * @param missing Elements that don't exist, such as those from missing mods
 */
public class RegistryList<T>
{
    private final NegatableList<Either<ITag<T>, T>> entries;
    private final NegatableList<RegistryKey<T>> missing;

    public RegistryList(NegatableList<Either<ITag<T>, T>> entries, NegatableList<RegistryKey<T>> missing)
    {   this.entries = entries;
        this.missing = missing;
    }

    public NegatableList<Either<ITag<T>, T>> entries()
    {   return entries;
    }
    public NegatableList<RegistryKey<T>> missing()
    {   return missing;
    }

    public RegistryList()
    {   this(new NegatableList<>());
    }

    public RegistryList(NegatableList<Either<ITag<T>, T>> existing)
    {   this(existing, new NegatableList<>());
    }

    /**
     * @param codec The codec for tags and elements that exist
     */
    public static <T> Codec<RegistryList<T>> codec(RegistryKey<Registry<T>> registry, Codec<Either<ITag<T>, T>> codec)
    {   return NegatableList.listCodec(Codec.either(codec, ResourceLocation.CODEC.xmap(id -> RegistryKey.create(registry, id), RegistryKey::location))).xmap(RegistryList::split, RegistryList::join);
    }

    public static <T> RegistryList<T> split(NegatableList<Either<Either<ITag<T>, T>, RegistryKey<T>>> ids)
    {   return new RegistryList<>(ids.filterMap(id -> id.left()), ids.filterMap(id -> id.right()));
    }

    public NegatableList<Either<Either<ITag<T>, T>, RegistryKey<T>>> join()
    {
        NegatableList<Either<Either<ITag<T>, T>, RegistryKey<T>>> ids = entries.map(id -> Either.left(id));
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
    public boolean test(Predicate<Either<ITag<T>, T>> test)
    {   return missing.isEmpty() ? entries.test(test) : this.join().test(id -> id.map(test::test, key -> false));
    }
}
