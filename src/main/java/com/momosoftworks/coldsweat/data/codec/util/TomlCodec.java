package com.momosoftworks.coldsweat.data.codec.util;

import java.util.Objects;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.datafixers.kinds.App;
import com.mojang.datafixers.kinds.Applicative;
import com.mojang.datafixers.kinds.K1;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.JsonToNBT;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Like {@link com.mojang.serialization.codecs.RecordCodecBuilder}, but for lists where each value is identified by its position, i.e. {@code ["minecraft:lava", 30, 7, "f"]}.<br>
 * Elements are read and written in the order they are declared.
 * <pre>{@code
 * Codec<Fuel> CODEC = TomlCodec.create(instance -> instance.group(
 *         TomlCodec.element(Codec.STRING, "item_id").forGetter(Fuel::item),
 *         TomlCodec.element(Codec.INT, "amount").forGetter(Fuel::amount),
 *         TomlCodec.optionalElement(Codec.BOOL, "reusable", false).forGetter(Fuel::reusable)
 * ).apply(instance, Fuel::new));
 * }</pre>
 */
public class TomlCodec<O, F> implements App<TomlCodec.Mu<O>, F>
{
    public static final class Mu<O> implements K1 {}

    /**
     * An NBT compound written as a string. An empty compound is a blank string.
     */
    public static final Codec<CompoundNBT> NBT = Codec.STRING.comapFlatMap(string ->
    {
        try
        {   return DataResult.success(string.trim().isEmpty() ? new CompoundNBT() : JsonToNBT.parseTag(string));
        }
        catch (CommandSyntaxException e)
        {   return DataResult.error("Invalid NBT \"" + string + "\": " + e.getMessage());
        }
    },
    tag -> tag.isEmpty() ? "" : tag.toString());

    private final List<Field<O, ?>> fields;
    private final Function<List<Object>, F> constructor;

    private TomlCodec(List<Field<O, ?>> fields, Function<List<Object>, F> constructor)
    {
        this.fields = fields;
        this.constructor = constructor;
    }

    /**
     * Exceptions thrown by the constructor or its elements' codecs are returned as errors.
     */
    public static <O> Codec<O> create(Function<Instance<O>, ? extends App<Mu<O>, O>> builder)
    {
        TomlCodec<O, O> codec = unbox(builder.apply(new Instance<>()));
        return new Codec<O>()
        {
            @Override
            public <T> DataResult<Pair<O, T>> decode(DynamicOps<T> ops, T input)
            {   return ops.getStream(input).flatMap(stream -> codec.decodeList(ops, stream.collect(Collectors.toList()))).map(result -> Pair.of(result, ops.empty()));
            }

            @Override
            public <T> DataResult<T> encode(O input, DynamicOps<T> ops, T prefix)
            {   return codec.encodeList(ops, input).flatMap(values -> ops.mergeToList(prefix, values));
            }

            @Override
            public String toString()
            {   return "TomlCodec" + codec.fields.stream().map(field -> field.element().name()).collect(Collectors.toList());
            }
        };
    }

    public static <A> Element<A> element(Codec<A> codec, String name)
    {   return new Element<>(codec, name, null);
    }

    /**
     * An element that uses the default value if it is missing or blank ({@code ""}).<br>
     * It is only written if it, or an element after it, isn't the default.
     */
    public static <A> Element<A> optionalElement(Codec<A> codec, String name, A defaultValue)
    {   return new Element<>(codec, name, defaultValue);
    }

    /**
     * An element that is empty if it is missing or blank ({@code ""}).
     */
    public static <A> Element<Optional<A>> optionalElement(Codec<A> codec, String name)
    {   return new Element<>(codec.xmap(Optional::of, Optional::get), name, Optional.empty());
    }

    /**
     * Reads the legacy format if the current one doesn't match. Only the current format is written.
     */
    public static <A> Codec<A> withLegacy(Codec<A> current, Decoder<A> legacy)
    {
        return new Codec<A>()
        {
            @Override
            public <T> DataResult<Pair<A, T>> decode(DynamicOps<T> ops, T input)
            {
                DataResult<Pair<A, T>> result = current.decode(ops, input);
                if (result.result().isPresent()) return result;
                DataResult<Pair<A, T>> legacyResult = legacy.decode(ops, input);
                if (legacyResult.result().isPresent()) return legacyResult;
                return DataResult.error(result.error().get().message() + " (legacy format: " + legacyResult.error().get().message() + ")");
            }

            @Override
            public <T> DataResult<T> encode(A input, DynamicOps<T> ops, T prefix)
            {   return current.encode(input, ops, prefix);
            }

            @Override
            public String toString()
            {   return current + " or legacy " + legacy;
            }
        };
    }

    /**
     * A list of values written as one string, separated by commas.
     */
    public static <A> Codec<List<A>> commaSeparated(Codec<A> codec)
    {
        return new Codec<List<A>>()
        {
            @Override
            public <T> DataResult<Pair<List<A>, T>> decode(DynamicOps<T> ops, T input)
            {
                return ops.getStringValue(input).flatMap(string ->
                {
                    if (string.trim().isEmpty())
                    {   return DataResult.error("No values");
                    }
                    Stream<T> values = Arrays.stream(string.split(",")).map(String::trim).filter(value -> !value.isEmpty()).map(ops::createString);
                    return codec.listOf().parse(ops, ops.createList(values));
                })
                .map(list -> Pair.of(list, ops.empty()));
            }

            @Override
            public <T> DataResult<T> encode(List<A> input, DynamicOps<T> ops, T prefix)
            {
                return codec.listOf().encodeStart(ops, input)
                       .flatMap(ops::getStream)
                       .flatMap(stream -> ops.mergeToPrimitive(prefix, ops.createString(stream.map(value -> ops.getStringValue(value).result().get())
                                                                                              .collect(Collectors.joining(",")))));
            }
        };
    }

    public static <A, B> Codec<Pair<A, B>> pair(Codec<A> first, Codec<B> second)
    {
        return create(instance -> instance.group(
                element(first, "first").forGetter(Pair::getFirst),
                element(second, "second").forGetter(Pair::getSecond)
        ).apply(instance, Pair::of));
    }

    private <T> DataResult<F> decodeList(DynamicOps<T> ops, List<T> input)
    {
        List<Object> values = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (int i = 0; i < fields.size(); i++)
        {
            fields.get(i).element().decode(ops, i < input.size() ? input.get(i) : null)
                  .resultOrPartial(errors::add).ifPresent(values::add);
        }
        if (!errors.isEmpty())
        {   return DataResult.error(String.join("; ", errors));
        }
        return catchErrors(() -> DataResult.success(constructor.apply(values)));
    }

    private <T> DataResult<List<T>> encodeList(DynamicOps<T> ops, O input)
    {
        List<T> values = new ArrayList<>();
        int size = 0;
        for (Field<O, ?> field : fields)
        {
            DataResult<Pair<T, Boolean>> result = field.encode(ops, input);
            if (result.error().isPresent())
            {   return DataResult.error(result.error().get().message());
            }
            Pair<T, Boolean> value = result.result().get();
            values.add(value.getFirst());
            // Leave off trailing defaults
            if (!value.getSecond()) size = values.size();
        }
        return DataResult.success(values.subList(0, size));
    }

    // Enum codecs and many constructors throw instead of returning errors
    private static <R> DataResult<R> catchErrors(Supplier<DataResult<R>> supplier)
    {
        try
        {   return supplier.get();
        }
        catch (RuntimeException e)
        {   return DataResult.error(e.getMessage() != null ? e.getMessage() : e.toString());
        }
    }

    private static <O, F> TomlCodec<O, F> unbox(App<Mu<O>, F> box)
    {   return (TomlCodec<O, F>) box;
    }

    public static class Element<A>
    {
        private final Codec<A> codec;
        private final String name;
        private final A defaultValue;

        public Element(Codec<A> codec, String name, @Nullable A defaultValue)
        {   this.codec = codec;
            this.name = name;
            this.defaultValue = defaultValue;
        }

        public Codec<A> codec()
        {   return codec;
        }
        public String name()
        {   return name;
        }
        public A defaultValue()
        {   return defaultValue;
        }

        public <O> App<Mu<O>, A> forGetter(Function<O, A> getter)
        {   return new TomlCodec<>(Arrays.asList(new Field<>(this, getter)), values -> (A) values.get(0));
        }

        private <T> DataResult<A> decode(DynamicOps<T> ops, @Nullable T input)
        {
            if (defaultValue != null && (input == null || ops.getStringValue(input).result().filter(str -> str.trim().isEmpty()).isPresent()))
            {   return DataResult.success(defaultValue);
            }
            if (input == null)
            {   return DataResult.error("Missing \"" + name + "\"");
            }
            DataResult<A> result = catchErrors(() -> codec.parse(ops, input));
            // Discard partial results, so half-decoded values aren't used
            return result.error().<DataResult<A>>map(error -> DataResult.error("Invalid \"" + name + "\": " + error.message()))
                         .orElse(result);
        }

        @Override
        public boolean equals(Object other)
        {
            if (this == other) return true;
            if (!(other instanceof Element)) return false;
            Element<?> that = (Element<?>) other;
            return Objects.equals(codec, that.codec) && Objects.equals(name, that.name) && Objects.equals(defaultValue, that.defaultValue);
        }

        @Override
        public int hashCode()
        {   return Objects.hash(codec, name, defaultValue);
        }
    }

    private static class Field<O, A>
    {
        private final Element<A> element;
        private final Function<O, A> getter;

        Field(Element<A> element, Function<O, A> getter)
        {   this.element = element;
            this.getter = getter;
        }

        public Element<A> element()
        {   return element;
        }
        public Function<O, A> getter()
        {   return getter;
        }

        // Returns the encoded value, and whether it is the default
        private <T> DataResult<Pair<T, Boolean>> encode(DynamicOps<T> ops, O input)
        {
            DataResult<Pair<T, Boolean>> result = catchErrors(() ->
            {
                A value = getter.apply(input);
                boolean isDefault = value.equals(element.defaultValue());
                return value.equals(Optional.empty())
                       ? DataResult.success(Pair.of(ops.createString(""), true))
                       : element.codec().encodeStart(ops, value).map(encoded -> Pair.of(encoded, isDefault));
            });
            return result.mapError(message -> "Can't write \"" + element.name() + "\": " + message);
        }

        @Override
        public boolean equals(Object other)
        {
            if (this == other) return true;
            if (!(other instanceof Field)) return false;
            Field<?, ?> that = (Field<?, ?>) other;
            return Objects.equals(element, that.element) && Objects.equals(getter, that.getter);
        }

        @Override
        public int hashCode()
        {   return Objects.hash(element, getter);
        }
    }

    public static final class Instance<O> implements Applicative<Mu<O>, Instance.Mu>
    {
        public static final class Mu implements Applicative.Mu {}

        @Override
        public <A> App<TomlCodec.Mu<O>, A> point(A value)
        {   return new TomlCodec<>(Arrays.asList(), values -> value);
        }

        @Override
        public <A, R> App<TomlCodec.Mu<O>, R> map(Function<? super A, ? extends R> function, App<TomlCodec.Mu<O>, A> box)
        {
            TomlCodec<O, A> codec = unbox(box);
            return new TomlCodec<>(codec.fields, codec.constructor.andThen(function));
        }

        // Fields are numbered in the order they're combined, so the argument's values come after the function's
        @Override
        public <A, R> Function<App<TomlCodec.Mu<O>, A>, App<TomlCodec.Mu<O>, R>> lift1(App<TomlCodec.Mu<O>, Function<A, R>> function)
        {
            return argument ->
            {
                TomlCodec<O, Function<A, R>> func = unbox(function);
                TomlCodec<O, A> arg = unbox(argument);
                List<Field<O, ?>> fields = new ArrayList<>(func.fields);
                fields.addAll(arg.fields);
                return new TomlCodec<>(fields, values -> func.constructor.apply(values)
                                                             .apply(arg.constructor.apply(values.subList(func.fields.size(), values.size()))));
            };
        }
    }
}
