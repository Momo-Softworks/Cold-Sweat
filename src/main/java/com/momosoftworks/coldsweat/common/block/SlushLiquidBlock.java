package com.momosoftworks.coldsweat.common.block;

import javax.annotation.Nullable;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.redstone.Orientation;
import com.momosoftworks.coldsweat.common.fluid.SlushFluid;
import com.momosoftworks.coldsweat.data.tag.ModFluidTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.event.EventHooks;

import java.util.function.Supplier;

public class SlushLiquidBlock extends LiquidBlock
{
    public SlushLiquidBlock(Supplier<? extends FlowingFluid> fluid, Properties properties)
    {   super(fluid.get(), properties);
    }

    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effectApplier, boolean isPrecise)
    {
        if (entity.canFreeze())
        {   entity.setIsInPowderSnow(true);
        }
        super.entityInside(state, level, pos, entity, effectApplier, isPrecise);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving)
    {
        if (this.shouldFreeze(level, pos, state))
        {   return;
        }
        super.onPlace(state, level, pos, oldState, isMoving);
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation fromPos, boolean isMoving)
    {
        if (this.shouldFreeze(level, pos, state))
        {   return;
        }
        super.neighborChanged(state, level, pos, block, fromPos, isMoving);
    }

    /**
     * Checks if water is adjacent to this slush block and freezes if appropriate.
     * Returns true if the block was frozen (replaced).
     */
    private boolean shouldFreeze(Level level, BlockPos pos, BlockState state)
    {
        if (this.fluid.defaultFluidState().is(ModFluidTags.SLUSH))
        {
            FluidState slushState = level.getFluidState(pos);

            for (Direction direction : POSSIBLE_FLOW_DIRECTIONS)
            {
                BlockPos neighborPos = pos.relative(direction);
                FluidState neighborFluid = level.getFluidState(neighborPos);

                if (neighborFluid.is(FluidTags.WATER))
                {
                    if (direction == Direction.DOWN)
                    {
                        Block resultBlock = Blocks.SNOW_BLOCK;
                        level.setBlockAndUpdate(pos.below(), EventHooks.fireFluidPlaceBlockEvent(level, pos.below(), pos, resultBlock.defaultBlockState()));
                        SlushFluid.fizz(level, pos);
                    }
                    else
                    {
                        Block resultBlock = slushState.isSource() ? Blocks.ICE : Blocks.SNOW_BLOCK;
                        level.setBlockAndUpdate(pos, EventHooks.fireFluidPlaceBlockEvent(level, pos, pos, resultBlock.defaultBlockState()));
                        SlushFluid.fizz(level, pos);
                    }
                    return true;
                }
            }
        }
        return false;
    }
}