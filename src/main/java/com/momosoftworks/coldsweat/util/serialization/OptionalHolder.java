package com.momosoftworks.coldsweat.util.serialization;

import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.RegistryList;
import net.minecraft.tags.ITag;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.registry.Registry;

import javax.annotation.Nullable;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * A reference to a registry entry by key, which is resolved in one of three ways:<br>
 * <ul>
 * <li>Looked up in the current dynamic registries on every access ({@link #OptionalHolder(RegistryKey)})</li>
 * <li>Looked up with a custom function on every access ({@link #lookup})</li>
 * <li>Holding its value directly ({@link #direct})</li>
 * </ul>
 */
public class OptionalHolder<T>
{
    private final RegistryKey<T> key;
    @Nullable
    private final Function<RegistryKey<T>, Optional<T>> lookup;
    @Nullable
    private final T value;

    private OptionalHolder(RegistryKey<T> key, @Nullable Function<RegistryKey<T>, Optional<T>> lookup, @Nullable T value)
    {
        this.key = key;
        this.lookup = lookup;
        this.value = value;
    }

    /**
     * Creates a holder that looks up its value in the current dynamic registries
     */
    public OptionalHolder(RegistryKey<T> key)
    {   this(key, OptionalHolder::getRegistryValue, null);
    }

    private static <T> Optional<T> getRegistryValue(RegistryKey<T> key)
    {   Registry<T> registry = RegistryHelper.getRegistry(RegistryKey.createRegistryKey(key.getRegistryName()));
        return registry == null ? Optional.empty() : registry.getOptional(key.location());
    }

    /**
     * Uses {@link key} to resolve its value via {@link lookup} on every access
     */
    public static <T> OptionalHolder<T> lookup(RegistryKey<T> key, Function<RegistryKey<T>, Optional<T>> lookup)
    {   return new OptionalHolder<>(key, lookup, null);
    }

    /**
     * Directly initialize with a key and value
     */
    public static <T> OptionalHolder<T> direct(RegistryKey<T> key, T value)
    {   return new OptionalHolder<>(key, null, value);
    }

    /**
     * Holders without a value are missing from the list
     */
    public static <T> RegistryList<T> toIds(NegatableList<OptionalHolder<T>> holders)
    {
        return RegistryList.split(holders.map(holder -> holder.value().<Either<Either<ITag<T>, T>, RegistryKey<T>>>map(value -> Either.left(Either.right(value)))
                                                                      .orElseGet(() -> Either.right(holder.key()))));
    }

    /**
     * Tags aren't supported, as dynamic registries don't have them
     */
    public static <T> NegatableList<OptionalHolder<T>> fromIds(RegistryList<T> ids, Registry<T> registry)
    {   return ids.join().map(either -> new OptionalHolder<>(either.map(id -> registry.getResourceKey(id.right().get()).get(), key -> key)));
    }

    public RegistryKey<T> key()
    {   return key;
    }

    public T get()
    {   return value().orElseThrow(() -> new RuntimeException("Optional holder value is not set for key: " + key));
    }

    public Optional<T> value()
    {   return lookup != null ? lookup.apply(key) : Optional.ofNullable(value);
    }

    /**
     * @return True if this holds its value directly
     */
    public boolean isDirect()
    {   return lookup == null && value != null;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (!(obj instanceof OptionalHolder)) return false;
        OptionalHolder<?> that = (OptionalHolder<?>) obj;
        return Objects.equals(this.key, that.key)
            && this.isDirect() == that.isDirect()
            && Objects.equals(this.value(), that.value());
    }

    @Override
    public int hashCode()
    {   return Objects.hash(key, isDirect());
    }

    @Override
    public String toString()
    {
        return "OptionalHolder{" +
                "key=" + key +
                ", value=" + value().orElse(null) +
                '}';
    }
}
