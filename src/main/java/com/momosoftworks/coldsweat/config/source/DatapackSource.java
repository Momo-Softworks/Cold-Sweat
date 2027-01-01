package com.momosoftworks.coldsweat.config.source;

import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigEntry.State;
import com.momosoftworks.coldsweat.config.ConfigLoadingHandler;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.configuration.RegistryModifierData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData.Source;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.stream.Collectors;

/**
 * The registry's entries from datapacks.<br>
 * These can't be changed directly, so they are disabled by a registry modifier in the config folder, and optionally replaced with a JSON config.
 */
public class DatapackSource<T extends ConfigData> implements ConfigSource<T>
{
    private static final String OVERRIDES_FOLDER = "overrides/";
    // Keeps the edits of disabled entries without loading them
    private static final String DISABLED_SUFFIX = ".disabled";

    private final JsonSource<T> overrides;

    public DatapackSource(JsonSource<T> overrides)
    {   this.overrides = overrides;
    }

    @Override
    public Source type()
    {   return Source.DATAPACK;
    }

    @Override
    public List<Holder<T>> read(RegistryHolder<T> registry, @Nullable RegistryAccess registryAccess)
    {
        List<Holder<T>> entries = new ArrayList<>();
        registryAccess.registryOrThrow(registry.key()).holders().forEach(holder ->
        {
            T data = holder.value();
            data.setHolder(holder);
            data.setConfigType(ConfigData.Type.JSON);
            data.setSource(Source.DATAPACK, holder.key().location().toString());
            entries.add(holder);
        });
        return entries;
    }

    @Override
    public Optional<T> readCurrent(ConfigEntry<T> entry, RegistryAccess registryAccess)
    {
        if (entry.state() != State.EDITED) return Optional.of(entry.data());
        return overrides.readFile(entry.registry(), getOverrideFile(getId(entry)), registryAccess);
    }

    @Override
    public String save(RegistryHolder<T> registry, @Nullable ConfigEntry<T> entry, T data, RegistryAccess registryAccess) throws IOException
    {
        if (entry == null)
        {   throw new IllegalArgumentException("Datapack entries can't be created");
        }
        overrides.writeFile(registry, getOverrideFile(getId(entry)), data, registryAccess);
        setDisabled(registry, getId(entry), true, registryAccess);
        return entry.data().sourceId();
    }

    /**
     * Disables the entry, and sets aside any edits it had
     */
    @Override
    public void remove(ConfigEntry<T> entry, RegistryAccess registryAccess) throws IOException
    {
        setDisabled(entry.registry(), getId(entry), true, registryAccess);
        Path override = getOverridePath(entry);
        if (Files.exists(override))
        {   Files.move(override, getDisabledPath(override), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Re-enables an entry, along with any edits it had
     */
    public void enable(ConfigEntry<T> entry, RegistryAccess registryAccess) throws IOException
    {
        Path override = getOverridePath(entry);
        if (Files.exists(getDisabledPath(override)))
        {   Files.move(getDisabledPath(override), override, StandardCopyOption.REPLACE_EXISTING);
        }
        else setDisabled(entry.registry(), getId(entry), false, registryAccess);
    }

    /**
     * Restores an entry to its original state
     */
    public void reset(ConfigEntry<T> entry, RegistryAccess registryAccess) throws IOException
    {
        Path override = getOverridePath(entry);
        setDisabled(entry.registry(), getId(entry), false, registryAccess);
        Files.deleteIfExists(override);
        Files.deleteIfExists(getDisabledPath(override));
    }

    /**
     * @return The IDs of entries that were disabled or edited in the config menu when configs were loaded
     */
    public Set<ResourceLocation> getDisabled(RegistryHolder<T> registry)
    {
        return ConfigLoadingHandler.getRegistryModifiers(registry).stream().map(Holder::value)
                                   .filter(modifier -> modifier.source() == Source.JSON && modifier.sourceId().equals(getModifierFile(registry)))
                                   .flatMap(modifier -> modifier.entries().stream()).collect(Collectors.toSet());
    }

    private static ResourceLocation getId(ConfigEntry<?> entry)
    {   return ResourceLocation.parse(entry.data().sourceId());
    }

    /**
     * @return The file that replaces a datapack entry, relative to the registry's config folder
     */
    public static String getOverrideFile(ResourceLocation id)
    {   return OVERRIDES_FOLDER + id.getNamespace() + "/" + id.getPath() + ".json";
    }
    public static boolean isOverride(String path)
    {   return path.startsWith(OVERRIDES_FOLDER);
    }
    /**
     * @param name The path of the override without its extension, relative to the registry's config folder
     */
    @Nullable
    public static ResourceLocation getOverriddenId(String name)
    {   return ResourceLocation.tryParse(name.substring(OVERRIDES_FOLDER.length()).replaceFirst("/", ":"));
    }

    private static Path getOverridePath(ConfigEntry<?> entry)
    {   return JsonSource.getFolder(entry.registry()).resolve(getOverrideFile(getId(entry)));
    }
    private static Path getDisabledPath(Path override)
    {   return override.resolveSibling(override.getFileName() + DISABLED_SUFFIX);
    }

    // The registry modifier for all datapack entries that were disabled or edited in the config menu
    private static String getModifierFile(RegistryHolder<?> registry)
    {   return "config_menu/" + registry.id().getPath() + ".json";
    }

    private static void setDisabled(RegistryHolder<?> registry, ResourceLocation id, boolean disabled, RegistryAccess registryAccess) throws IOException
    {
        RegistryHolder<RegistryModifierData<?>> modifiers = ModRegistries.REGISTRY_MODIFIER_DATA;
        JsonSource<RegistryModifierData<?>> source = new JsonSource<>();
        Path file = JsonSource.getFolder(modifiers).resolve(getModifierFile(registry));

        Set<ResourceLocation> entries = new TreeSet<>();
        if (Files.exists(file))
        {   entries.addAll(source.readFile(modifiers, getModifierFile(registry), registryAccess).orElseThrow(() -> new IOException("Invalid registry modifier: " + file)).entries());
        }
        if (!(disabled ? entries.add(id) : entries.remove(id))) return;
        if (entries.isEmpty())
        {   Files.delete(file);
            return;
        }
        source.writeFile(modifiers, getModifierFile(registry),
                         new RegistryModifierData<>(registry.key(), List.of(), new NegatableList<>(), List.copyOf(entries),
                                                    List.of(new RegistryModifierData.Operation(RegistryModifierData.Type.DISABLE, new CompoundTag()))), registryAccess);
    }
}
