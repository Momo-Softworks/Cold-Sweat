package com.momosoftworks.coldsweat.data;

import com.google.common.base.Suppliers;
import com.google.common.collect.Streams;
import com.google.common.hash.Hashing;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.annotation.Internal;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigEntry.State;
import com.momosoftworks.coldsweat.config.ConfigLoadingHandler;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.config.source.ConfigSource;
import com.momosoftworks.coldsweat.config.source.DatapackSource;
import com.momosoftworks.coldsweat.config.source.JsonSource;
import com.momosoftworks.coldsweat.config.source.TomlSource;
import com.momosoftworks.coldsweat.data.codec.configuration.BlockTempData;
import com.momosoftworks.coldsweat.data.codec.configuration.RegistryModifierData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData.Source;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.RegistryList;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.ListNBT;
import net.minecraft.nbt.INBT;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.ResourceLocation;
import com.momosoftworks.coldsweat.util.serialization.TagKey;
import net.minecraft.tags.ITag;
import net.minecraftforge.registries.IForgeRegistryEntry;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Defines a type of config that can be defined via TOML, JSON, datapacks, or code.<br>
 * Handles loading, storing, syncing, and editing its entries.
 */
public class RegistryHolder<V extends ConfigData>
{
    @Nullable private volatile List<ConfigEntry<V>> entries = null; // Null until configs are loaded
    // Marks IDs that were generated for entries added by code
    private static final String HASH_PREFIX = "#";

    private final RegistryKey<Registry<V>> key;
    private final Codec<V> codec;
    private final Codec<V> streamCodec;
    private final Class<V> type;
    private boolean synced = false;

    private final JsonSource<V> jsonSource = new JsonSource<>();
    private final DatapackSource<V> datapackSource = new DatapackSource<>(jsonSource);
    private Supplier<List<TomlSource<V>>> tomlSources = Arrays::asList;
    private Consumer<List<ConfigEntry<V>>> loadListener = entries -> {};

    private RegistryKey<? extends Registry<?>> elementRegistry = null;
    private Function<V, ? extends RegistryList<?>> idGetter = data -> new RegistryList<>();

    public RegistryHolder(RegistryKey<Registry<V>> key, Codec<V> codec, Class<V> type)
    {   this.key = key;
        this.codec = codec;
        this.streamCodec = ConfigData.createStreamCodec(codec);
        this.type = type;
    }

    /**
     * Adds a TOML config to which this registry will read and write entries.
     */
    public RegistryHolder<V> withToml(Supplier<List<TomlSource<V>>> sources)
    {   this.tomlSources = Suppliers.memoize(() -> sources.get().stream().filter(source -> source.config() != null).collect(Collectors.toList()));
        return this;
    }

    /**
     * Allows values of this registry to be bound to elements from the given registry (i.e. configs for blocks/items)<br>
     * IDs that don't exist are shown as missing in the config menu, and are kept when entries are edited<br>
     * See {@link ModRegistries#INSULATOR_DATA}
     */
    public <E> RegistryHolder<V> withElements(RegistryKey<Registry<E>> registry, Function<V, RegistryList<E>> getter)
    {   this.elementRegistry = registry;
        this.idGetter = getter;
        return this;
    }

    /**
     * Sends the registry's entries to clients
     */
    public RegistryHolder<V> synced()
    {   this.synced = true;
        return this;
    }

    /**
     * Sets an action to run on the server when the registry's entries are loaded, before any config settings are filled from them
     */
    public RegistryHolder<V> onLoad(Consumer<List<ConfigEntry<V>>> listener)
    {   this.loadListener = listener;
        return this;
    }

    public RegistryKey<Registry<V>> key()
    {   return key;
    }
    public ResourceLocation id()
    {   return key.location();
    }
    public Codec<V> codec()
    {   return codec;
    }
    public Codec<V> streamCodec()
    {   return streamCodec;
    }
    public Class<V> type()
    {   return type;
    }
    public boolean isSynced()
    {   return synced;
    }

    /**
     * @return All of the registry's entries, including those that are disabled.<br>
     * On the client, this is empty for registries that aren't {@link #synced() synced}
     */
    public List<ConfigEntry<V>> entries()
    {   List<ConfigEntry<V>> entries = this.entries;
        return entries != null ? entries : Arrays.asList();
    }

    /**
     * @return The contents of all entries that are used. If configs haven't been loaded, these are read from TOML
     */
    public List<V> getLoaded(@Nullable DynamicRegistries registryAccess)
    {
        List<ConfigEntry<V>> entries = this.entries;
        if (entries == null)
        {   entries = this.readToml(registryAccess);
        }
        return entries.stream().map(entry -> entry.loaded().orElse(null)).filter(Objects::nonNull).collect(Collectors.toList());
    }

    /**
     * @return The registry's JSON entries, from both the config folder and datapacks
     */
    public List<V> collect(DynamicRegistries registryAccess)
    {
        List<V> collected = new ArrayList<>(jsonSource.read(this, registryAccess));
        collected.addAll(datapackSource.read(this, registryAccess));
        // Default entries load last
        collected.sort(Comparator.comparing(data -> data.registryKey().map(key -> key.location().getPath().startsWith("default") ? 1 : 0).orElse(0)));
        return collected;
    }

    /**
     * Creates the registry's entries from the given data and from TOML, ordered by priority
     */
    public void load(Collection<V> collected, DynamicRegistries registryAccess)
    {
        List<ConfigEntry<V>> entries = new ArrayList<>();
        collected = collected.stream().filter(ConfigData::areRequiredModsLoaded).collect(Collectors.toList());

        // Datapack entries that were disabled in the config menu, mapped to the files that override them
        Set<ResourceLocation> disabled = datapackSource.getDisabled(this);
        Map<String, ResourceLocation> overrides = new HashMap<>();
        collected.stream().map(V::registryId).filter(disabled::contains).forEach(id -> overrides.put(DatapackSource.getOverrideFile(id), id));
        Set<ResourceLocation> overridden = collected.stream().filter(data -> data.source() == Source.JSON).map(data -> overrides.get(data.sourceId())).filter(Objects::nonNull).collect(Collectors.toSet());

        Set<String> codeIds = new HashSet<>();
        for (V data : collected)
        {
            boolean edited = data.source() == Source.JSON && overrides.containsKey(data.sourceId());
            if (edited)
            {   data.setSource(Source.DATAPACK, overrides.get(data.sourceId()).toString());
            }
            else if (data.source() == Source.CODE)
            {   this.assignCodeId(data, codeIds, registryAccess);
            }
            V loaded = this.applyModifiers(data).orElse(null);
            ResourceLocation id = data.registryId();
            // Edited entries are represented by their override
            if (id != null && overridden.contains(id)) continue;
            State state = edited ? State.EDITED
                        : id != null && disabled.contains(id) ? State.DISABLED
                        : loaded == null ? State.LOCKED
                        : State.ACTIVE;
            // User-defined entries are shown as they are in the file
            entries.add(new ConfigEntry<>(this, state, id != null && loaded != null ? loaded : data, loaded));
        }
        // TOML has the lowest priority, so datapacks and scripts can override it
        entries.addAll(this.readToml(registryAccess));

        loadListener.accept(entries);
        this.entries = new ArrayList<>(entries);
        this.logEntries();
    }

    private List<ConfigEntry<V>> readToml(@Nullable DynamicRegistries registryAccess)
    {
        List<ConfigEntry<V>> entries = new ArrayList<>();
        for (TomlSource<V> source : tomlSources.get())
        {
            for (V data : source.read(this, registryAccess))
            {   V loaded = this.applyModifiers(data).orElse(null);
                entries.add(new ConfigEntry<>(this, loaded != null ? State.ACTIVE : State.LOCKED, data, loaded));
            }
        }
        return entries;
    }

    /**
     * Applies all matching registry modifiers to the entry
     * @return Empty if the entry is disabled
     */
    public Optional<V> applyModifiers(V data)
    {
        for (RegistryModifierData<V> modifier : ConfigLoadingHandler.getRegistryModifiers(this))
        {
            if (!modifier.matches(data)) continue;
            V modified = modifier.applyModifications(data);
            if (modified == null) return Optional.empty();
            if (modified == data) continue;
            // This isn't part of the codec
            modified.copyMetadata(data);
            data = modified;
        }
        return Optional.of(data);
    }

    private void logEntries()
    {
        List<V> loaded = this.getLoaded(null);
        String names = loaded.stream().filter(data -> data.source() != Source.TOML).map(ConfigData::sourceId).collect(Collectors.joining(", "));
        ColdSweat.LOGGER.info("Loaded {} entries for {}{}", loaded.size(), this.id(), names.isEmpty() ? "" : ": [" + names + "]");
        loaded.forEach(data ->
        {
            List<String> missing = new ArrayList<>();
            this.getIds(data).missing().forEach(key -> missing.add(key.location().toString()), key -> missing.add(key.location().toString()));
            if (!missing.isEmpty())
            {   ColdSweat.LOGGER.warn("{} {} has IDs that don't exist: {}", this.id(), data.sourceId(), missing);
            }
        });
        // Print contents of entries from outside of datapacks
        loaded.stream().filter(data -> data.source() == Source.JSON || data.source() == Source.CODE).forEach(data -> ColdSweat.LOGGER.debug("- {}: {}", data.sourceId(), data));
    }

    /**
     * Adds entries from code that are only listed, and aren't loaded by the registry
     * @param first Entries that are used before all others
     * @param last Entries that are used after all others
     */
    @Internal
    public void addCodeEntries(List<ConfigEntry<V>> first, List<ConfigEntry<V>> last, DynamicRegistries registryAccess)
    {
        Set<String> codeIds = this.entries().stream().map(ConfigEntry::data).filter(data -> data.source() == Source.CODE).map(ConfigData::sourceId).collect(Collectors.toSet());
        List<ConfigEntry<V>> entries = new ArrayList<>(first);
        entries.addAll(last);
        entries.forEach(entry -> this.assignCodeId(entry.data(), codeIds, registryAccess));
        entries.addAll(first.size(), this.entries());
        this.entries = new ArrayList<>(entries);
    }

    // Entries that were added without an ID are identified by their contents
    private void assignCodeId(V data, Set<String> usedIds, DynamicRegistries registryAccess)
    {
        boolean hasId = !data.sourceId().isEmpty() && !data.sourceId().startsWith(HASH_PREFIX);
        String id = hasId ? data.sourceId() : HASH_PREFIX + this.getContentHash(data, registryAccess);
        String uniqueId = id;
        for (int i = 2; !usedIds.add(uniqueId); i++)
        {   uniqueId = id + "-" + i;
        }
        data.setSource(Source.CODE, uniqueId);
        if (uniqueId.equals(id)) return;
        if (hasId)
        {   ColdSweat.LOGGER.error("{} has multiple entries with the ID \"{}\"", this.id(), id);
        }
        else ColdSweat.LOGGER.warn("{} has multiple entries from code that look the same, so their order might change. Register them with IDs to prevent this: {}", this.id(), data);
    }

    private String getContentHash(V data, DynamicRegistries registryAccess)
    {
        JsonObject json = this.toJson(data, registryAccess).result().orElseGet(JsonObject::new);
        String type = "";
        if (data instanceof BlockTempData && ((BlockTempData) data).blockTemp().isPresent())
        {   BlockTempData blockTemp = (BlockTempData) data;
            type = blockTemp.blockTemp().get().getClass().getName();
            // This is the default, so it changes with the setting
            if (blockTemp.range() == ConfigSettings.BLOCK_RANGE.get()) json.remove("range");
        }
        return Hashing.sha256().hashString(type + toSortedString(json), StandardCharsets.UTF_8).toString().substring(0, 16);
    }

    // Some lists are made from sets, which don't have a consistent order
    private static String toSortedString(JsonElement json)
    {
        if (json instanceof JsonObject)
        {   return ((JsonObject) json).entrySet().stream().map(entry -> entry.getKey() + ":" + toSortedString(entry.getValue())).sorted().collect(Collectors.joining(",", "{", "}"));
        }
        if (json instanceof JsonArray)
        {   return Streams.stream((JsonArray) json).map(RegistryHolder::toSortedString).sorted().collect(Collectors.joining(",", "[", "]"));
        }
        return json.toString();
    }

    public ListNBT encodeEntries(DynamicRegistries registryAccess)
    {
        ListNBT list = new ListNBT();
        for (ConfigEntry<V> entry : this.entries())
        {   entry.encode(registryAccess).resultOrPartial(error -> ColdSweat.LOGGER.error("Error encoding {} {}: {}", this.id(), entry.data().sourceId(), error))
                 .ifPresent(list::add);
        }
        return list;
    }

    /**
     * Replaces the client's entries with those from the server
     */
    public void decodeEntries(ListNBT list, DynamicRegistries registryAccess)
    {
        if (!synced)
        {   this.entries = null;
            return;
        }
        List<ConfigEntry<V>> entries = new ArrayList<>();
        for (INBT tag : list)
        {   ConfigEntry.decode(this, (CompoundNBT) tag, registryAccess)
                       .resultOrPartial(error -> ColdSweat.LOGGER.error("Error decoding {} {}: {}", this.id(), ((CompoundNBT) tag).getCompound("data").getCompound("metadata").getString("source_id"), error))
                       .ifPresent(entries::add);
        }
        this.entries = new ArrayList<>(entries);
    }

    /**
     * Saves an entry to its source, or moves it if the format is different. Configs must be reloaded afterward.
     * @param entry The entry to replace, or null to create a new one
     */
    public void save(@Nullable ConfigEntry<V> entry, V data, boolean toml, DynamicRegistries registryAccess) throws IOException
    {
        if (entry != null) this.checkUnchanged(entry, registryAccess);
        ConfigSource<V> current = entry != null ? this.getSource(entry) : null;
        ConfigSource<V> target = toml ? this.getTomlSource(data).orElseThrow(() -> new IllegalArgumentException("This config can't be stored as TOML"))
                               : current == null || current instanceof TomlSource ? jsonSource
                               : current;
        // The new entry is written before the old one is removed, so nothing is lost if this fails
        target.save(this, current == target ? entry : null, data, registryAccess);
        if (current != null && current != target)
        {   current.remove(entry, registryAccess);
        }
    }

    /**
     * Deletes user-defined entries, and disables datapack entries. Configs must be reloaded afterward.
     */
    public void remove(ConfigEntry<V> entry, DynamicRegistries registryAccess) throws IOException
    {   this.checkUnchanged(entry, registryAccess);
        this.getSource(entry).remove(entry, registryAccess);
    }

    /**
     * Re-enables a datapack entry, along with any edits it had. Configs must be reloaded afterward.
     */
    public void enable(ConfigEntry<V> entry, DynamicRegistries registryAccess) throws IOException
    {   datapackSource.enable(entry, registryAccess);
    }

    /**
     * Restores a datapack entry to its original state. Configs must be reloaded afterward.
     */
    public void reset(ConfigEntry<V> entry, DynamicRegistries registryAccess) throws IOException
    {   datapackSource.reset(entry, registryAccess);
    }

    // Entries that were changed since configs were last loaded can't be edited, as the changes would be lost
    private void checkUnchanged(ConfigEntry<V> entry, DynamicRegistries registryAccess)
    {
        Optional<JsonObject> current = this.getSource(entry).readCurrent(entry, registryAccess).flatMap(data -> this.toJson(data, registryAccess).result());
        if (!current.isPresent() || !current.equals(this.toJson(entry.data(), registryAccess).result()))
        {   throw new IllegalStateException("The config file was changed. Run \"/coldsweat reload\" and try again");
        }
    }

    private ConfigSource<V> getSource(ConfigEntry<V> entry)
    {
        switch (entry.data().source())
        {
            case TOML : return tomlSources.get().stream().filter(source -> source.contains(entry)).findFirst().get();
            case JSON : return jsonSource;
            case DATAPACK : return datapackSource;
            case CODE : throw new IllegalArgumentException("This entry can't be edited");
            default: throw new IllegalArgumentException();
        }
    }

    /**
     * @return The registry that the entries' elements are in. Requires a world to be loaded
     */
    public <E> Registry<E> elementRegistry()
    {   return RegistryHelper.getRegistry((RegistryKey<Registry<E>>) elementRegistry);
    }

    /**
     * @return The items or blocks that the entry is for
     */
    public <E> NegatableList<Either<ITag<E>, E>> getElements(V data)
    {   return this.<E>getIds(data).entries();
    }

    /**
     * @return All of the entry's elements, including those that don't exist
     */
    public <E> RegistryList<E> getIds(V data)
    {   return (RegistryList<E>) idGetter.apply(data);
    }

    /**
     * @return The name for a new file that contains the entry, which is based on its first item or block
     */
    public String getDefaultName(V data)
    {
        String fallback = this.id().getPath().substring(this.id().getPath().lastIndexOf('/') + 1);
        if (elementRegistry == null) return fallback;
        return this.<Object>getElements(data).first().map(either -> either.map(tag -> TagKey.getLocation(RegistryKey.createRegistryKey(elementRegistry.getRegistryName()), tag).getPath(),
                                                                               element -> element == null ? "any" : ((IForgeRegistryEntry<?>) element).getRegistryName().getPath()))
                   .orElse(fallback).replace('/', '_');
    }

    /**
     * @return The TOML setting that the entry would be stored in, if there is one
     */
    public Optional<TomlSource<V>> getTomlSource(V data)
    {   return tomlSources.get().stream().filter(source -> source.filter().test(data)).findFirst();
    }

    /**
     * @return The entry as it would appear in a JSON file
     */
    public DataResult<JsonObject> toJson(V data, DynamicRegistries registryAccess)
    {   return this.codec().encodeStart(JsonOps.INSTANCE, data).map(JsonElement::getAsJsonObject);
    }

    public DataResult<V> fromJson(JsonObject json, DynamicRegistries registryAccess)
    {   return this.codec().parse(JsonOps.INSTANCE, json);
    }

    /**
     * @return The names of the entry's properties that would change if it was stored as TOML
     */
    public DataResult<List<String>> getTomlLosses(V data, DynamicRegistries registryAccess)
    {
        return this.getTomlSource(data).map(DataResult::success).orElseGet(() -> DataResult.error("This config can't be stored as TOML"))
                   .flatMap(source -> source.encode(data, registryAccess).flatMap(toml -> source.decode(toml, registryAccess)))
                   .flatMap(converted -> this.toJson(converted, registryAccess))
                   .flatMap(converted -> this.toJson(data, registryAccess).map(original ->
                   {
                       Set<String> keys = new TreeSet<>();
                       original.entrySet().forEach(entry -> keys.add(entry.getKey()));
                       converted.entrySet().forEach(entry -> keys.add(entry.getKey()));
                       keys.removeIf(key -> Objects.equals(original.get(key), converted.get(key)));
                       return new ArrayList<>(keys);
                   }));
    }
}
