package com.momosoftworks.coldsweat.config;

import com.google.gson.*;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData.Source;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Remembers the order of each registry's entries, which is stored in the config folder:<br>
 * - "entries" is the order of all entries, which is only present if they were reordered in the config menu<br>
 * - "code" is the order that entries from code were first loaded in, as it might be different each time<br>
 * Entries are kept in these lists if they aren't loaded, in case they are added back.
 */
public class EntryOrder
{
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String TOML_PREFIX = getKey(Source.TOML, "");

    private static final Map<ResourceLocation, EntryOrder> ORDERS = new TreeMap<>();
    private static boolean readable = true;
    private static boolean changed = false;

    private List<String> entries = Arrays.asList();
    private List<String> code = Arrays.asList();

    public static String getKey(Source source, String id)
    {   return source.name().toLowerCase(Locale.ROOT) + "/" + id;
    }
    public static boolean isToml(String key)
    {   return key.startsWith(TOML_PREFIX);
    }

    /**
     * @return The order from the config menu. Empty if the registry's entries weren't reordered
     */
    public static List<String> getEntries(ResourceLocation registry)
    {   return ORDERS.getOrDefault(registry, new EntryOrder()).entries;
    }
    public static List<String> getCode(ResourceLocation registry)
    {   return ORDERS.getOrDefault(registry, new EntryOrder()).code;
    }

    public static void setEntries(ResourceLocation registry, List<String> keys)
    {   ORDERS.computeIfAbsent(registry, id -> new EntryOrder()).entries = numberDuplicates(keys);
        changed = true;
    }
    public static void setCode(ResourceLocation registry, List<String> keys)
    {   ORDERS.computeIfAbsent(registry, id -> new EntryOrder()).code = new ArrayList<>(keys);
        changed = true;
    }
    public static void reset(ResourceLocation registry)
    {   ORDERS.remove(registry);
        changed = true;
    }

    /**
     * Sorts items by the order of their keys. Those that aren't in the order stay after the item that they currently follow.
     */
    public static <T> List<T> sort(List<T> items, List<String> keys, List<String> order)
    {
        Map<String, T> itemsByKey = new HashMap<>();
        for (int i = 0; i < items.size(); i++)
        {   itemsByKey.put(keys.get(i), items.get(i));
        }
        return merge(order, keys).stream().filter(itemsByKey::containsKey).map(itemsByKey::get).collect(Collectors.toList());
    }

    /**
     * Adds the missing keys from the second list to the first, after the ones that they follow
     */
    public static List<String> merge(List<String> order, List<String> keys)
    {
        List<String> merged = new ArrayList<>(order);
        for (int i = 0; i < keys.size(); i++)
        {
            if (merged.contains(keys.get(i))) continue;
            merged.add(i == 0 ? 0 : merged.indexOf(keys.get(i - 1)) + 1, keys.get(i));
        }
        return merged;
    }

    /**
     * Makes the keys of identical TOML entries unique. Other keys already are
     */
    public static List<String> numberDuplicates(List<String> keys)
    {
        Map<String, Integer> counts = new HashMap<>();
        return keys.stream().map(key ->
        {
            if (!isToml(key)) return key;
            String base = key.replaceFirst("-\\d+$", "");
            int count = counts.merge(base, 1, Integer::sum);
            return count == 1 ? base : base + "-" + count;
        }).collect(Collectors.toList());
    }

    private static Path getFile()
    {   return FMLPaths.CONFIGDIR.get().resolve("coldsweat/entry_order.json");
    }

    public static void load()
    {
        ORDERS.clear();
        readable = true;
        changed = false;
        if (!Files.exists(getFile())) return;
        try (Reader reader = Files.newBufferedReader(getFile()))
        {
            for (Map.Entry<String, JsonElement> entry : new JsonParser().parse(reader).getAsJsonObject().entrySet())
            {
                EntryOrder order = new EntryOrder();
                order.entries = numberDuplicates(readKeys(entry.getValue().getAsJsonObject(), "entries"));
                order.code = readKeys(entry.getValue().getAsJsonObject(), "code");
                ORDERS.put(new ResourceLocation(entry.getKey()), order);
            }
        }
        catch (Exception e)
        {   ColdSweat.LOGGER.error("Failed to read the order of config entries from {}. Fix or delete this file to reorder entries", getFile(), e);
            ORDERS.clear();
            readable = false;
        }
    }

    private static List<String> readKeys(JsonObject json, String name)
    {
        Set<String> keys = new LinkedHashSet<>();
        if (json.has(name))
        {   json.getAsJsonArray(name).forEach(key -> keys.add(key.getAsString()));
        }
        return new ArrayList<>(keys);
    }

    /**
     * Writes the order to the config folder if it was changed
     */
    public static void save() throws IOException
    {
        if (!changed) return;
        // Don't replace the file if the user made a mistake in it
        if (!readable) throw new IOException("Invalid file: " + getFile());

        JsonObject json = new JsonObject();
        ORDERS.forEach((registry, order) ->
        {
            JsonObject registryJson = new JsonObject();
            if (!order.entries.isEmpty()) registryJson.add("entries", GSON.toJsonTree(order.entries));
            if (!order.code.isEmpty()) registryJson.add("code", GSON.toJsonTree(order.code));
            json.add(registry.toString(), registryJson);
        });
        Path tempFile = getFile().resolveSibling(getFile().getFileName() + ".tmp");
        Files.createDirectories(getFile().getParent());
        Files.write(tempFile, GSON.toJson(json).getBytes(StandardCharsets.UTF_8));
        Files.move(tempFile, getFile(), StandardCopyOption.REPLACE_EXISTING);
        changed = false;
    }
}
