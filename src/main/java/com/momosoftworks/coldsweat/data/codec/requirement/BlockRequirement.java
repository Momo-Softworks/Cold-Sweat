package com.momosoftworks.coldsweat.data.codec.requirement;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.IntegerBounds;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.RegistryList;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.FluidState;

import javax.annotation.Nullable;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public record BlockRequirement(RegistryList<Block> ids, StateRequirement state,
                               NbtRequirement nbt, List<Direction> sturdyFaces,
                               Optional<Boolean> replaceable)
{
    public static final BlockRequirement NONE = new BlockRequirement(new RegistryList<>(), StateRequirement.NONE, NbtRequirement.NONE, List.of(), Optional.empty());

    public static final Codec<BlockRequirement> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        RegistryList.codec(Registries.BLOCK, ConfigHelper.tagOrBuiltinCodec(Registries.BLOCK, BuiltInRegistries.BLOCK)).optionalFieldOf("blocks", new RegistryList<>()).forGetter(predicate -> predicate.ids),
        StateRequirement.CODEC.optionalFieldOf("state", StateRequirement.NONE).forGetter(predicate -> predicate.state),
        NbtRequirement.CODEC.optionalFieldOf("nbt", NbtRequirement.NONE).forGetter(predicate -> predicate.nbt),
        Direction.CODEC.listOf().optionalFieldOf("sturdy_faces", List.of()).forGetter(predicate -> predicate.sturdyFaces),
        Codec.BOOL.optionalFieldOf("replaceable").forGetter(predicate -> predicate.replaceable)
    ).apply(instance, BlockRequirement::new));

    public BlockRequirement(List<Either<TagKey<Block>, Block>> blocks)
    {
        this(new NegatableList<>(blocks), StateRequirement.NONE, NbtRequirement.NONE, List.of(), Optional.empty());
    }

    public BlockRequirement(NegatableList<Either<TagKey<Block>, Block>> blocks, StateRequirement state,
                            NbtRequirement nbt, List<Direction> sturdyFaces,
                            Optional<Boolean> replaceable)
    {
        this(new RegistryList<>(blocks), state, nbt, sturdyFaces, replaceable);
    }

    public NegatableList<Either<TagKey<Block>, Block>> blocks()
    {   return ids.entries();
    }

    public boolean test(Level level, BlockPos pos, BlockState state)
    {
        if (!level.isLoaded(pos)) return true;

        if (!this.ids.test(either -> either.map(state::is, state::is)))
        {   return false;
        }
        if (!this.state.test(state))
        {   return false;
        }
        if (!this.nbt.isEmpty())
        {
            BlockEntity blockentity = level.getBlockEntity(pos);
            if (blockentity != null && !this.nbt.test(blockentity.saveWithFullMetadata(level.registryAccess())))
            {   return false;
            }
        }
        if (!this.sturdyFaces.isEmpty() && this.sturdyFaces.stream().noneMatch(face -> state.isFaceSturdy(level, pos, face)))
        {   return false;
        }
        if (this.replaceable.isPresent() && !(state.isAir() || state.canBeReplaced()))
        {   return false;
        }
        return true;
    }

    public boolean test(Level level, BlockPos pos)
    {   if (!level.isLoaded(pos)) return true;
        return this.test(level, pos, level.getBlockState(pos));
    }

    @Override
    public String toString()
    {   return CODEC.encodeStart(JsonOps.INSTANCE, this).result().map(Object::toString).orElse("serialize_failed");
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        BlockRequirement that = (BlockRequirement) obj;
        return ids.equals(that.ids)
            && state.equals(that.state)
            && nbt.equals(that.nbt)
            && sturdyFaces.equals(that.sturdyFaces)
            && replaceable.equals(that.replaceable);
    }

    public record StateRequirement(Map<String, Object> properties)
    {
        public static final Codec<StateRequirement> CODEC = Codec.unboundedMap(Codec.STRING, ExtraCodecs.anyOf(ExtraCodecs.STRICT_BOOL, IntegerBounds.CODEC, Codec.STRING, Codec.STRING.listOf()))
                                                                 .xmap(StateRequirement::new, StateRequirement::getSerializableProperties);

        // Same format as NbtRequirement. Either end can be left out
        private static final Pattern RANGE_PATTERN = Pattern.compile("(-?\\d{1,9})?\\s*:\\s*(-?\\d{1,9})?");

        /**
         * Predicates in the format {@code "lit=true,level=1:7,facing=north|south"}
         */
        public static final Codec<Map<String, String>> TOML_CODEC = TomlCodec.commaSeparated(Codec.STRING).comapFlatMap(predicates ->
        {
            Map<String, String> values = new HashMap<>();
            for (String predicate : predicates)
            {
                String[] pair = predicate.split("=", 2);
                if (pair.length < 2) return DataResult.error(() -> "Expected \"property=value\", got \"" + predicate + "\"");
                values.put(pair[0], pair[1]);
            }
            return DataResult.success(values);
        },
        values -> values.entrySet().stream().map(entry -> entry.getKey() + "=" + entry.getValue()).toList());

        public static final StateRequirement NONE = new StateRequirement(new HashMap<>());

        public boolean test(BlockState state)
        {   return this.test(state.getBlock().getStateDefinition(), state);
        }

        public boolean test(FluidState state)
        {   return this.test(state.getType().getStateDefinition(), state);
        }

        public <S extends StateHolder<?, S>> boolean test(StateDefinition<?, S> stateDefinition, S state)
        {
            testStates:
            for (Map.Entry<String, Object> entry : this.properties.entrySet())
            {
                String key = entry.getKey();
                Object value = entry.getValue();

                Property<?> property = stateDefinition.getProperty(key);

                if (property == null)
                {   return false;
                }
                if (value instanceof IntegerBounds bounds)
                {
                    if (!(state.getValue(property) instanceof Integer number) || !bounds.test(number))
                    {   return false;
                    }
                }
                else if (value instanceof List<?> list)
                {
                    if (list.isEmpty())
                    {   continue;
                    }
                    for (Object val : list)
                    {
                        if (getValueName(state.getValue(property)).equals(getValueName(val)))
                        {   continue testStates;
                        }
                    }
                    return false;
                }
                else if (value instanceof Boolean bool)
                {
                    if (!property.getPossibleValues().contains(bool)
                    || !state.getValue(property).equals(bool))
                    {   return false;
                    }
                }
                else
                {
                    if (!getValueName(state.getValue(property)).equals(getValueName(value)))
                    {   return false;
                    }
                }
            }
            return true;
        }

        private static String getValueName(Object value)
        {   return value instanceof StringRepresentable named ? named.getSerializedName() : value.toString();
        }

        // Block property values are converted to the types used in JSON
        private Map<String, Object> getSerializableProperties()
        {
            Map<String, Object> serializable = new HashMap<>();
            properties.forEach((key, value) ->
            {   serializable.put(key, value instanceof Integer number ? new IntegerBounds(number, number)
                                    : value instanceof Boolean || value instanceof IntegerBounds ? value
                                    : value instanceof List<?> list ? list.stream().map(StateRequirement::getValueName).toList()
                                    : getValueName(value));
            });
            return serializable;
        }

        /**
         * @param block The block whose properties are used. If null, the values are kept as strings.
         */
        public static StateRequirement parse(Map<String, String> predicates, @Nullable Block block)
        {
            Map<String, Object> properties = new HashMap<>();
            predicates.forEach((key, value) ->
            {
                Property<?> property = block == null ? null : block.getStateDefinition().getProperty(key);
                if (block == null || property != null)
                {   parseValue(value, property).ifPresent(propertyValue -> properties.put(key, propertyValue));
                }
            });
            return new StateRequirement(properties);
        }

        private static Optional<?> parseValue(String value, @Nullable Property<?> property)
        {
            if (value.contains("|"))
            {
                List<String> values = Arrays.stream(value.split("\\|", -1)).map(String::trim).distinct().toList();
                return values.stream().allMatch(val -> !val.isEmpty() && (property == null || property.getValue(val).isPresent())) ? Optional.of(values) : Optional.empty();
            }
            Matcher range = RANGE_PATTERN.matcher(value);
            if (range.matches())
            {
                Integer min = range.group(1) == null ? null : Integer.valueOf(range.group(1));
                Integer max = range.group(2) == null ? null : Integer.valueOf(range.group(2));
                boolean isValid = (min == null ? max != null : max == null || min <= max)
                               && (property == null || Stream.of(min, max).allMatch(limit -> limit == null || property.getPossibleValues().contains(limit)));
                return isValid ? Optional.of(new IntegerBounds(min == null ? IntegerBounds.NONE.min() : min, max == null ? IntegerBounds.NONE.max() : max)) : Optional.empty();
            }
            return property == null ? Optional.of(value) : property.getValue(value);
        }

        /**
         * @return The requirement for each property, as text. Lists and ranges that allow any value are left out.
         */
        public Map<String, String> toPredicates()
        {
            Map<String, String> predicates = new TreeMap<>();
            properties.forEach((key, value) ->
            {
                String predicate = value instanceof IntegerBounds bounds ? bounds.toRangeString()
                                 : value instanceof List<?> list ? list.stream().map(StateRequirement::getValueName).collect(Collectors.joining("|"))
                                 : getValueName(value);
                if (!predicate.isEmpty()) predicates.put(key, predicate);
            });
            return predicates;
        }

        @Override
        public boolean equals(Object obj)
        {
            if (this == obj) return true;
            if (obj == null || getClass() != obj.getClass()) return false;

            StateRequirement that = (StateRequirement) obj;
            return properties.equals(that.properties);
        }
    }
}
