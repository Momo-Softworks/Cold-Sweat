package com.momosoftworks.coldsweat.data.codec.util;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Maps;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Multimap;
import com.mojang.datafixers.util.Pair;
import com.mojang.datafixers.util.Unit;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.PrimitiveCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import com.momosoftworks.coldsweat.util.serialization.StringRepresentable;
import net.minecraft.inventory.EquipmentSlotType;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.util.registry.Registry;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.IForgeRegistryEntry;
import org.apache.commons.lang3.mutable.MutableObject;

import java.util.*;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;

public class ExtraCodecs
{
    /**
     * A more lenient Double codec that can take in Integer values without failing
     */
    public static final Codec<Double> DOUBLE = new Codec<Number>()
    {
        @Override
        public <T> DataResult<Pair<Number, T>> decode(final DynamicOps<T> ops, final T input)
        {   return ops.getNumberValue(input).map(n -> Pair.of(n, input));
        }

        @Override
        public <T> DataResult<T> encode(Number input, DynamicOps<T> ops, T prefix)
        {   return ops.mergeToPrimitive(prefix, ops.createNumeric(input));
        }

        @Override
        public String toString()
        {   return "Double";
        }
    }.xmap(Number::doubleValue, n -> n);

    public static final Codec<EquipmentSlotType> EQUIPMENT_SLOT = Codec.STRING.xmap(EquipmentSlotType::byName, EquipmentSlotType::getName);

    private static final Map<String, RegistryKey<?>> REGISTRY_VALUES = Collections.synchronizedMap(Maps.newIdentityHashMap());

    public static <T> Codec<RegistryKey<T>> registry(RegistryKey<? extends Registry<T>> registry)
    {
        return ResourceLocation.CODEC.xmap((p_195979_) -> {
            return create(registry, p_195979_);
        }, RegistryKey::location);
    }

    public static <T> RegistryKey<T> create(RegistryKey<? extends Registry<T>> pRegistryKey, ResourceLocation pLocation)
    {
        String s = (pRegistryKey + ":" + pLocation).intern();
        return (RegistryKey<T>) REGISTRY_VALUES.computeIfAbsent(s, (p_195971_) -> {
            return RegistryKey.create(pRegistryKey, pLocation);
        });
    }

    public static DataResult<ResourceLocation> readId(String string)
    {
        ResourceLocation id = ResourceLocation.tryParse(string);
        return id != null ? DataResult.success(id) : DataResult.error("Not a valid resource location: " + string);
    }

    /**
     * A ResourceLocation that uses Cold Sweat's namespace by default
     */
    public static final Codec<ResourceLocation> COLD_SWEAT_LOCATION = Codec.STRING.comapFlatMap(
            name -> readId(name.contains(":") ? name : ColdSweat.MOD_ID + ":" + name),
            id -> id.getNamespace().equals(ColdSweat.MOD_ID) ? id.getPath() : id.toString());

    public static final Codec<ResourceLocation> NAMESPACED_ID = Codec.STRING.comapFlatMap(
                    string -> string.contains(":")
                              ? readId(string)
                              : DataResult.error("ID is missing namespace: " + string),
                    ResourceLocation::toString);

    /**
     * Like {@link Codec#optionalFieldOf(String, Object)}, but fails if the field is present but invalid, instead of using the default.
     */
    public static <A> MapCodec<A> strictOptionalField(Codec<A> codec, String name, A defaultValue)
    {
        return new MapCodec<A>()
        {
            @Override
            public <T> DataResult<A> decode(DynamicOps<T> ops, MapLike<T> input)
            {
                T value = input.get(name);
                if (value == null)
                {   return DataResult.success(defaultValue);
                }
                DataResult<A> result = codec.parse(ops, value);
                // Discard the partial result, so callers can't load a half-decoded value
                return result.error().<DataResult<A>>map(error -> DataResult.error("Invalid \"" + name + "\": " + error.message()))
                             .orElse(result);
            }

            @Override
            public <T> RecordBuilder<T> encode(A input, DynamicOps<T> ops, RecordBuilder<T> prefix)
            {   return Objects.equals(input, defaultValue) ? prefix : prefix.add(name, codec.encodeStart(ops, input));
            }

            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops)
            {   return Stream.of(ops.createString(name));
            }

            @Override
            public String toString()
            {   return "StrictOptionalField[" + name + ": " + codec + "]";
            }
        };
    }

    /**
     * Like {@link Codec#orElse}, but logs the error, which DFU discards.
     */
    public static <A> Codec<A> orElseLogged(Codec<A> codec, String name, A defaultValue)
    {
        return Codec.of(codec, new Decoder<A>()
        {
            @Override
            public <T> DataResult<Pair<A, T>> decode(DynamicOps<T> ops, T input)
            {
                DataResult<Pair<A, T>> result = codec.decode(ops, input);
                if (!result.error().isPresent()) return result;
                ColdSweat.LOGGER.error("Skipping invalid {}: {}", name, result.error().get().message());
                return DataResult.success(Pair.of(defaultValue, input));
            }
        });
    }

    /**
     * A boolean that can't be read from other types. {@link Codec#BOOL} also accepts numbers.
     */
    public static final Codec<Boolean> STRICT_BOOL = new PrimitiveCodec<Boolean>()
    {
        @Override
        public <T> DataResult<Boolean> read(DynamicOps<T> ops, T input)
        {   return ops.getBooleanValue(input).flatMap(value -> ops.createBoolean(value).equals(input) ? DataResult.success(value)
                                                             : DataResult.error("Not a boolean: " + input));
        }

        @Override
        public <T> T write(DynamicOps<T> ops, Boolean value)
        {   return ops.createBoolean(value);
        }
    };

    public static Codec<Object> anyOf(Codec<?>... codecs)
    {
        return new Codec<Object>()
        {
            @Override
            public <T> DataResult<T> encode(Object input, DynamicOps<T> ops, T prefix)
            {
                for (Codec codec : codecs)
                {
                    try
                    {   DataResult<T> result = codec.encode(input, ops, prefix);
                        if (result.result().isPresent())
                        {
                            return result;
                        }
                    }
                    catch (ClassCastException ignored) {}
                }
                return DataResult.error("No codecs could encode input " + input);
            }

            @Override
            public <T> DataResult<Pair<Object, T>> decode(DynamicOps<T> ops, T input)
            {
                for (Codec codec : codecs)
                {
                    DataResult<Pair<Object, T>> result = codec.decode(ops, input);
                    if (result.result().isPresent())
                    {   return result;
                    }
                }
                return DataResult.error("No codecs could decode input " + input);
            }
        };
    }

    public static <E> Codec<E> orCompressed(final Codec<E> pFirst, final Codec<E> pSecond)
    {
        return new Codec<E>()
        {
            public <T> DataResult<T> encode(E p_184483_, DynamicOps<T> p_184484_, T p_184485_)
            {
                return p_184484_.compressMaps()
                       ? pSecond.encode(p_184483_, p_184484_, p_184485_)
                       : pFirst.encode(p_184483_, p_184484_, p_184485_);
            }

            public <T> DataResult<Pair<E, T>> decode(DynamicOps<T> p_184480_, T p_184481_)
            {
                return p_184480_.compressMaps()
                       ? pSecond.decode(p_184480_, p_184481_)
                       : pFirst.decode(p_184480_, p_184481_);
            }

            public String toString()
            {   return pFirst + " orCompressed " + pSecond;
            }
        };
    }

    public static <E> Codec<E> stringResolverCodec(Function<E, String> encoder, Function<String, E> decoder)
    {
        return Codec.STRING.flatXmap((p_184404_) -> {
            return Optional.ofNullable(decoder.apply(p_184404_)).map(DataResult::success).orElseGet(
                    () -> DataResult.error("Unknown element name:" + p_184404_));
        }, (p_184401_) -> {
            return Optional.ofNullable(encoder.apply(p_184401_)).map(DataResult::success).orElseGet(
                    () -> DataResult.error("Element with unknown name: " + p_184401_));
        });
    }

    public static <E> Codec<E> idResolverCodec(ToIntFunction<E> encoder, IntFunction<E> decoder, int id)
    {
        return Codec.INT.flatXmap((p_184414_) -> {
            return Optional.ofNullable(decoder.apply(p_184414_)).map(DataResult::success).orElseGet(() -> {
                return DataResult.error("Unknown element id: " + p_184414_);
            });
        }, (p_274850_) -> {
            int i = encoder.applyAsInt(p_274850_);
            return i == id ? DataResult.error("Element with unknown id: " + p_274850_) : DataResult.success(i);
        });
    }

    public static <F, S> Codec<Pair<F, S>> pair(Codec<F> firstCodec, Codec<S> secondCodec)
    {
        return RecordCodecBuilder.create(instance -> instance.group(
                firstCodec.fieldOf("first").forGetter(Pair::getFirst),
                secondCodec.fieldOf("second").forGetter(Pair::getSecond)
        ).apply(instance, Pair::of));
    }

    /**
     * A list that can also be written as a single element.<br>
     * Errors in the element are reported, unlike {@link Codec#either}, which would only report that it isn't a list.
     */
    public static <T> Codec<List<T>> singleOrList(Codec<T> codec)
    {
        Codec<List<T>> listCodec = codec.listOf();
        return new Codec<List<T>>()
        {
            @Override
            public <O> DataResult<Pair<List<T>, O>> decode(DynamicOps<O> ops, O input)
            {
                return ops.getStream(input).result().isPresent()
                       ? listCodec.decode(ops, input)
                       : codec.decode(ops, input).map(pair -> pair.mapFirst(Arrays::asList));
            }

            @Override
            public <O> DataResult<O> encode(List<T> input, DynamicOps<O> ops, O prefix)
            {   return input.size() == 1 ? codec.encode(input.get(0), ops, prefix) : listCodec.encode(input, ops, prefix);
            }
        };
    }

    public static <A> Codec<Set<A>> setOf(Codec<A> elementCodec)
    {
        return new Codec<Set<A>>()
        {
            @Override
            public <T> DataResult<Pair<Set<A>, T>> decode(DynamicOps<T> ops, T input)
            {
                return ops.getList(input).setLifecycle(Lifecycle.stable()).flatMap(stream ->
                {
                    final ImmutableSet.Builder<A> read = ImmutableSet.builder();
                    final Stream.Builder<T> failed = Stream.builder();
                    final MutableObject<DataResult<Unit>> result = new MutableObject<>(DataResult.success(Unit.INSTANCE, Lifecycle.stable()));

                    stream.accept(t ->
                    {
                        final DataResult<Pair<A, T>> element = elementCodec.decode(ops, t);
                        element.error().ifPresent(e -> failed.add(t));
                        result.setValue(result.getValue().apply2stable((r, v) ->
                        {   read.add(v.getFirst());
                            return r;
                        }, element));
                    });

                    final ImmutableSet<A> elements = read.build();
                    final T errors = ops.createList(failed.build());

                    final Pair<Set<A>, T> pair = Pair.of(elements, errors);

                    return result.getValue().map(unit -> pair).setPartial(pair);
                });
            }

            @Override
            public <T> DataResult<T> encode(Set<A> input, DynamicOps<T> ops, T prefix)
            {
                final ListBuilder<T> builder = ops.listBuilder();

                for (final A a : input)
                {   builder.add(elementCodec.encodeStart(ops, a));
                }
                return builder.build(prefix);
            }
        };
    }

    public static <T> Codec<T> deferred(Supplier<Codec<T>> codecSupplier)
    {
        return new Codec<T>() {
            @Override
            public <U> DataResult<Pair<T, U>> decode(DynamicOps<U> ops, U input)
            {   return codecSupplier.get().decode(ops, input);
            }

            @Override
            public <U> DataResult<U> encode(T input, DynamicOps<U> ops, U prefix)
            {   return codecSupplier.get().encode(input, ops, prefix);
            }
        };
    }

    public static <K extends IForgeRegistryEntry<K>, V> Codec<Map<K, V>> builtinMapCodec(IForgeRegistry<K> keyRegistry, Codec<V> valueCodec)
    {
        return new Codec<Map<K, V>>() {
            @Override
            public <T> DataResult<Pair<Map<K, V>, T>> decode(DynamicOps<T> ops, T input)
            {
                // Decode data
                Optional<Pair<Map<String, V>, T>> keyMapResult = Codec.unboundedMap(Codec.STRING, valueCodec).decode(ops, input).result();
                Map<String, V> keyMap = keyMapResult.orElseThrow(RuntimeException::new).getFirst();
                // Get registry
                Map<K, V> holderMap = new HashMap<>();
                // Put keys
                for (Map.Entry<String, V> entry : keyMap.entrySet())
                {   ResourceLocation id = new ResourceLocation(entry.getKey());
                    K key = keyRegistry.getValue(id);
                    if (key != null)
                    {   holderMap.put(key, entry.getValue());
                    }
                }
                return DataResult.success(Pair.of(holderMap, keyMapResult.map(Pair::getSecond).orElseThrow(RuntimeException::new)));
            }

            @Override
            public <T> DataResult<T> encode(Map<K, V> input, DynamicOps<T> ops, T prefix)
            {
                Map<String, V> keyMap = new HashMap<>();
                // Put keys
                for (Map.Entry<K, V> entry : input.entrySet())
                {   keyMap.put(keyRegistry.getKey(entry.getKey()).toString(), entry.getValue());
                }
                return Codec.unboundedMap(Codec.STRING, valueCodec).encode(keyMap, ops, prefix);
            }
        };
    }

    public static <K extends IForgeRegistryEntry<K>, V> Codec<Multimap<K, V>> builtinMultimapCodec(IForgeRegistry<K> keyRegistry, Codec<V> valueCodec)
    {
        return builtinMapCodec(keyRegistry, valueCodec.listOf()).xmap(
                map -> {
                    Multimap<K, V> multimap = HashMultimap.create();
                    for (Map.Entry<K, List<V>> entry : map.entrySet())
                    {   multimap.putAll(entry.getKey(), entry.getValue());
                    }
                    return multimap;
                },
                multimap -> {
                    Map<K, List<V>> fastMultiMap = new HashMap<>();
                    for (Map.Entry<K, Collection<V>> entry : multimap.asMap().entrySet())
                    {   fastMultiMap.put(entry.getKey(), new ArrayList<>(entry.getValue()));
                    }
                    return fastMultiMap;
                }
        );
    }

    public static <K, V> Codec<Map<K, V>> registryMapCodec(RegistryKey<Registry<K>> keyRegistry, Codec<V> valueCodec)
    {
        return new Codec<Map<K, V>>() {
            @Override
            public <T> DataResult<Pair<Map<K, V>, T>> decode(DynamicOps<T> ops, T input)
            {
                // Decode data
                Optional<Pair<Map<String, V>, T>> keyMapResult = Codec.unboundedMap(Codec.STRING, valueCodec).decode(ops, input).result();
                Map<String, V> keyMap = keyMapResult.orElseThrow(RuntimeException::new).getFirst();
                // Get registry
                DynamicRegistries registryAccess = RegistryHelper.getDynamicRegistries();
                Registry<K> reg = registryAccess.registryOrThrow(keyRegistry);
                Map<K, V> holderMap = new HashMap<>();
                // Put keys
                for (Map.Entry<String, V> entry : keyMap.entrySet())
                {   RegistryKey<K> key = RegistryKey.create(keyRegistry, new ResourceLocation(entry.getKey()));
                    CSMath.doIfNotNull(reg.get(key), k -> holderMap.put(k, entry.getValue()));
                }
                return DataResult.success(Pair.of(holderMap, keyMapResult.map(Pair::getSecond).orElseThrow(RuntimeException::new)));
            }

            @Override
            public <T> DataResult<T> encode(Map<K, V> input, DynamicOps<T> ops, T prefix)
            {
                DynamicRegistries registryAccess = RegistryHelper.getDynamicRegistries();
                Registry<K> reg = registryAccess.registryOrThrow(keyRegistry);
                Map<String, V> keyMap = new HashMap<>();
                // Put keys
                for (Map.Entry<K, V> entry : input.entrySet())
                {   keyMap.put(reg.getKey(entry.getKey()).toString(), entry.getValue());
                }
                return Codec.unboundedMap(Codec.STRING, valueCodec).encode(keyMap, ops, prefix);
            }
        };
    }

    public static <K, V> Codec<Multimap<K, V>> registryMultimapCodec(RegistryKey<Registry<K>> keyRegistry, Codec<V> valueCodec)
    {
        return registryMapCodec(keyRegistry, valueCodec.listOf()).xmap(
                map -> {
                    Multimap<K, V> multimap = HashMultimap.create();
                    for (Map.Entry<K, List<V>> entry : map.entrySet())
                    {   multimap.putAll(entry.getKey(), entry.getValue());
                    }
                    return multimap;
                },
                multimap -> {
                    Map<K, List<V>> fastMultiMap = new HashMap<>();
                    for (Map.Entry<K, Collection<V>> entry : multimap.asMap().entrySet())
                    {   fastMultiMap.put(entry.getKey(), new ArrayList<>(entry.getValue()));
                    }
                    return fastMultiMap;
                }
        );
    }

    public static <T extends Enum<T> & StringRepresentable> Codec<T> enumIgnoreCase(T[] values)
    {
        return Codec.STRING.xmap(
            str -> {
                if (values.length == 0) throw new IllegalArgumentException("Enum has no values");
                for (T value : values)
                {   if (value.getSerializedName().equalsIgnoreCase(str))
                    {   return value;
                    }
                }
                throw new IllegalArgumentException(String.format("Unknown %s value: %s", values[0].getClass().getSimpleName(), str));
            },
            T::getSerializedName
        );
    }
}
