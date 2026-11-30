package com.momosoftworks.coldsweat.util.math;

import net.minecraftforge.fml.common.thread.EffectiveSide;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

public class SidedMappedCache<K, V> extends MappedCache<K, V>
{
    protected final MappedCache<K, V> clientCache;

    public SidedMappedCache(Function<K, V> getter, Predicate<K> invalidator)
    {   super(getter, invalidator);
        this.clientCache = new MappedCache<>(getter, invalidator);
    }

    @Override
    public V get(K key)
    {   return EffectiveSide.get().isClient() ? clientCache.get(key) : super.get(key);
    }

    @Override
    public V getFresh(K key)
    {   return EffectiveSide.get().isClient() ? clientCache.getFresh(key) : super.getFresh(key);
    }

    @Override
    public void set(K key, V value)
    {
        if (EffectiveSide.get().isClient())
        {   clientCache.set(key, value);
        }
        else super.set(key, value);
    }

    @Override
    public void remove(K key)
    {
        if (EffectiveSide.get().isClient())
        {   clientCache.remove(key);
        }
        else super.remove(key);
    }

    public void clearClient()
    {   clientCache.clear();
    }

    public void clearServer()
    {   super.clear();
    }

    @Override
    public void clear()
    {
        if (EffectiveSide.get().isClient())
        {   this.clearClient();
        }
        else this.clearServer();
    }

    @Override
    public void removeIf(Predicate<K> predicate)
    {
        if (EffectiveSide.get().isClient())
        {   clientCache.removeIf(predicate);
        }
        else super.removeIf(predicate);
    }

    @Override
    public void ifPresent(K key, Consumer<V> consumer)
    {
        if (EffectiveSide.get().isClient())
        {   clientCache.ifPresent(key, consumer);
        }
        else super.ifPresent(key, consumer);
    }
}
