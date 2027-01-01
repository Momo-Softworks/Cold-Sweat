package com.momosoftworks.coldsweat.api.temperature.block_temp;

import com.momosoftworks.coldsweat.data.codec.requirement.BlockRequirement.StateRequirement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A BlockTemp defined entirely by static values, except for its {@link BlockTemp#getTemperature(Level, LivingEntity, BlockState, BlockPos, double) getTemperature()} method.
 */
public abstract class SimpleBlockTemp extends BlockTemp
{
    protected final double minEffect;
    protected final double maxEffect;
    protected final double minTemp;
    protected final double maxTemp;
    protected final double range;
    protected final boolean fade;
    protected final boolean logarithmic;
    protected final StateRequirement stateRequirement;

    public SimpleBlockTemp(double minEffect, double maxEffect, double minTemp, double maxTemp, double range, boolean fade, boolean logarithmic, Block... blocks)
    {   this(minEffect, maxEffect, minTemp, maxTemp, range, fade, logarithmic, StateRequirement.NONE, blocks);
    }

    public SimpleBlockTemp(double minEffect, double maxEffect, double minTemp, double maxTemp, double range, boolean fade, boolean logarithmic,
                           StateRequirement stateRequirement, Block... blocks)
    {
        super(blocks);
        this.minEffect = minEffect;
        this.maxEffect = maxEffect;
        this.minTemp = minTemp;
        this.maxTemp = maxTemp;
        this.range = range;
        this.fade = fade;
        this.logarithmic = logarithmic;
        this.stateRequirement = stateRequirement;
    }

    public StateRequirement getStateRequirement()
    {   return this.stateRequirement;
    }

    @Override
    public boolean isValid(Level level, BlockPos pos, BlockState state)
    {   return this.stateRequirement.test(state);
    }

    @Override
    public double getMinEffect(LivingEntity entity, Level level, BlockPos pos, BlockState state)
    {   return this.minEffect;
    }

    @Override
    public double getMaxEffect(LivingEntity entity, Level level, BlockPos pos, BlockState state)
    {   return this.maxEffect;
    }

    @Override
    public double getMinTemp(LivingEntity entity, Level level, BlockPos pos, BlockState state)
    {   return this.minTemp;
    }

    @Override
    public double getMaxTemp(LivingEntity entity, Level level, BlockPos pos, BlockState state)
    {   return this.maxTemp;
    }

    @Override
    public double getRange(LivingEntity entity, Level level, BlockPos pos, BlockState state)
    {   return this.range;
    }

    @Override
    public boolean fades(LivingEntity entity, Level level, BlockPos pos, BlockState state)
    {   return this.fade;
    }

    @Override
    public boolean isLogarithmic(LivingEntity entity, Level level, BlockPos pos, BlockState state)
    {   return this.logarithmic;
    }

    @Override
    @Deprecated(since = "2.4.3", forRemoval = true)
    public double minEffect()
    {   return this.minEffect;
    }

    @Override
    @Deprecated(since = "2.4.3", forRemoval = true)
    public double maxEffect()
    {   return this.maxEffect;
    }

    @Override
    @Deprecated(since = "2.4.3", forRemoval = true)
    public double minTemperature()
    {   return this.minTemp;
    }

    @Override
    @Deprecated(since = "2.4.3", forRemoval = true)
    public double maxTemperature()
    {   return this.maxTemp;
    }

    @Override
    @Deprecated(since = "2.4.3", forRemoval = true)
    public double range()
    {   return this.range;
    }

    @Override
    @Deprecated(since = "2.4.3", forRemoval = true)
    public boolean fade()
    {   return this.fade;
    }

    @Override
    @Deprecated(since = "2.4.3", forRemoval = true)
    public boolean logarithmic()
    {   return this.logarithmic;
    }
}
