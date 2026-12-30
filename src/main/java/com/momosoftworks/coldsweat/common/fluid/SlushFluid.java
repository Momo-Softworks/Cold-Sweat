package com.momosoftworks.coldsweat.common.fluid;

import net.minecraft.world.level.LevelReader;
import net.minecraft.server.level.ServerLevel;
import com.momosoftworks.coldsweat.core.init.ModBlocks;
import com.momosoftworks.coldsweat.core.init.ModItems;
import com.momosoftworks.coldsweat.core.init.ModSounds;
import com.momosoftworks.coldsweat.util.registries.ModGameRules;
import com.momosoftworks.coldsweat.util.world.WorldHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;

import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;

public class SlushFluid extends BaseFlowingFluid
{
    public SlushFluid(Fluid.Properties properties)
    {   super(properties, ModBlocks.SLUSH);
    }

    public static BlockBehaviour.Properties getBlockProperties()
    {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.ICE)
                .replaceable()
                .noCollision()
                .randomTicks()
                .strength(100.0F)
                .pushReaction(PushReaction.POPPED)
                .noLootTable()
                .liquid()
                .noSound();
    }

    public static Fluid.Properties getFluidProperties()
    {
        return Fluid.Properties.of()
                .bucketItem(ModItems.SLUSH_BUCKET.key())
                .soundEvent(ModSounds.BUCKET_FILL_SLUSH.value())
                .explosionResistance(100)
                .drag(0.8f)
                .fallDistanceMultiplier(0.2f)
                .pathfindable()
                .descriptionId("block.cold_sweat.slush")
                .sound(SoundActions.BUCKET_EMPTY, ModSounds.BUCKET_EMPTY_SLUSH.value())
                .itemMovementMultiplier(0.95f)
                .supportsBoating(true)
                .canExtinguish(true)
                .canHydrate(true);
    }

    @Override
    protected int getSlopeFindDistance(LevelReader level)
    {   return 2;
    }

    @Override
    protected int getDropOff(LevelReader level)
    {   return 2;
    }

    @Override
    public int getTickDelay(LevelReader level)
    {   return 30;
    }

    @Override
    public double getFlowScale(Level level)
    {   return 0.00235;
    }

    @Override
    public boolean canConvertToSource(FluidState state, ServerLevel level, BlockPos pos)
    {   return level.getGameRules().get(ModGameRules.RULE_SLUSH_SOURCE_CONVERSION.get());
    }

    @Override
    protected void spreadTo(LevelAccessor level, BlockPos pos, BlockState blockState, Direction direction, FluidState fluidState)
    {
        FluidState targetFluidState = level.getFluidState(pos);

        if (targetFluidState.is(FluidTags.WATER))
        {
            BlockState resultBlock = Blocks.SNOW_BLOCK.defaultBlockState();

            if (blockState.getBlock() instanceof LiquidBlock)
            {   level.setBlock(pos, EventHooks.fireFluidPlaceBlockEvent(level, pos, pos, resultBlock), 3);
            }
            fizz(level, pos);
            return;
        }
        super.spreadTo(level, pos, blockState, direction, fluidState);
    }

    public static void fizz(LevelAccessor ilevel, BlockPos pos)
    {
        if (ilevel instanceof Level level)
        {
            Vec3 centerPos = Vec3.atCenterOf(pos);
            BlockParticleOption particleData = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState());
            WorldHelper.spawnParticleBatch(level, particleData, centerPos.x, centerPos.y, centerPos.z, 0.6, 0.6, 0.6, 15, 0.1);
            level.playSound(null, pos, SoundEvents.SNOW.breakSound().orElseThrow().value(), SoundSource.BLOCKS);
        }
    }
}
