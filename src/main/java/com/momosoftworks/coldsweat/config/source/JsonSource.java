package com.momosoftworks.coldsweat.config.source;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigLoadingHandler;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulationTypeData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData.Source;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.loading.FMLPaths;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.Reader;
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
    public List<Holder<T>> read(RegistryHolder<T> registry, @Nullable RegistryAccess registryAccess)
    {
        List<Holder<T>> entries = new ArrayList<>();
        Path folder = getFolder(registry);
        for (File file : ConfigLoadingHandler.findFilesRecursive(folder.toFile()))
        {
            if (file.getName().endsWith(".json"))
            {   readFile(registry, folder.relativize(file.toPath()).toString().replace('\\', '/'), registryAccess).ifPresent(data -> entries.add(Holder.direct(data)));
            }
        }
        return entries;
    }

    /**
     * @param path The path of the file, relative to the registry's folder
     */
    public Optional<T> readFile(RegistryHolder<T> registry, String path, RegistryAccess registryAccess)
    {
        try (Reader reader = Files.newBufferedReader(getFolder(registry).resolve(path)))
        {
            Optional<T> result = registry.codec().parse(RegistryOps.create(JsonOps.INSTANCE, registryAccess), JsonParser.parseReader(reader))
                                         .resultOrPartial(error -> ColdSweat.LOGGER.error("Error decoding JSON config setting in {} ({}): {}", registry.id(), path, error));
            result.ifPresent(data ->
            {
                data.setConfigType(ConfigData.Type.JSON);
                data.setSource(Source.JSON, path);
                if (data instanceof InsulationTypeData insulationType)
                {   insulationType.setId(getFileId(path));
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
    public Optional<T> readCurrent(ConfigEntry<T> entry, RegistryAccess registryAccess)
    {   return this.readFile(entry.registry(), entry.data().sourceId(), registryAccess);
    }

    @Override
    public String save(RegistryHolder<T> registry, @Nullable ConfigEntry<T> entry, T data, RegistryAccess registryAccess) throws IOException
    {   String path = entry != null ? entry.data().sourceId() : getNewFile(registry, data);
        this.writeFile(registry, path, data, registryAccess);
        return path;
    }

    public void writeFile(RegistryHolder<T> registry, String path, T data, RegistryAccess registryAccess) throws IOException
    {
        JsonElement json = registry.toJson(data, registryAccess).getOrThrow(false, error -> {});
        Path file = getFolder(registry).resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, GSON.toJson(json));
    }

    @Override
    public void remove(ConfigEntry<T> entry, RegistryAccess registryAccess) throws IOException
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
