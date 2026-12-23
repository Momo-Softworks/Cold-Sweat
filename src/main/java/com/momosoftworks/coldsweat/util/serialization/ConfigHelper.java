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
import com.momosoftworks.coldsweat.config.spec.CSConfigSpec;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.configuration.FuelData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.TomlOps;
import com.momosoftworks.coldsweat.util.math.RegistryMultiMap;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.apache.logging.log4j.util.TriConsumer;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class ConfigHelper
{
    private ConfigHelper() {}

    /*
     Codecs for a string of comma-separated IDs, i.e. "minecraft:ice,#minecraft:logs,!minecraft:oak_log"
     Unknown IDs are logged and skipped, unless none are valid
     */
    public static final Codec<NegatableList<Either<TagKey<Item>, Item>>> ITEM_LIST_CODEC = builtinListCodec(Registries.ITEM, BuiltInRegistries.ITEM);
    public static final Codec<NegatableList<Either<TagKey<Block>, Block>>> BLOCK_LIST_CODEC = builtinListCodec(Registries.BLOCK, BuiltInRegistries.BLOCK);
    public static final Codec<NegatableList<Either<TagKey<EntityType<?>>, EntityType<?>>>> ENTITY_LIST_CODEC = builtinListCodec(Registries.ENTITY_TYPE, BuiltInRegistries.ENTITY_TYPE);

    private static <T> Codec<NegatableList<Either<TagKey<T>, T>>> builtinListCodec(ResourceKey<Registry<T>> registryKey, Registry<T> registry)
    {   return idListCodec(registryKey, ops -> Optional.of(id -> getBuiltin(registry, id)), registry::getKey);
    }

    /**
     * Must be decoded with {@link RegistryOps}
     */
    public static <T> Codec<NegatableList<Either<TagKey<T>, OptionalHolder<T>>>> holderListCodec(ResourceKey<Registry<T>> registry)
    {
        return idListCodec(registry,
                           ops -> ops instanceof RegistryOps<?> registryOps
                                  ? registryOps.getter(registry).map(getter -> id -> getter.get(ResourceKey.create(registry, id)).map(OptionalHolder::ofHolder))
                                  : Optional.empty(),
                           holder -> holder.key().location());
    }

    private static <T, V> Codec<NegatableList<Either<TagKey<T>, V>>> idListCodec(ResourceKey<Registry<T>> registry,
                                                                                 Function<DynamicOps<?>, Optional<Function<ResourceLocation, Optional<V>>>> lookupGetter,
                                                                                 Function<V, ResourceLocation> idGetter)
    {
        return new Codec<>()
        {
            @Override
            public <S> DataResult<Pair<NegatableList<Either<TagKey<T>, V>>, S>> decode(DynamicOps<S> ops, S input)
            {
                Function<ResourceLocation, Optional<V>> lookup = lookupGetter.apply(ops).orElse(null);
                if (lookup == null)
                {   return DataResult.error(() -> "Can't access registry " + registry.location());
                }
                return ops.getStringValue(input).flatMap(string ->
                {
                    List<String> errors = new ArrayList<>();
                    NegatableList<Either<TagKey<T>, V>> values = parseIds(registry, string.split(","), lookup, errors::add);
                    if (values.isEmpty())
                    {   return DataResult.error(() -> String.join("; ", errors));
                    }
                    errors.forEach(error -> ColdSweat.LOGGER.error("Error parsing config: {}", error));
                    return DataResult.success(Pair.of(values, ops.empty()));
                });
            }

            @Override
            public <S> DataResult<S> encode(NegatableList<Either<TagKey<T>, V>> input, DynamicOps<S> ops, S prefix)
            {
                if (input.isEmpty())
                {   return DataResult.error(() -> "No " + registry.location().getPath() + " IDs");
                }
                Function<Either<TagKey<T>, V>, String> toString = either -> either.map(tag -> "#" + tag.location(), value -> idGetter.apply(value).toString());
                List<String> ids = new ArrayList<>();
                input.forEach(value -> ids.add(toString.apply(value)), value -> ids.add("!" + toString.apply(value)));
                return ops.mergeToPrimitive(prefix, ops.createString(String.join(",", ids)));
            }
        };
    }

    private static <T, V> NegatableList<Either<TagKey<T>, V>> parseIds(ResourceKey<Registry<T>> registry, String[] objects,
                                                                       Function<ResourceLocation, Optional<V>> lookup, Consumer<String> onError)
    {
        NegatableList<Either<TagKey<T>, V>> values = new NegatableList<>();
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
            if (isTag)
            {   values.add(Either.left(TagKey.create(registry, id)), negate);
                continue;
            }
            lookup.apply(id).ifPresentOrElse(value -> values.add(Either.right(value), negate),
                                             () -> onError.accept(String.format("%s \"%s\" does not exist", type, name)));
        }
        return values;
    }

    // Registries with a default value return it for unknown IDs
    private static <T> Optional<T> getBuiltin(Registry<T> registry, ResourceLocation id)
    {   return registry.getOptional(id);
    }

    public static <T> NegatableList<Either<TagKey<T>, OptionalHolder<T>>> parseRegistryItems(ResourceKey<Registry<T>> registry, RegistryAccess registryAccess, String objects)
    {   return parseRegistryItems(registry, registryAccess, objects.split(","));
    }

    public static <T> NegatableList<Either<TagKey<T>, OptionalHolder<T>>> parseRegistryItems(ResourceKey<Registry<T>> registry, RegistryAccess registryAccess, String[] objects)
    {
        Registry<T> reg = registryAccess.registryOrThrow(registry);
        return parseIds(registry, objects, id -> reg.getHolder(ResourceKey.create(registry, id)).map(OptionalHolder::ofHolder),
                        error -> ColdSweat.LOGGER.error("Error parsing config: {}", error));
    }

    public static <T> NegatableList<Either<TagKey<T>, T>> parseBuiltinItems(ResourceKey<Registry<T>> registryKey, Registry<T> registry, String objects)
    {   return parseBuiltinItems(registryKey, registry, objects.split(","));
    }

    public static <T> NegatableList<Either<TagKey<T>, T>> parseBuiltinItems(ResourceKey<Registry<T>> registryKey, Registry<T> registry, String[] objects)
    {   return parseIds(registryKey, objects, id -> getBuiltin(registry, id), error -> ColdSweat.LOGGER.error("Error parsing config: {}", error));
    }

    public static NegatableList<Either<TagKey<Block>, Block>> getBlocks(String blocks)
    {   return getBlocks(blocks.split(","));
    }
    public static NegatableList<Either<TagKey<Block>, Block>> getBlocks(String[] blocks)
    {   return parseBuiltinItems(Registries.BLOCK, BuiltInRegistries.BLOCK, blocks);
    }

    public static NegatableList<Either<TagKey<Item>, Item>> getItems(String items)
    {   return getItems(items.split(","));
    }
    public static NegatableList<Either<TagKey<Item>, Item>> getItems(String[] items)
    {   return parseBuiltinItems(Registries.ITEM, BuiltInRegistries.ITEM, items);
    }

    public static NegatableList<Either<TagKey<EntityType<?>>, EntityType<?>>> getEntityTypes(String entities)
    {   return getEntityTypes(entities.split(","));
    }
    public static NegatableList<Either<TagKey<EntityType<?>>, EntityType<?>>> getEntityTypes(String[] entities)
    {   return parseBuiltinItems(Registries.ENTITY_TYPE, BuiltInRegistries.ENTITY_TYPE, entities);
    }

    /**
     * @return The decoded value, or empty if it is invalid. Errors are logged.
     */
    public static <T> Optional<T> parseToml(Object toml, Codec<T> codec, DynamicOps<Object> ops, String configName)
    {   return codec.parse(ops, toml).resultOrPartial(error -> ColdSweat.LOGGER.error("Error parsing {} config {}: {}", configName, toml, error));
    }

    /**
     * @return The decoded entries, without any that are invalid
     */
    public static <V extends ConfigData> List<V> parseTomlEntries(List<? extends List<?>> entries, Codec<V> codec, DynamicOps<Object> ops, String configName)
    {
        List<V> results = new ArrayList<>();
        for (List<?> entry : entries)
        {
            parseToml(entry, codec, ops, configName).ifPresent(data ->
            {   data.setConfigType(ConfigData.Type.TOML);
                results.add(data);
            });
        }
        return results;
    }

    /**
     * Sets a list-type setting to its value if it is valid
     */
    public static <T> void loadToml(CSConfigSpec.ConfigValue<? extends List<?>> config, Codec<T> codec, DynamicHolder<T> holder)
    {   parseToml(config.get(), codec, TomlOps.INSTANCE, config.getPath().get(config.getPath().size() - 1)).ifPresent(holder::set);
    }

    public static <T, E> void saveToml(CSConfigSpec.ConfigValue<List<? extends E>> config, Codec<T> codec, T value)
    {
        codec.encodeStart(TomlOps.INSTANCE, value)
             .resultOrPartial(error -> ColdSweat.LOGGER.error("Error saving {} config: {}", config.getPath(), error))
             .ifPresent(toml -> config.set((List<E>) toml));
    }

    public static <K, V extends ConfigData> Multimap<K, V> parseTomlRegistry(CSConfigSpec.ConfigValue<List<? extends List<?>>> config, Codec<V> tomlCodec, Function<V, NegatableList<Either<TagKey<K>, K>>> keyListGetter,
                                                                             Registry<K> keyRegistry, RegistryHolder<V> valueRegistry)
    {
        Multimap<K, V> dataMap = new RegistryMultiMap<>();
        for (V data : parseTomlEntries(config.get(), tomlCodec, TomlOps.INSTANCE, valueRegistry.key().location().getPath()))
        {   RegistryHelper.mapBuiltinRegistryTagList(keyRegistry, keyListGetter.apply(data)).forEach(ent -> dataMap.put(ent, data));
        }
        // Handle registry modifiers
        ConfigLoadingHandler.modifyEntries(dataMap, valueRegistry);
        return dataMap;
    }

    public static <K, V extends ConfigData> Map<Holder<K>, V> getRegistryMap(List<? extends List<?>> source, RegistryAccess registryAccess, ResourceKey<Registry<K>> keyRegistry,
                                                                             Codec<V> tomlCodec, Function<V, NegatableList<Either<TagKey<K>, OptionalHolder<K>>>> taggedListGetter)
    {
        return getRegistryMapLike(source, registryAccess, keyRegistry, tomlCodec, taggedListGetter, HashMap::new, HashMap::put);
    }

    public static <K, V extends ConfigData> Multimap<Holder<K>, V> getRegistryMultimap(List<? extends List<?>> source, RegistryAccess registryAccess, ResourceKey<Registry<K>> keyRegistry,
                                                                                       Codec<V> tomlCodec, Function<V, NegatableList<Either<TagKey<K>, OptionalHolder<K>>>> taggedListGetter)
    {
        return getRegistryMapLike(source, registryAccess, keyRegistry, tomlCodec, taggedListGetter, RegistryMultiMap::new, RegistryMultiMap::put);
    }

    private static <K, V extends ConfigData, M> M getRegistryMapLike(List< ? extends List<?>> source, RegistryAccess registryAccess, ResourceKey<Registry<K>> keyRegistry,
                                                                     Codec<V> tomlCodec, Function<V, NegatableList<Either<TagKey<K>, OptionalHolder<K>>>> taggedListGetter,
                                                                     Supplier<M> mapSupplier, TriConsumer<M, Holder<K>, V> mapAdder)
    {
        M map = mapSupplier.get();
        for (V data : parseTomlEntries(source, tomlCodec, RegistryOps.create(TomlOps.INSTANCE, registryAccess), keyRegistry.location().getPath()))
        {
            for (OptionalHolder<K> key : RegistryHelper.mapRegistryTagList(keyRegistry, taggedListGetter.apply(data), registryAccess))
            {   mapAdder.accept(map, key.get(), data);
            }
        }
        return map;
    }

    public static <T> Codec<Either<TagKey<T>, T>> tagOrBuiltinCodec(ResourceKey<Registry<T>> vanillaRegistry, Registry<T> forgeRegistry)
    {
        Codec<TagKey<T>> tagCodec = Codec.STRING.comapFlatMap(
            str ->
            {
                if (!str.startsWith("#"))
                {   return DataResult.error(() -> String.format("Not a tag key for builtin registry %s: %s", vanillaRegistry.location(), str));
                }
                ResourceLocation tagID = ResourceLocation.tryParse(str.replace("#", ""));
                if (tagID == null) return DataResult.error(() -> String.format("Invalid tag ID \"%s\"", str));
                return DataResult.success(TagKey.create(vanillaRegistry, tagID));
            },
            key -> "#" + key.location());

        Codec<T> objectCodec = Codec.STRING.comapFlatMap(
            str ->
            {
                ResourceLocation objectID = ResourceLocation.tryParse(str);
                if (objectID == null) return DataResult.error(() -> String.format("Invalid ID \"%s\"", str));
                Optional<T> obj = forgeRegistry.getOptional(objectID);
                if (obj.isEmpty())
                {
                    ColdSweat.LOGGER.error("Error deserializing config: object \"{}\" does not exist", str);
                    return DataResult.error(() -> "Object does not exist");
                }
                return DataResult.success(obj.get());
            },
            obj ->
            {
                ResourceLocation itemLocation = forgeRegistry.getKey(obj);
                return itemLocation.toString();
            });

        return Codec.either(tagCodec, objectCodec);
    }

    public static <T> Codec<Either<TagKey<T>, Holder<T>>> tagOrBuiltinHolderCodec(ResourceKey<Registry<T>> vanillaRegistry, Registry<T> registry)
    {
        Codec<TagKey<T>> tagCodec = Codec.STRING.comapFlatMap(
            str ->
            {   // Tag keys must start with "#"
                if (!str.startsWith("#"))
                {   return DataResult.error(() -> String.format("Not a tag key for builtin holder registry %s: %s", vanillaRegistry.location(), str));
                }
                ResourceLocation tagID = ResourceLocation.parse(str.replace("#", ""));
                return DataResult.success(TagKey.create(vanillaRegistry, tagID));
            },
            key -> "#" + key.location());

        Codec<Holder<T>> holderCodec = Codec.STRING.comapFlatMap(
            str ->
            {   // Parse object ID
                ResourceLocation objectID = ResourceLocation.tryParse(str);
                if (objectID == null) return DataResult.error(() -> String.format("Invalid ID \"%s\"", str));
                // Get holder
                Optional<Holder.Reference<T>> holder = registry.getHolder(objectID);
                if (holder.isEmpty())
                {
                    ColdSweat.LOGGER.error("Error deserializing config: object \"{}\" does not exist", str);
                    return DataResult.error(() -> "Object does not exist");
                }
                return DataResult.success(holder.get());
            },
            holder ->
            {
                ResourceLocation itemLocation = registry.getKey(holder.value());
                return itemLocation.toString();
            });

        return Codec.either(tagCodec, holderCodec);
    }

    public static <T> Codec<Either<TagKey<T>, OptionalHolder<T>>> tagOrHolderCodec(ResourceKey<Registry<T>> vanillaRegistry)
    {
        return new Codec<>()
        {
            @Override
            public <S> DataResult<Pair<Either<TagKey<T>, OptionalHolder<T>>, S>> decode(DynamicOps<S> ops, S input)
            {
                DataResult<String> result = Codec.STRING.parse(ops, input);
                if (result.error().isPresent())
                {   return DataResult.error(() -> result.error().get().message());
                }
                String str = result.result().orElse("");
                // Decode tag key
                if (str.startsWith("#"))
                {
                    ResourceLocation tagID = ResourceLocation.tryParse(str.replace("#", ""));
                    if (tagID == null) return DataResult.error(() -> String.format("Invalid tag ID \"%s\"", str));
                    return DataResult.success(Pair.of(Either.left(TagKey.create(vanillaRegistry, tagID)), input));
                }
                // Decode holder
                else
                {
                    ResourceLocation objectID = ResourceLocation.tryParse(str);
                    if (objectID == null) return DataResult.error(() -> String.format("Invalid ID \"%s\"", str));
                    ResourceKey<T> key = ResourceKey.create(vanillaRegistry, objectID);
                    return DataResult.success(Pair.of(Either.right(new OptionalHolder<>(key)), input));
                }
            }

            @Override
            public <S> DataResult<S> encode(Either<TagKey<T>, OptionalHolder<T>> either, DynamicOps<S> ops, S prefix)
            {
                if (either.left().isPresent())
                {   return Codec.STRING.encode("#" + either.left().get().location(), ops, prefix);
                }
                else if (either.right().isPresent())
                {   OptionalHolder<T> holder = either.right().get();
                    ResourceKey<T> key = holder.key();
                    return Codec.STRING.encode(key.location().toString(), ops, prefix);
                }
                return DataResult.error(() -> "Either is empty");
            }
        };
    }

    public static <T> Codec<Either<TagKey<T>, ResourceKey<T>>> tagOrResourceKeyCodec(ResourceKey<Registry<T>> vanillaRegistry)
    {
        return Codec.either(Codec.STRING.comapFlatMap(str ->
                                                      {
                                                          if (!str.startsWith("#"))
                                                          {   return DataResult.error(() -> String.format("Not a tag key for dynamic resource registry %s: %s", vanillaRegistry.location(), str));
                                                          }
                                                          ResourceLocation itemLocation = ResourceLocation.tryParse(str.replace("#", ""));
                                                          if (itemLocation == null) return DataResult.error(() -> String.format("Invalid tag ID \"%s\"", str));
                                                          return DataResult.success(TagKey.create(vanillaRegistry, itemLocation));
                                                      },
                                                      key -> "#" + key.location()),
                            ResourceKey.codec(vanillaRegistry));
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

    public static <T> Optional<T> parseResource(ResourceManager resourceManager, ResourceLocation location, Codec<T> codec)
    {
        if (resourceManager == null)
        {   return Optional.empty();
        }
        try
        {
            Resource resource = resourceManager.getResource(location).orElseThrow();
            try (Reader reader = new InputStreamReader(resource.open(), StandardCharsets.UTF_8))
            {
                JsonObject json = GsonHelper.parse(reader);
                return codec.parse(JsonOps.INSTANCE, json).result();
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

    public static <K, T extends ConfigData> List<T> getTaggedConfigsFor(K object, TagKey<T> tag, Multimap<K, T> config)
    {
        List<T> results = new ArrayList<>();
        for (T configData : config.get(object))
        {
            if (configData.is(tag))
            {   results.add(configData);
            }
        }
        return results;
    }

    public static <K, V> V getFirstOrNull(DynamicHolder<Multimap<K, V>> map, K key, Predicate<V> filter)
    {
        Collection<V> values = map.get().get(key).stream().filter(filter).toList();
        if (values.isEmpty())
        {   return null;
        }
        return values.iterator().next();
    }
}
