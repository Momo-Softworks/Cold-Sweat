package com.momosoftworks.coldsweat.util.serialization;

import com.google.common.collect.Multimap;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.config.ConfigLoadingHandler;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.configuration.FuelData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.TomlOps;
import com.momosoftworks.coldsweat.util.math.RegistryMultiMap;
import net.minecraft.block.Block;
import net.minecraft.entity.EntityType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.resources.IResource;
import net.minecraft.resources.IResourceManager;
import net.minecraft.tags.*;
import net.minecraft.util.JSONUtils;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.util.registry.Registry;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.IForgeRegistryEntry;
import org.apache.logging.log4j.util.TriConsumer;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.*;
import java.util.stream.Collectors;

public class ConfigHelper
{
    private ConfigHelper() {}

    /*
     Codecs for a string of comma-separated IDs, i.e. "minecraft:ice,#minecraft:logs,!minecraft:oak_log"
     Unknown IDs are logged and skipped, unless none are valid
     */
    public static final Codec<NegatableList<Either<ITag<Item>, Item>>> ITEM_LIST_CODEC = builtinListCodec(Registry.ITEM_REGISTRY, ForgeRegistries.ITEMS);
    public static final Codec<NegatableList<Either<ITag<Block>, Block>>> BLOCK_LIST_CODEC = builtinListCodec(Registry.BLOCK_REGISTRY, ForgeRegistries.BLOCKS);
    public static final Codec<NegatableList<Either<ITag<EntityType<?>>, EntityType<?>>>> ENTITY_LIST_CODEC = builtinListCodec(Registry.ENTITY_TYPE_REGISTRY, ForgeRegistries.ENTITIES);

    private static <T extends IForgeRegistryEntry<T>> Codec<NegatableList<Either<ITag<T>, T>>> builtinListCodec(RegistryKey<Registry<T>> registryKey, IForgeRegistry<T> registry)
    {
        return idListCodec(registryKey, (ids, onError) -> parseBuiltinIds(registryKey, registry, ids, onError),
                           either -> either.map(tag -> "#" + TagKey.getLocation(registryKey, tag), value -> registry.getKey(value).toString()));
    }

    /**
     * Uses the current dynamic registries
     */
    public static <T> Codec<NegatableList<T>> dynamicIdListCodec(RegistryKey<Registry<T>> registry)
    {
        return idListCodec(registry, (ids, onError) -> parseDynamicIds(registry, RegistryHelper.getDynamicRegistries(), ids, onError),
                           value -> getRegistry(registry, RegistryHelper.getDynamicRegistries()).getKey(value).toString());
    }

    private static <V> Codec<NegatableList<V>> idListCodec(RegistryKey<?> registry, BiFunction<String[], Consumer<String>, NegatableList<V>> parser, Function<V, String> toString)
    {
        return new Codec<NegatableList<V>>()
        {
            @Override
            public <S> DataResult<Pair<NegatableList<V>, S>> decode(DynamicOps<S> ops, S input)
            {
                return ops.getStringValue(input).flatMap(string ->
                {
                    List<String> errors = new ArrayList<>();
                    NegatableList<V> values = parser.apply(string.split(","), errors::add);
                    if (values.isEmpty())
                    {   return DataResult.error(String.join("; ", errors));
                    }
                    errors.forEach(error -> ColdSweat.LOGGER.error("Error parsing config: {}", error));
                    return DataResult.success(Pair.of(values, ops.empty()));
                });
            }

            @Override
            public <S> DataResult<S> encode(NegatableList<V> input, DynamicOps<S> ops, S prefix)
            {
                if (input.isEmpty())
                {   return DataResult.error("No " + registry.location().getPath() + " IDs");
                }
                List<String> ids = new ArrayList<>();
                input.forEach(value -> ids.add(toString.apply(value)), value -> ids.add("!" + toString.apply(value)));
                return ops.mergeToPrimitive(prefix, ops.createString(String.join(",", ids)));
            }
        };
    }

    private static <V> NegatableList<V> parseIds(RegistryKey<?> registry, String[] objects, Function<ResourceLocation, Optional<V>> tagLookup,
                                                 Function<ResourceLocation, Optional<V>> lookup, Consumer<String> onError)
    {
        NegatableList<V> values = new NegatableList<>();
        String type = registry.location().getPath();
        for (String object : objects)
        {
            boolean negate = object.startsWith("!");
            String name = negate ? object.substring(1) : object;
            boolean isTag = name.startsWith("#");
            ResourceLocation id = ResourceLocation.tryParse(isTag ? name.replace("#", "") : name);
            if (id == null)
            {   onError.accept(String.format("%s \"%s\" is not a valid %s", type, name, isTag ? "tag ID" : "ID"));
                continue;
            }
            Optional<V> value = (isTag ? tagLookup : lookup).apply(id);
            if (value.isPresent())
            {   values.add(value.get(), negate);
            }
            else onError.accept(String.format("%s \"%s\" does not exist", type, name));
        }
        return values;
    }

    private static <T extends IForgeRegistryEntry<T>> NegatableList<Either<ITag<T>, T>> parseBuiltinIds(RegistryKey<Registry<T>> registryKey, IForgeRegistry<T> registry,
                                                                                                        String[] objects, Consumer<String> onError)
    {
        return parseIds(registryKey, objects,
                        id -> Optional.of(Either.left(TagKey.create(registryKey, id))),
                        // Registries with a default value return it for unknown IDs
                        id -> registry.containsKey(id) ? Optional.ofNullable(registry.getValue(id)).map(Either::right) : Optional.empty(),
                        onError);
    }

    // Dynamic registries don't have tags
    private static <T> NegatableList<T> parseDynamicIds(RegistryKey<Registry<T>> registry, DynamicRegistries registryAccess, String[] objects, Consumer<String> onError)
    {
        Registry<T> reg = getRegistry(registry, registryAccess);
        return parseIds(registry, objects, id -> Optional.empty(), reg::getOptional, onError);
    }

    // Structures aren't in the dynamic registries
    private static <T> Registry<T> getRegistry(RegistryKey<Registry<T>> key, DynamicRegistries registryAccess)
    {   return registryAccess.registry(key).map(registry -> (Registry<T>) registry).orElseGet(() -> (Registry<T>) Registry.REGISTRY.get(key.location()));
    }

    public static <T> NegatableList<T> parseRegistryItems(RegistryKey<Registry<T>> registry, DynamicRegistries registryAccess, String objects)
    {   return parseRegistryItems(registry, registryAccess, objects.split(","));
    }

    public static <T> NegatableList<T> parseRegistryItems(RegistryKey<Registry<T>> registry, DynamicRegistries registryAccess, String[] objects)
    {   return parseDynamicIds(registry, registryAccess, objects, error -> ColdSweat.LOGGER.error("Error parsing config: {}", error));
    }

    public static <T> ITagCollection<T> getTagsForRegistry(RegistryKey<Registry<T>> registry)
    {
        if (registry.equals(Registry.ITEM_REGISTRY))
        {   return ((ITagCollection<T>) ItemTags.getAllTags());
        }
        else if (registry.equals(Registry.BLOCK_REGISTRY))
        {   return ((ITagCollection<T>) BlockTags.getAllTags());
        }
        else if (registry.equals(Registry.FLUID_REGISTRY))
        {   return ((ITagCollection<T>) FluidTags.getAllTags());
        }
        else if (registry.equals(Registry.ENTITY_TYPE_REGISTRY))
        {   return ((ITagCollection<T>) EntityTypeTags.getAllTags());
        }
        return null;
    }

    public static <T extends IForgeRegistryEntry<T>> NegatableList<Either<ITag<T>, T>> parseBuiltinItems(RegistryKey<Registry<T>> registryKey, IForgeRegistry<T> registry, String objects)
    {   return parseBuiltinItems(registryKey, registry, objects.split(","));
    }

    public static <T extends IForgeRegistryEntry<T>> NegatableList<Either<ITag<T>, T>> parseBuiltinItems(RegistryKey<Registry<T>> registryKey, IForgeRegistry<T> registry, String[] objects)
    {   return parseBuiltinIds(registryKey, registry, objects, error -> ColdSweat.LOGGER.error("Error parsing config: {}", error));
    }

    public static NegatableList<Either<ITag<Block>, Block>> getBlocks(String blocks)
    {   return getBlocks(blocks.split(","));
    }
    public static NegatableList<Either<ITag<Block>, Block>> getBlocks(String[] blocks)
    {   return parseBuiltinItems(Registry.BLOCK_REGISTRY, ForgeRegistries.BLOCKS, blocks);
    }

    public static NegatableList<Either<ITag<Item>, Item>> getItems(String items)
    {   return getItems(items.split(","));
    }
    public static NegatableList<Either<ITag<Item>, Item>> getItems(String[] items)
    {   return parseBuiltinItems(Registry.ITEM_REGISTRY, ForgeRegistries.ITEMS, items);
    }

    public static NegatableList<Either<ITag<EntityType<?>>, EntityType<?>>> getEntityTypes(String entities)
    {   return getEntityTypes(entities.split(","));
    }
    public static NegatableList<Either<ITag<EntityType<?>>, EntityType<?>>> getEntityTypes(String[] entities)
    {   return parseBuiltinItems(Registry.ENTITY_TYPE_REGISTRY, ForgeRegistries.ENTITIES, entities);
    }

    /**
     * @return The decoded value, or empty if it is invalid. Errors are logged.
     */
    public static <T> Optional<T> parseToml(Object toml, Codec<T> codec, String configName)
    {   return codec.parse(TomlOps.INSTANCE, toml).resultOrPartial(error -> ColdSweat.LOGGER.error("Error parsing {} config {}: {}", configName, toml, error));
    }

    /**
     * @return The decoded entries, without any that are invalid
     */
    public static <V extends ConfigData> List<V> parseTomlEntries(List<? extends List<?>> entries, Codec<V> codec, String configName)
    {
        List<V> results = new ArrayList<>();
        for (List<?> entry : entries)
        {
            parseToml(entry, codec, configName).ifPresent(data ->
            {   data.setConfigType(ConfigData.Type.TOML);
                results.add(data);
            });
        }
        return results;
    }

    /**
     * Sets a list-type setting to its value if it is valid
     */
    public static <T> void loadToml(ForgeConfigSpec.ConfigValue<? extends List<?>> config, Codec<T> codec, DynamicHolder<T> holder)
    {   parseToml(config.get(), codec, config.getPath().get(config.getPath().size() - 1)).ifPresent(holder::set);
    }

    public static <T, E> void saveToml(ForgeConfigSpec.ConfigValue<List<? extends E>> config, Codec<T> codec, T value)
    {
        codec.encodeStart(TomlOps.INSTANCE, value)
             .resultOrPartial(error -> ColdSweat.LOGGER.error("Error saving {} config: {}", config.getPath(), error))
             .ifPresent(toml -> config.set((List<E>) toml));
    }

    public static <K extends IForgeRegistryEntry<K>, V extends ConfigData> Multimap<K, V> parseTomlRegistry(ForgeConfigSpec.ConfigValue<List<? extends List<?>>> config, Codec<V> tomlCodec,
                                                                                                            Function<V, NegatableList<Either<ITag<K>, K>>> keyListGetter,
                                                                                                            IForgeRegistry<K> keyRegistry, RegistryHolder<V> valueRegistry)
    {
        Multimap<K, V> dataMap = new RegistryMultiMap<>();
        for (V data : parseTomlEntries(config.get(), tomlCodec, valueRegistry.key().location().getPath()))
        {   RegistryHelper.mapTaggableList(keyListGetter.apply(data)).forEach(ent -> dataMap.put(ent, data));
        }
        // Handle registry modifiers
        ConfigLoadingHandler.modifyEntries(dataMap, valueRegistry);
        return dataMap;
    }

    public static <K, V extends ConfigData> Map<K, V> getRegistryMap(List<? extends List<?>> source, RegistryKey<Registry<K>> keyRegistry,
                                                                     Codec<V> tomlCodec, Function<V, NegatableList<K>> keyListGetter)
    {
        return getRegistryMapLike(source, keyRegistry, tomlCodec, keyListGetter, HashMap::new, HashMap::put);
    }

    public static <K, V extends ConfigData> Multimap<K, V> getRegistryMultimap(List<? extends List<?>> source, RegistryKey<Registry<K>> keyRegistry,
                                                                               Codec<V> tomlCodec, Function<V, NegatableList<K>> keyListGetter)
    {
        return getRegistryMapLike(source, keyRegistry, tomlCodec, keyListGetter, RegistryMultiMap::new, RegistryMultiMap::put);
    }

    private static <K, V extends ConfigData, M> M getRegistryMapLike(List<? extends List<?>> source, RegistryKey<Registry<K>> keyRegistry,
                                                                     Codec<V> tomlCodec, Function<V, NegatableList<K>> keyListGetter,
                                                                     Supplier<M> mapSupplier, TriConsumer<M, K, V> mapAdder)
    {
        M map = mapSupplier.get();
        for (V data : parseTomlEntries(source, tomlCodec, keyRegistry.location().getPath()))
        {
            for (K key : keyListGetter.apply(data).flatList())
            {   mapAdder.accept(map, key, data);
            }
        }
        return map;
    }

    /**
     * Fails if the ID is unknown, unlike the registry's own codec if it has a default value
     */
    public static <T> Codec<T> builtinCodec(Registry<T> registry)
    {
        return ResourceLocation.CODEC.comapFlatMap(id -> registry.getOptional(id).map(DataResult::success)
                                                                 .orElseGet(() -> DataResult.error("Unknown " + registry.key().location().getPath() + " \"" + id + "\"")),
                                                   registry::getKey);
    }

    public static <T extends IForgeRegistryEntry<T>> Codec<Either<ITag<T>, T>> tagOrBuiltinCodec(RegistryKey<Registry<T>> registryKey, Registry<T> registry)
    {
        return Codec.either(Codec.STRING.comapFlatMap(str ->
                                                      {
                                                          if (!str.startsWith("#"))
                                                          {   return DataResult.error("Not a tag key: " + str);
                                                          }
                                                          ResourceLocation tagID = ResourceLocation.tryParse(str.replace("#", ""));
                                                          if (tagID == null) return DataResult.error(String.format("Invalid tag ID \"%s\"", str));
                                                          return DataResult.success(TagKey.create(registryKey, tagID));
                                                      },
                                                      tag -> "#" + TagKey.getLocation(registryKey, tag)),
                            builtinCodec(registry));
    }

    /**
     * Codec for a list of objects from the current dynamic registries. Unknown IDs are logged and skipped, unless none are valid.
     */
    public static <T> Codec<NegatableList<T>> dynamicListCodec(RegistryKey<Registry<T>> registry)
    {
        Codec<Optional<T>> elementCodec = ResourceLocation.CODEC.xmap(id ->
        {
            Optional<T> value = getRegistry(registry, RegistryHelper.getDynamicRegistries()).getOptional(id);
            if (!value.isPresent()) ColdSweat.LOGGER.error("Error parsing config: {} \"{}\" does not exist", registry.location().getPath(), id);
            return value;
        },
        value -> getRegistry(registry, RegistryHelper.getDynamicRegistries()).getKey(value.get()));

        return NegatableList.listCodec(elementCodec).comapFlatMap(list ->
        {
            NegatableList<T> values = new NegatableList<>();
            list.forEach(value -> value.ifPresent(val -> values.add(val, false)), value -> value.ifPresent(val -> values.add(val, true)));
            return values.isEmpty() && !list.isEmpty() ? DataResult.error("No valid " + registry.location().getPath() + " IDs") : DataResult.success(values);
        },
        list -> list.map(Optional::of));
    }

    public static Optional<FuelData> findFirstFuelMatching(DynamicHolder<Multimap<Item, FuelData>> predicates, ItemStack stack)
    {
        for (FuelData predicate : predicates.get().get(stack.getItem()))
        {
            if (predicate.test(stack))
            {   return Optional.of(predicate);
            }
        }
        return Optional.empty();
    }

    public static <T> Optional<T> parseResource(IResourceManager resourceManager, ResourceLocation location, Codec<T> codec)
    {
        if (resourceManager == null)
        {   return Optional.empty();
        }
        try
        {
            IResource resource = resourceManager.getResource(location);
            try (Reader reader = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))
            {
                JsonObject json = JSONUtils.parse(reader);
                DataResult<T> result = codec.parse(JsonOps.INSTANCE, json);
                return result.result();
            }
        }
        catch (IOException e)
        {   ColdSweat.LOGGER.error(new RuntimeException("Failed to load JSON file: " + location, e));
            return Optional.empty();
        }
    }

    public static String concatStringList(List<String> list)
    {
        StringBuilder builder = new StringBuilder();
        Iterator<String> iter = list.iterator();
        while (iter.hasNext())
        {
            builder.append(iter.next());
            if (iter.hasNext())
            {   builder.append(",");
            }
        }
        return builder.toString();
    }

    public static <K, V> V getFirstOrNull(DynamicHolder<Multimap<K, V>> map, K key, Predicate<V> filter)
    {
        Collection<V> values = map.get().get(key).stream().filter(filter).collect(Collectors.toList());
        if (values.isEmpty())
        {   return null;
        }
        return values.iterator().next();
    }
}
