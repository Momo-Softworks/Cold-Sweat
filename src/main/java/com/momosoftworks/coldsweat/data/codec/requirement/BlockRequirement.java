package com.momosoftworks.coldsweat.data.codec.requirement;

import java.util.stream.Collectors;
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
import com.momosoftworks.coldsweat.util.serialization.StringRepresentable;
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

        public static final Codec<StateRequirement> CODEC = Codec.unboundedMap(Codec.STRING, ExtraCodecs.anyOf(Codec.BOOL, IntegerBounds.CODEC, Codec.STRING, Codec.STRING.listOf()))
                                                                 .xmap(StateRequirement::new, req -> req.properties);

        /**
         * Predicates in the format {@code "lit=true,waterlogged=false"}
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
                    if (!property.getPossibleValues().contains(bounds.min)
                    || !property.getPossibleValues().contains(bounds.max)
                    || !bounds.test((Integer) state.getValue(property)))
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
                        if (state.getValue(property).toString().equals(val.toString()))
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
                    if (!property.getPossibleValues().contains(value)
                    || !state.getValue(property).toString().equals(value.toString()))
                    {   return false;
                    }
                }
            }
            return true;
        }

        /**
         * @param block The block whose properties are used. If null, the values are kept as strings.
         */
        public static StateRequirement parse(Map<String, String> predicates, @Nullable Block block)
        {
            Map<String, Object> properties = new HashMap<>();
            if (block == null) properties.putAll(predicates);
            else predicates.forEach((key, value) ->
            {
                Property<?> property = block.getStateDefinition().getProperty(key);
                if (property != null)
                {   property.getValue(value).ifPresent(propertyValue -> properties.put(key, propertyValue));
                }
            });
            return new StateRequirement(properties);
        }

        /**
         * @return The required value of each property. Lists and ranges are left out.
         */
        public Map<String, String> toPredicates()
        {
            Map<String, String> predicates = new TreeMap<>();
            properties.forEach((key, value) ->
            {
                if (value instanceof StringRepresentable) predicates.put(key, ((StringRepresentable) value).getSerializedName());
                else if (value instanceof IntegerBounds)
                {
                    IntegerBounds bounds = (IntegerBounds) value;
                    if (bounds.min() == bounds.max()) predicates.put(key, String.valueOf(bounds.min()));
                }
                else if (!(value instanceof List<?>)) predicates.put(key, value.toString());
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
