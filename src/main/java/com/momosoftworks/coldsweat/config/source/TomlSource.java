package com.momosoftworks.coldsweat.config.source;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.spec.CSConfigSpec;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData.Source;
import com.momosoftworks.coldsweat.data.codec.util.TomlOps;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryOps;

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
public record TomlSource<T extends ConfigData>(String id, CSConfigSpec.ConfigValue<List<? extends List<?>>> config, Codec<T> codec, Predicate<T> filter) implements ConfigSource<T>
{
    public TomlSource(String id, CSConfigSpec.ConfigValue<List<? extends List<?>>> config, Codec<T> codec)
    {   this(id, config, codec, data -> true);
    }

    public boolean contains(ConfigEntry<T> entry)
    {   return entry.data().source() == Source.TOML && entry.data().sourceId().startsWith(id + "/");
    }

    public DataResult<List<?>> encode(T data, @Nullable RegistryAccess registryAccess)
    {   return codec.encodeStart(getOps(registryAccess), data).map(toml -> (List<?>) toml);
    }

    public DataResult<T> decode(List<?> toml, @Nullable RegistryAccess registryAccess)
    {   return codec.parse(getOps(registryAccess), toml);
    }

    @Override
    public Source type()
    {   return Source.TOML;
    }

    @Override
    public List<Holder<T>> read(RegistryHolder<T> registry, @Nullable RegistryAccess registryAccess)
    {
        List<Holder<T>> entries = new ArrayList<>();
        List<? extends List<?>> tomlEntries = config.get();
        for (int i = 0; i < tomlEntries.size(); i++)
        {
            T data = ConfigHelper.parseToml(tomlEntries.get(i), codec, getOps(registryAccess), registry.id().getPath()).orElse(null);
            if (data == null) continue;
            data.setConfigType(ConfigData.Type.TOML);
            data.setSource(Source.TOML, id + "/" + i);
            entries.add(Holder.direct(data));
        }
        return entries;
    }

    @Override
    public Optional<T> readCurrent(ConfigEntry<T> entry, RegistryAccess registryAccess)
    {
        List<? extends List<?>> tomlEntries = config.get();
        int index = getIndex(entry);
        return index < tomlEntries.size() ? this.decode(tomlEntries.get(index), registryAccess).result() : Optional.empty();
    }

    @Override
    public String save(RegistryHolder<T> registry, @Nullable ConfigEntry<T> entry, T data, RegistryAccess registryAccess)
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
    public void remove(ConfigEntry<T> entry, RegistryAccess registryAccess)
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

    private static DynamicOps<Object> getOps(@Nullable RegistryAccess registryAccess)
    {   return registryAccess != null ? RegistryOps.create(TomlOps.INSTANCE, registryAccess) : TomlOps.INSTANCE;
    }
}
