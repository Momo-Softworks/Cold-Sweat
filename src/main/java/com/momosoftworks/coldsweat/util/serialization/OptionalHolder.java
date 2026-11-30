package com.momosoftworks.coldsweat.util.serialization;

import net.minecraft.util.RegistryKey;

import javax.annotation.Nullable;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * A reference to a registry entry by key, which is resolved in one of two ways:<br>
 * <ul>
 * <li>Looked up on every access ({@link #lookup})</li>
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
