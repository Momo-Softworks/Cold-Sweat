package com.momosoftworks.coldsweat.config;

import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.NBTDynamicOps;
import com.momosoftworks.coldsweat.api.annotation.Internal;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * An entry of one of Cold Sweat's registries, and whether it is used.<br>
 * Includes entries that are disabled.
 */
public class ConfigEntry<T extends ConfigData>
{
    private final RegistryHolder<T> registry;
    private final State state;
    private final T data;
    @Nullable
    private T loaded;
    @Nullable
    private Integer hash = null;

    /**
     * @param data The entry as it is displayed in the config menu
     * @param loaded The entry with registry modifiers applied, or null if it isn't used
     */
    public ConfigEntry(RegistryHolder<T> registry, State state, T data, @Nullable T loaded)
    {
        this.registry = registry;
        this.state = state;
        this.data = data;
        this.loaded = loaded;
    }

    public RegistryHolder<T> registry()
    {   return registry;
    }
    public State state()
    {   return state;
    }
    public T data()
    {   return data;
    }
    public Optional<T> loaded()
    {   return Optional.ofNullable(loaded);
    }

    @Internal
    public void unload()
    {   this.loaded = null;
    }

    /**
     * @return A hash of the entry's contents on the server, for detecting changes
     */
    public int hash(DynamicRegistries registryAccess)
    {
        if (hash == null)
        {   hash = registry.toJson(data, registryAccess).result().map(JsonObject::hashCode).orElse(0);
        }
        return hash;
    }

    // Users always have control over their own entries, even if they are disabled by a modifier
    public boolean canEdit()
    {
        switch (data.source())
        {
            case TOML : case JSON : return true;
            case DATAPACK : return state == State.ACTIVE || state == State.EDITED;
            case CODE : return false;
            default: throw new IllegalArgumentException();
        }
    }

    public DataResult<CompoundNBT> encode(DynamicRegistries registryAccess)
    {
        NBTDynamicOps ops = NBTDynamicOps.INSTANCE;
        CompoundNBT tag = new CompoundNBT();
        tag.putString("state", state.name());
        tag.putInt("hash", this.hash(registryAccess));
        tag.putBoolean("is_loaded", loaded != null);
        DataResult<CompoundNBT> result = registry.streamCodec().encodeStart(ops, data).map(encoded ->
        {   tag.put("data", encoded);
            return tag;
        });
        if (loaded == null || loaded == data) return result;
        return result.flatMap(t -> registry.streamCodec().encodeStart(ops, loaded)).map(encoded ->
        {   tag.put("loaded", encoded);
            return tag;
        });
    }

    public static <T extends ConfigData> DataResult<ConfigEntry<T>> decode(RegistryHolder<T> registry, CompoundNBT tag, DynamicRegistries registryAccess)
    {
        NBTDynamicOps ops = NBTDynamicOps.INSTANCE;
        return registry.streamCodec().parse(ops, tag.get("data")).flatMap(data ->
        {
            DataResult<T> loaded = tag.contains("loaded") ? registry.streamCodec().parse(ops, tag.get("loaded")) : DataResult.success(data);
            return loaded.map(loadedData ->
            {
                ConfigEntry<T> entry = new ConfigEntry<>(registry, State.valueOf(tag.getString("state")), data, tag.getBoolean("is_loaded") ? loadedData : null);
                entry.hash = tag.getInt("hash");
                return entry;
            });
        });
    }

    public enum State
    {
        ACTIVE,
        // Overridden by a file in the config folder
        EDITED,
        DISABLED,
        // Disabled by a registry modifier that isn't from the config menu
        LOCKED
    }
}
