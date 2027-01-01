package com.momosoftworks.coldsweat.config.source;

import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * A place that registry entries are read from, and that changes to them are written to.<br>
 * Configs must be reloaded for changes to apply.
 */
public interface ConfigSource<T extends ConfigData>
{
    ConfigData.Source type();

    List<Holder<T>> read(RegistryHolder<T> registry, @Nullable RegistryAccess registryAccess);

    /**
     * @return The entry as it currently is in the source, which may have changed since configs were loaded
     */
    Optional<T> readCurrent(ConfigEntry<T> entry, RegistryAccess registryAccess);

    /**
     * @param entry The entry from this source to replace, or null to create a new one
     * @return The {@link ConfigData#sourceId() ID} of the saved entry
     */
    String save(RegistryHolder<T> registry, @Nullable ConfigEntry<T> entry, T data, RegistryAccess registryAccess) throws IOException;

    void remove(ConfigEntry<T> entry, RegistryAccess registryAccess) throws IOException;
}
