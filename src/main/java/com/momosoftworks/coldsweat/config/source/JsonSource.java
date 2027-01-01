package com.momosoftworks.coldsweat.config.source;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigLoadingHandler;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulationTypeData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData.Source;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.JSONUtils;
import net.minecraftforge.fml.loading.FMLPaths;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The registry's folder in the config folder, which contains a JSON file for each entry
 */
public class JsonSource<T extends ConfigData> implements ConfigSource<T>
{
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    @Override
    public Source type()
    {   return Source.JSON;
    }

    @Override
    public List<T> read(RegistryHolder<T> registry, @Nullable DynamicRegistries registryAccess)
    {
        List<T> entries = new ArrayList<>();
        Path folder = getFolder(registry);
        for (File file : ConfigLoadingHandler.findFilesRecursive(folder.toFile()))
        {
            if (file.getName().endsWith(".json"))
            {   readFile(registry, folder.relativize(file.toPath()).toString().replace('\\', '/'), registryAccess).ifPresent(entries::add);
            }
        }
        return entries;
    }

    /**
     * @param path The path of the file, relative to the registry's folder
     */
    public Optional<T> readFile(RegistryHolder<T> registry, String path, DynamicRegistries registryAccess)
    {
        try (Reader reader = Files.newBufferedReader(getFolder(registry).resolve(path)))
        {
            Optional<T> result = registry.codec().parse(JsonOps.INSTANCE, JSONUtils.parse(reader, true))
                                         .resultOrPartial(error -> ColdSweat.LOGGER.error("Error decoding JSON config setting in {} ({}): {}", registry.id(), path, error));
            result.ifPresent(data ->
            {
                data.setConfigType(ConfigData.Type.JSON);
                data.setSource(Source.JSON, path);
                if (data instanceof InsulationTypeData)
                {
                    InsulationTypeData insulationType = (InsulationTypeData) data;
                    insulationType.setId(getFileId(path));
                }
            });
            return result;
        }
        catch (Exception e)
        {   ColdSweat.LOGGER.error("Failed to parse JSON config setting in {}: {}", registry.id(), path, e);
            return Optional.empty();
        }
    }

    @Override
    public Optional<T> readCurrent(ConfigEntry<T> entry, DynamicRegistries registryAccess)
    {   return this.readFile(entry.registry(), entry.data().sourceId(), registryAccess);
    }

    @Override
    public String save(RegistryHolder<T> registry, @Nullable ConfigEntry<T> entry, T data, DynamicRegistries registryAccess) throws IOException
    {   String path = entry != null ? entry.data().sourceId() : getNewFile(registry, data);
        this.writeFile(registry, path, data, registryAccess);
        return path;
    }

    public void writeFile(RegistryHolder<T> registry, String path, T data, DynamicRegistries registryAccess) throws IOException
    {
        JsonElement json = registry.toJson(data, registryAccess).getOrThrow(false, error -> {});
        Path file = getFolder(registry).resolve(path);
        Files.createDirectories(file.getParent());
        Files.write(file, GSON.toJson(json).getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public void remove(ConfigEntry<T> entry, DynamicRegistries registryAccess) throws IOException
    {   Files.delete(getFolder(entry.registry()).resolve(entry.data().sourceId()));
    }

    /**
     * @return The folder for the registry's user-defined entries
     */
    public static Path getFolder(RegistryHolder<?> registry)
    {   return FMLPaths.CONFIGDIR.get().resolve(registry.id().getNamespace().replace("_", "") + "/data").resolve(registry.id().getPath());
    }

    private String getNewFile(RegistryHolder<T> registry, T data)
    {
        String name = registry.getDefaultName(data);
        String path = name + ".json";
        for (int i = 2; Files.exists(getFolder(registry).resolve(path)); i++)
        {   path = name + "_" + i + ".json";
        }
        return path;
    }

    @Nullable
    private static ResourceLocation getFileId(String path)
    {
        String name = path.substring(0, path.length() - ".json".length());
        ResourceLocation id = DatapackSource.isOverride(path) ? DatapackSource.getOverriddenId(name)
                                                              : ResourceLocation.tryParse(ColdSweat.MOD_ID + ":" + name);
        if (id == null)
        {   ColdSweat.LOGGER.error("Invalid file name for ID-based config entry: {}", path);
        }
        return id;
    }
}
