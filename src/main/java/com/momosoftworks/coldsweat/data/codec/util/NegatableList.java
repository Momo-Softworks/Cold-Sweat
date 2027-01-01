package com.momosoftworks.coldsweat.data.codec.util;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.*;

public class NegatableList<T>
{
    private final List<T> requirements;
    private final List<T> exclusions;
    private final boolean requireAll;
    private final boolean excludeAll;

    private static <T> Codec<NegatableList<T>> getCodec(Codec<T> codec)
    {
        return RecordCodecBuilder.create(instance -> instance.group(
                codec.listOf().optionalFieldOf("require", List.of()).forGetter(predicate -> predicate.requirements),
                codec.listOf().optionalFieldOf("exclude", List.of()).forGetter(predicate -> predicate.exclusions),
                Codec.BOOL.optionalFieldOf("require_all", false).forGetter(predicate -> predicate.requireAll),
                Codec.BOOL.optionalFieldOf("exclude_all", false).forGetter(predicate -> predicate.excludeAll)
        ).apply(instance, NegatableList::new));
    }

    /**
     * Provides a codec that can be either a qualified list or a single element.
     */
    public static <T> Codec<NegatableList<T>> codec(Codec<T> codec)
    {
        Codec<NegatableList<T>> listCodec = getCodec(codec);
        // Explicitly check for negatable list fields
        Codec<T> elementCodec = Codec.of(codec, new Decoder<>()
        {
            @Override
            public <O> DataResult<Pair<T, O>> decode(DynamicOps<O> ops, O input)
            {
                if (ops.get(input, "require").result().isPresent() || ops.get(input, "exclude").result().isPresent())
                {   return DataResult.error(() -> "Not a single element: " + input);
                }
                return codec.decode(ops, input);
            }
        });

        return Codec.either(elementCodec, listCodec).comapFlatMap(
                either -> {
                    if (either.right().isPresent())
                    {   return DataResult.success(either.right().get());
                    }
                    else return DataResult.success(new NegatableList<>(either.left().get()));
                },
                list -> {
                    if (list.isSingleton())
                    {   return Either.left(list.requirements.get(0));
                    }
                    else return Either.right(list);
                });
    }

    /**
     * Provides a codec that can be either a qualified list or a list of elements.
     */
    public static <T> Codec<NegatableList<T>> listCodec(Codec<T> codec, boolean requireAll)
    {
        Codec<NegatableList<T>> listCodec = getCodec(codec);

        return Codec.either(codec.listOf(), listCodec).comapFlatMap(
                either -> {
                    if (either.right().isPresent())
                    {   return DataResult.success(either.right().get());
                    }
                    else
                    {   return DataResult.success(new NegatableList<>(either.left().get(), requireAll, false));
                    }
                },
                list -> {
                    if (list.isSingleton())
                    {   return Either.left(list.requirements);
                    }
                    else return Either.right(list);
                });
    }
    public static <T> Codec<NegatableList<T>> listCodec(Codec<T> codec)
    {   return listCodec(codec, false);
    }

    public static <T, B extends ByteBuf> StreamCodec<B, NegatableList<T>> streamCodec(StreamCodec<B, T> codec)
    {
        return new StreamCodec<>()
        {
            @Override
            public NegatableList<T> decode(B buf)
            {
                List<T> requirements = new ArrayList<>();
                List<T> exclusions = new ArrayList<>();
                int size = buf.readInt();
                for (int i = 0; i < size; i++)
                {   requirements.add(codec.decode(buf));
                }
                size = buf.readInt();
                for (int i = 0; i < size; i++)
                {   exclusions.add(codec.decode(buf));
                }
                return new NegatableList<>(requirements, exclusions);
            }

            @Override
            public void encode(B buf, NegatableList<T> list)
            {
                buf.writeInt(list.requirements.size());
                list.requirements.forEach(e -> codec.encode(buf, e));
                buf.writeInt(list.exclusions.size());
                list.exclusions.forEach(e -> codec.encode(buf, e));
            }
        };
    }

    public NegatableList()
    {
        this.requirements = new ArrayList<>();
        this.exclusions = new ArrayList<>();
        this.requireAll = false;
        this.excludeAll = false;
    }

    public NegatableList(T requirement)
    {
        this.requirements = new ArrayList<>(List.of(requirement));
        this.exclusions = new ArrayList<>();
        this.requireAll = false;
        this.excludeAll = false;
    }

    public NegatableList(Collection<T> requirements, boolean requireAll, boolean excludeAll)
    {
        this.requirements = new ArrayList<>(requirements);
        this.exclusions = new ArrayList<>();
        this.requireAll = requireAll;
        this.excludeAll = excludeAll;
    }
    public NegatableList(Collection<T> requirements)
    {   this(requirements, false, false);
    }

    public NegatableList(Collection<T> requirements, Collection<T> exclusions, boolean requireAll, boolean excludeAll)
    {
        this.requirements = new ArrayList<>(requirements);
        this.exclusions = new ArrayList<>(exclusions);
        this.requireAll = requireAll;
        this.excludeAll = excludeAll;
    }
    public NegatableList(Collection<T> requirements, Collection<T> exclusions)
    {   this(requirements, exclusions, false, false);
    }

    public NegatableList<T> copy()
    {   return new NegatableList<>(this.requirements, this.exclusions, this.requireAll, this.excludeAll);
    }

    public List<T> requirements()
    {   return this.requirements;
    }
    public List<T> exclusions()
    {   return this.exclusions;
    }

    public void add(T element, boolean negate)
    {
        if (negate)
        {   this.exclusions.add(element);
        }
        else this.requirements.add(element);
    }

    // Written without the "require" and "exclude" fields
    private boolean isSingleton()
    {   return this.requirements.size() == 1 && this.exclusions.isEmpty();
    }

    public boolean isEmpty()
    {   return this.requirements.isEmpty() && this.exclusions.isEmpty();
    }

    public void forEach(Consumer<T> requirementAction, Consumer<T> exclusionAction)
    {
        this.requirements.forEach(requirementAction);
        this.exclusions.forEach(exclusionAction);
    }

    public <N> NegatableList<N> map(Function<T, N> mapper)
    {
        List<N> requirements = this.requirements.stream().map(mapper).toList();
        List<N> exclusions = this.exclusions.stream().map(mapper).toList();
        return new NegatableList<>(requirements, exclusions, this.requireAll, this.excludeAll);
    }

    /**
     * Like {@link #map}, but leaves out empty results
     */
    public <N> NegatableList<N> filterMap(Function<T, Optional<N>> mapper)
    {
        return new NegatableList<>(this.requirements.stream().map(mapper).flatMap(Optional::stream).toList(),
                                   this.exclusions.stream().map(mapper).flatMap(Optional::stream).toList(), this.requireAll, this.excludeAll);
    }

    public <N> Optional<N> flatMap(Function<T, N> mapper, BinaryOperator<N> reducer, BiConsumer<N, N> remover)
    {
        // First map and reduce the requirements
        Optional<N> requiredResult = this.requirements.stream()
                .map(mapper)
                .reduce(reducer);
        // Then map and reduce the exclusions
        Optional<N> exclusionResult = this.exclusions.stream()
                .map(mapper)
                .reduce(reducer);
        if (requiredResult.isPresent() && exclusionResult.isPresent())
        {   remover.accept(requiredResult.get(), exclusionResult.get());
        }
        return requiredResult;
    }

    public <N> NegatableList<N> flatten(Function<T, NegatableList<N>> mapper)
    {
        List<N> requirements = this.requirements.stream()
                .map(mapper)
                .flatMap(list -> list.requirements.stream())
                .toList();
        List<N> exclusions = this.exclusions.stream()
                .map(mapper)
                .flatMap(list -> list.exclusions.stream())
                .toList();
        return new NegatableList<>(requirements, exclusions, this.requireAll, this.excludeAll);
    }

    /**
     * Like {@link #flatten}, but keeps the exclusions within each requirement, and turns excluded elements' requirements into exclusions.
     */
    public <N> NegatableList<N> merge(Function<T, NegatableList<N>> mapper)
    {
        NegatableList<N> merged = new NegatableList<>();
        this.requirements.stream().map(mapper).forEach(list -> list.forEach(el -> merged.add(el, false), el -> merged.add(el, true)));
        this.exclusions.stream().map(mapper).forEach(list -> list.requirements.forEach(el -> merged.add(el, true)));
        return merged;
    }

    /**
     * @return The first requirement, if any
     */
    public Optional<T> first()
    {   return this.requirements.stream().findFirst();
    }

    public boolean test(Predicate<T> test)
    {
        if (!this.requirements.isEmpty())
        {
            require:
            {
                for (int i = 0; i < this.requirements.size(); i++)
                {
                    boolean result = test.test(this.requirements.get(i));
                    if (this.requireAll && !result)
                    {   return false;
                    }
                    if (!this.requireAll && result)
                    {   break require;
                    }
                }
                if (!this.requireAll)
                {   return false;
                }
            }
        }
        if (!this.exclusions.isEmpty())
        {
            for (int i = 0; i < this.exclusions.size(); i++)
            {
                boolean result = test.test(this.exclusions.get(i));
                if (this.excludeAll && !result)
                {   return true;
                }
                if (!this.excludeAll && result)
                {   return false;
                }
            }
            return !this.excludeAll;
        }
        return true;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        NegatableList<?> that = (NegatableList<?>) obj;
        return this.requirements.equals(that.requirements) && this.exclusions.equals(that.exclusions);
    }

    @Override
    public String toString()
    {
        return "NegatableList{" +
                "requirements=" + requirements +
                ", exclusions=" + exclusions +
                '}';
    }
}
