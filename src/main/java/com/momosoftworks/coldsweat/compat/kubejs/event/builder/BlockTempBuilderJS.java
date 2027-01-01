package com.momosoftworks.coldsweat.compat.kubejs.event.builder;

import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.temperature.block_temp.BlockTemp;
import com.momosoftworks.coldsweat.api.temperature.block_temp.SimpleBlockTemp;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.codec.requirement.BlockRequirement;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import dev.latvian.mods.kubejs.level.CachedLevelBlock;
import dev.latvian.mods.kubejs.level.LevelBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.*;
import java.util.function.Predicate;

public class BlockTempBuilderJS
{
    public final NegatableList<Either<TagKey<Block>, Block>> blocks = new NegatableList<>();
    public double maxEffect = Double.POSITIVE_INFINITY;
    public double maxTemperature = Double.POSITIVE_INFINITY;
    public double minTemperature = Double.NEGATIVE_INFINITY;
    public double range = ConfigSettings.BLOCK_RANGE.get();
    public boolean fade = true;
    public Temperature.Units units = Temperature.Units.MC;
    public boolean logarithmic = false;
    public Map<String, Object> state = new HashMap<>();
    public Predicate<LevelBlock> predicate = blockInstance -> true;

    public BlockTempBuilderJS()
    {}

    public BlockTempBuilderJS blocks(String... blocks)
    {
        ConfigHelper.getBlocks(blocks).forEach(block -> this.blocks.add(block, false), block -> this.blocks.add(block, true));
        return this;
    }

    public BlockTempBuilderJS maxEffect(double maxEffect)
    {
        this.maxEffect = Temperature.convert(maxEffect, units, Temperature.Units.MC, false);
        return this;
    }

    public BlockTempBuilderJS maxTemperature(double maxTemperature)
    {
        this.maxTemperature = Temperature.convert(maxTemperature, units, Temperature.Units.MC, true);
        return this;
    }

    public BlockTempBuilderJS minTemperature(double minTemperature)
    {
        this.minTemperature = Temperature.convert(minTemperature, units, Temperature.Units.MC, true);
        return this;
    }

    public BlockTempBuilderJS range(double range)
    {
        this.range = range;
        return this;
    }

    public BlockTempBuilderJS fades(boolean fade)
    {
        this.fade = fade;
        return this;
    }

    public BlockTempBuilderJS blockPredicate(Predicate<LevelBlock> predicate)
    {
        this.predicate = predicate;
        return this;
    }

    public BlockTempBuilderJS state(String name, Object value)
    {
        Optional<Block> block = RegistryHelper.mapRegistryTagList(BuiltInRegistries.BLOCK, this.blocks).stream().findFirst();
        if (block.isEmpty())
        {   ColdSweat.LOGGER.error("No blocks have been added to this KubeJS block temp yet. Cannot add state check {{} = {}}", name, value);
            return this;
        }
        // Get the property with the given name
        Property<?> property = block.get().getStateDefinition().getProperty(name);
        if (property != null)
        {
            // Parse the desired value for this property
            property.getValue(value.toString()).ifPresent(propertyValue ->
            {   // Append the new predicate to the existing one
                state.put(name, propertyValue);
            });
        }
        return this;
    }

    public BlockTempBuilderJS units(Temperature.Units units)
    {
        this.units = units;
        return this;
    }

    public BlockTempBuilderJS logarithmic(boolean logarithmic)
    {
        this.logarithmic = logarithmic;
        return this;
    }

    @FunctionalInterface
    public interface Function
    {
        double getTemperature(Level level, LivingEntity entity, BlockState state, BlockPos pos, double distance);
    }

    public BlockTemp build(Function function)
    {
        BlockRequirement.StateRequirement stateRequirement = new BlockRequirement.StateRequirement(state);
        return new SimpleBlockTemp(-maxEffect, maxEffect, minTemperature, maxTemperature, range, fade,
                                   logarithmic, RegistryHelper.mapRegistryTagList(BuiltInRegistries.BLOCK, blocks).toArray(new Block[0]))
        {
            @Override
            public double getTemperature(Level level, LivingEntity entity, BlockState state, BlockPos pos, double distance)
            {   return Temperature.convert(function.getTemperature(level, entity, state, pos, distance), units, Temperature.Units.MC, false);
            }

            @Override
            public boolean isValid(Level level, BlockPos pos, BlockState state)
            {   return this.hasBlock(state.getBlock()) && predicate.test(new CachedLevelBlock(level, pos)) && stateRequirement.test(state);
            }
        };
    }
}
