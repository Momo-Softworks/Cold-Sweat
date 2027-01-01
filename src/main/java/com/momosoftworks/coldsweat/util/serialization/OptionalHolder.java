package com.momosoftworks.coldsweat.util.serialization;

import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.config.ConfigLoadingHandler;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.RegistryList;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

import javax.annotation.Nullable;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * A reference to a registry entry by key, which is resolved in one of three ways:<br>
 * <ul>
 * <li>Filled from the vanilla registry when configs load ({@link #OptionalHolder(ResourceKey)})</li>
 * <li>Looked up on every access ({@link #lookup})</li>
 * <li>Holding its value directly ({@link #direct})</li>
 * </ul>
 */
public class OptionalHolder<T>
{
    private final ResourceKey<T> key;
    @Nullable
    private final Function<ResourceKey<T>, Optional<Holder<T>>> lookup;
    private Holder<T> value;

    private OptionalHolder(ResourceKey<T> key, @Nullable Function<ResourceKey<T>, Optional<Holder<T>>> lookup, @Nullable Holder<T> value)
    {
        this.key = key;
        this.lookup = lookup;
        this.value = value;
    }

    /**
     * Creates a holder that is filled from the vanilla registry when configs load
     */
    public OptionalHolder(ResourceKey<T> key)
    {
        this(key, null, null);
        ConfigLoadingHandler.addOptionalHolder(this);
    }

    /**
     * Uses {@link key} to resolve its value via {@link lookup} on every access
     */
    public static <T> OptionalHolder<T> lookup(ResourceKey<T> key, Function<ResourceKey<T>, Optional<Holder<T>>> lookup)
    {   return new OptionalHolder<>(key, lookup, null);
    }

    /**
     * Directly initialize with a key and value
     */
    public static <T> OptionalHolder<T> direct(ResourceKey<T> key, T value)
    {   return new OptionalHolder<>(key, null, Holder.direct(value));
    }

    public static <T> OptionalHolder<T> ofHolder(Holder<T> holder)
    {
        OptionalHolder<T> opt = new OptionalHolder<>(holder.unwrapKey().orElseThrow());
        opt.setValue(holder);
        return opt;
    }

    /**
     * Holders without a value are missing from the list
     */
    public static <T> RegistryList<T> toIds(NegatableList<Either<TagKey<T>, OptionalHolder<T>>> holders)
    {
        return RegistryList.split(holders.map(either -> either.map(tag -> Either.left(Either.left(tag)),
                                                             holder -> holder.value().<Either<Either<TagKey<T>, T>, ResourceKey<T>>>map(value -> Either.left(Either.right(value.value())))
                                                                                     .orElseGet(() -> Either.right(holder.key())))));
    }

    public static <T> NegatableList<Either<TagKey<T>, OptionalHolder<T>>> fromIds(RegistryList<T> ids, Registry<T> registry)
    {
        return ids.join().map(either -> either.map(id -> id.mapRight(value -> direct(registry.getResourceKey(value).orElseThrow(), value)),
                                                   key -> Either.right(lookup(key, k -> Optional.empty()))));
    }

    public ResourceKey<T> key()
    {   return key;
    }

    public Holder<T> get()
    {   return value().orElseThrow(() -> new RuntimeException("Optional holder value is not set for key: " + key));
    }

    public Optional<Holder<T>> value()
    {   return lookup != null ? lookup.apply(key) : Optional.ofNullable(value);
    }

    public void setValue(Holder<T> value)
    {   this.value = value;
    }

    /**
     * @return True if the inner holder is {@link Holder.Direct}
     */
    public boolean isDirect()
    {   return lookup == null && value != null && value.kind() == Holder.Kind.DIRECT;
    }

    public boolean is(Holder<T> holder)
    {   return Objects.equals(this.value().orElse(null), holder);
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
                ", value=" + value().map(Holder::value).orElse(null) +
                '}';
    }
}
