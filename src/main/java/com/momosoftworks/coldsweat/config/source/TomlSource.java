package com.momosoftworks.coldsweat.config.source;

import java.util.Objects;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import net.minecraftforge.common.ForgeConfigSpec;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData.Source;
import com.momosoftworks.coldsweat.data.codec.util.TomlOps;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.util.registry.DynamicRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * A TOML setting that contains a list of registry entries.
 * @param id Identifies this setting within its registry
 * @param config The TOML setting that contains the entries
 * @param codec The codec for a single entry in the list
 * @param filter Chooses which of the registry's entries can be stored in this setting
 */
public class TomlSource<T extends ConfigData> implements ConfigSource<T>
{
    private final String id;
    private final ForgeConfigSpec.ConfigValue<List<? extends List<?>>> config;
    private final Codec<T> codec;
    private final Predicate<T> filter;

    public TomlSource(String id, ForgeConfigSpec.ConfigValue<List<? extends List<?>>> config, Codec<T> codec, Predicate<T> filter)
    {   this.id = id;
        this.config = config;
        this.codec = codec;
        this.filter = filter;
    }

    public String id()
    {   return id;
    }
    public ForgeConfigSpec.ConfigValue<List<? extends List<?>>> config()
    {   return config;
    }
    public Codec<T> codec()
    {   return codec;
    }
    public Predicate<T> filter()
    {   return filter;
    }

    public TomlSource(String id, ForgeConfigSpec.ConfigValue<List<? extends List<?>>> config, Codec<T> codec)
    {   this(id, config, codec, data -> true);
    }

    public boolean contains(ConfigEntry<T> entry)
    {   return entry.data().source() == Source.TOML && entry.data().sourceId().startsWith(id + "/");
    }

    public DataResult<List<?>> encode(T data, @Nullable DynamicRegistries registryAccess)
    {   return codec.encodeStart(TomlOps.INSTANCE, data).map(toml -> (List<?>) toml);
    }

    public DataResult<T> decode(List<?> toml, @Nullable DynamicRegistries registryAccess)
    {   return codec.parse(TomlOps.INSTANCE, toml);
    }

    @Override
    public Source type()
    {   return Source.TOML;
    }

    @Override
    public List<T> read(RegistryHolder<T> registry, @Nullable DynamicRegistries registryAccess)
    {
        List<T> entries = new ArrayList<>();
        List<? extends List<?>> tomlEntries = config.get();
        for (int i = 0; i < tomlEntries.size(); i++)
        {
            T data = ConfigHelper.parseToml(tomlEntries.get(i), codec, registry.id().getPath()).orElse(null);
            if (data == null) continue;
            data.setConfigType(ConfigData.Type.TOML);
            data.setSource(Source.TOML, id + "/" + i);
            entries.add(data);
        }
        return entries;
    }

    @Override
    public Optional<T> readCurrent(ConfigEntry<T> entry, DynamicRegistries registryAccess)
    {
        List<? extends List<?>> tomlEntries = config.get();
        int index = getIndex(entry);
        return index < tomlEntries.size() ? this.decode(tomlEntries.get(index), registryAccess).result() : Optional.empty();
    }

    @Override
    public String save(RegistryHolder<T> registry, @Nullable ConfigEntry<T> entry, T data, DynamicRegistries registryAccess)
    {
        List<?> encoded = this.encode(data, registryAccess).getOrThrow(false, error -> {});
        List<List<?>> tomlEntries = new ArrayList<>(config.get());
        int index = entry != null ? getIndex(entry) : tomlEntries.size();
        if (entry != null)
        {   tomlEntries.set(index, encoded);
        }
        else tomlEntries.add(encoded);
        this.set(tomlEntries);
        return id + "/" + index;
    }

    @Override
    public void remove(ConfigEntry<T> entry, DynamicRegistries registryAccess)
    {
        List<List<?>> tomlEntries = new ArrayList<>(config.get());
        tomlEntries.remove(getIndex(entry));
        this.set(tomlEntries);
    }

    private void set(List<List<?>> tomlEntries)
    {   config.set(tomlEntries);
        config.save();
    }

    private static int getIndex(ConfigEntry<?> entry)
    {   String sourceId = entry.data().sourceId();
        return Integer.parseInt(sourceId.substring(sourceId.indexOf('/') + 1));
    }

    @Override
    public boolean equals(Object other)
    {
        if (this == other) return true;
        if (!(other instanceof TomlSource)) return false;
        TomlSource<?> that = (TomlSource<?>) other;
        return Objects.equals(id, that.id) && Objects.equals(config, that.config) && Objects.equals(codec, that.codec) && Objects.equals(filter, that.filter);
    }

    @Override
    public int hashCode()
    {   return Objects.hash(id, config, codec, filter);
    }
}
