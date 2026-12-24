package com.momosoftworks.coldsweat.data.codec.requirement;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.IntegerBounds;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.util.IStringSerializable;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.fluid.FluidState;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.state.Property;
import net.minecraft.state.StateContainer;
import net.minecraft.state.StateHolder;
import net.minecraft.tags.ITag;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Direction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class BlockRequirement
{
    private final NegatableList<Either<ITag<Block>, Block>> blocks;
    private final StateRequirement state;
    private final NbtRequirement nbt;
    private final List<Direction> sturdyFaces;
    private final Optional<Boolean> replaceable;

    public BlockRequirement(NegatableList<Either<ITag<Block>, Block>> blocks, StateRequirement state,
                            NbtRequirement nbt, List<Direction> sturdyFaces,
                            Optional<Boolean> replaceable)
    {
        this.blocks = blocks;
        this.state = state;
        this.nbt = nbt;
        this.sturdyFaces = sturdyFaces;
        this.replaceable = replaceable;
    }

    public BlockRequirement(List<Either<ITag<Block>, Block>> blocks)
    {   this(new NegatableList<>(blocks), StateRequirement.NONE, NbtRequirement.NONE, Arrays.asList(), Optional.empty());
    }

    public static final BlockRequirement NONE = new BlockRequirement(new NegatableList<>(), StateRequirement.NONE, NbtRequirement.NONE, Arrays.asList(), Optional.empty());

    public static final Codec<BlockRequirement> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            NegatableList.listCodec(ConfigHelper.tagOrBuiltinCodec(Registry.BLOCK_REGISTRY, Registry.BLOCK)).optionalFieldOf("blocks", new NegatableList<>()).forGetter(predicate -> predicate.blocks),
            StateRequirement.CODEC.optionalFieldOf("state", StateRequirement.NONE).forGetter(predicate -> predicate.state),
            NbtRequirement.CODEC.optionalFieldOf("nbt", NbtRequirement.NONE).forGetter(predicate -> predicate.nbt),
            Codec.STRING.xmap(Direction::byName, Direction::getName).listOf().optionalFieldOf("sturdy_faces", Arrays.asList()).forGetter(predicate -> predicate.sturdyFaces),
            Codec.BOOL.optionalFieldOf("replaceable").forGetter(predicate -> predicate.replaceable)
    ).apply(instance, BlockRequirement::new));

    public NegatableList<Either<ITag<Block>, Block>> blocks()
    {   return blocks;
    }
    public StateRequirement state()
    {   return state;
    }
    public NbtRequirement nbt()
    {   return nbt;
    }
    public List<Direction> sturdyFaces()
    {   return sturdyFaces;
    }
    public Optional<Boolean> replaceable()
    {   return replaceable;
    }

    public boolean test(World level, BlockPos pos, BlockState state)
    {
        if (!level.isLoaded(pos)) return true;

        if (!this.blocks.test(either -> either.map(state::is, state::is)))
        {   return false;
        }
        if (!this.state.test(state))
        {   return false;
        }
        if (!this.nbt.isEmpty())
        {
            TileEntity blockentity = level.getBlockEntity(pos);
            if (blockentity != null && !this.nbt.test(blockentity.save(new CompoundNBT())))
            {   return false;
            }
        }
        if (!this.sturdyFaces.isEmpty() && this.sturdyFaces.stream().noneMatch(face -> state.isFaceSturdy(level, pos, face)))
        {   return false;
        }
        if (this.replaceable.isPresent() && !(state.isAir() || state.getMaterial().isReplaceable()))
        {   return false;
        }
        return true;
    }

    public boolean test(World level, BlockPos pos)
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
        return blocks.equals(that.blocks)
            && state.equals(that.state)
            && nbt.equals(that.nbt)
            && sturdyFaces.equals(that.sturdyFaces)
            && replaceable.equals(that.replaceable);
    }

    public static class StateRequirement
    {
        public Map<String, Object> properties;

        public StateRequirement(Map<String, Object> properties)
        {   this.properties = properties;
        }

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
                if (pair.length < 2) return DataResult.error("Expected \"property=value\", got \"" + predicate + "\"");
                values.put(pair[0], pair[1]);
            }
            return DataResult.success(values);
        },
        values -> values.entrySet().stream().map(entry -> entry.getKey() + "=" + entry.getValue()).collect(Collectors.toList()));

        public static final StateRequirement NONE = new StateRequirement(new HashMap<>());

        public boolean test(BlockState state)
        {   return this.test(state.getBlock().getStateDefinition(), state);
        }

        public boolean test(FluidState state)
        {   return this.test(state.getType().getStateDefinition(), state);
        }

        public <S extends StateHolder<?, S>> boolean test(StateContainer<?, S> stateDefinition, S state)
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
                if (value instanceof IntegerBounds)
                {
                    IntegerBounds bounds = (IntegerBounds) value;
                    if (!(state.getValue(property) instanceof Integer) || !bounds.test(((Integer) state.getValue(property))))
                    {   return false;
                    }
                }
                else if (value instanceof List<?>)
                {
                    List<?> list = (List<?>) value;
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
                else if (value instanceof Boolean)
                {
                    Boolean bool = (Boolean) value;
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
        {   return value instanceof IStringSerializable ? ((IStringSerializable) value).getSerializedName() : value.toString();
        }

        // Block property values are converted to the types used in JSON
        private Map<String, Object> getSerializableProperties()
        {
            Map<String, Object> serializable = new HashMap<>();
            properties.forEach((key, value) ->
            {   serializable.put(key, value instanceof Integer ? new IntegerBounds((Integer) value, (Integer) value)
                                    : value instanceof Boolean || value instanceof IntegerBounds ? value
                                    : value instanceof List ? ((List<?>) value).stream().map(StateRequirement::getValueName).collect(Collectors.toList())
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
                List<String> values = Arrays.stream(value.split("\\|", -1)).map(String::trim).distinct().collect(Collectors.toList());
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
                String predicate = value instanceof IntegerBounds ? formatRange((IntegerBounds) value)
                                 : value instanceof List ? ((List<?>) value).stream().map(StateRequirement::getValueName).collect(Collectors.joining("|"))
                                 : getValueName(value);
                if (!predicate.isEmpty()) predicates.put(key, predicate);
            });
            return predicates;
        }

        private static String formatRange(IntegerBounds bounds)
        {
            if (bounds.min() == bounds.max()) return String.valueOf(bounds.min());
            String min = bounds.min() == IntegerBounds.NONE.min() ? "" : String.valueOf(bounds.min());
            String max = bounds.max() == IntegerBounds.NONE.max() ? "" : String.valueOf(bounds.max());
            return min.isEmpty() && max.isEmpty() ? "" : min + ":" + max;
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
