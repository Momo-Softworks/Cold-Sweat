package com.momosoftworks.coldsweat.config.source;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.compat.CompatManager;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigEntry.State;
import com.momosoftworks.coldsweat.config.ConfigLoadingHandler;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.configuration.RegistryModifierData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData.Source;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import net.minecraft.resources.IResourceManager;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.JSONUtils;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.stream.Collectors;

/**
 * The registry's entries from mods and datapacks.<br>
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
    public List<T> read(RegistryHolder<T> registry, @Nullable DynamicRegistries registryAccess)
    {
        List<T> entries = new ArrayList<>();
        String folder = ColdSweat.MOD_ID + "/" + registry.id().getPath();
        IResourceManager resources = ModRegistries.getResourceManager();
        for (ResourceLocation file : resources.listResources(folder, name -> name.endsWith(".json")))
        {
            ResourceLocation id = new ResourceLocation(file.getNamespace(), file.getPath().substring(folder.length() + 1, file.getPath().length() - ".json".length()));
            try (Reader reader = new InputStreamReader(resources.getResource(file).getInputStream(), StandardCharsets.UTF_8))
            {
                JsonObject json = JSONUtils.parse(reader, true);
                // Entries for missing mods can contain things that don't exist
                if (json.has("required_mods")
                && !ConfigData.REQUIRED_MODS_CODEC.parse(JsonOps.INSTANCE, json.get("required_mods")).result().orElse(new NegatableList<>()).test(CompatManager::modLoaded))
                {   continue;
                }
                registry.codec().parse(JsonOps.INSTANCE, json)
                        .resultOrPartial(error -> ColdSweat.LOGGER.error("Error decoding {} {}: {}", registry.id(), id, error))
                        .ifPresent(data ->
                        {
                            data.setRegistryKey(RegistryKey.create(registry.key(), id));
                            data.setConfigType(ConfigData.Type.JSON);
                            data.setSource(Source.DATAPACK, id.toString());
                            entries.add(data);
                        });
            }
            catch (Exception e)
            {   ColdSweat.LOGGER.error("Failed to load {} {}", registry.id(), id, e);
            }
        }
        return entries;
    }

    @Override
    public Optional<T> readCurrent(ConfigEntry<T> entry, DynamicRegistries registryAccess)
    {
        if (entry.state() != State.EDITED) return Optional.of(entry.data());
        return overrides.readFile(entry.registry(), getOverrideFile(getId(entry)), registryAccess);
    }

    @Override
    public String save(RegistryHolder<T> registry, @Nullable ConfigEntry<T> entry, T data, DynamicRegistries registryAccess) throws IOException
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
    public void remove(ConfigEntry<T> entry, DynamicRegistries registryAccess) throws IOException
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
    public void enable(ConfigEntry<T> entry, DynamicRegistries registryAccess) throws IOException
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
    public void reset(ConfigEntry<T> entry, DynamicRegistries registryAccess) throws IOException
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
        return ConfigLoadingHandler.getRegistryModifiers(registry).stream()
                                   .filter(modifier -> modifier.source() == Source.JSON && modifier.sourceId().equals(getModifierFile(registry)))
                                   .flatMap(modifier -> modifier.entries().stream()).collect(Collectors.toSet());
    }

    private static ResourceLocation getId(ConfigEntry<?> entry)
    {   return new ResourceLocation(entry.data().sourceId());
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

    private static void setDisabled(RegistryHolder<?> registry, ResourceLocation id, boolean disabled, DynamicRegistries registryAccess) throws IOException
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
                         new RegistryModifierData<>(registry.key(), Arrays.asList(), new NegatableList<>(), new ArrayList<>(entries),
                                                    Arrays.asList(new RegistryModifierData.Operation(RegistryModifierData.Type.DISABLE, new CompoundNBT()))), registryAccess);
    }
}
