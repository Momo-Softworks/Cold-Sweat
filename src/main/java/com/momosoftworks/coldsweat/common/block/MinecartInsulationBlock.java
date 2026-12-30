package com.momosoftworks.coldsweat.common.block;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;

import com.momosoftworks.coldsweat.core.init.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.Collections;
import java.util.List;

public class MinecartInsulationBlock extends Block
{
    public static Properties getProperties()
    {
        return Properties
                .of()
                .sound(BlockSoundSets.WOOL)
                .strength(0f, 0f);
    }

    public static Item.Properties getItemProperties()
    {
        return new Item.Properties();
    }

    public Item asItem()
    {   return ModItems.MINECART_INSULATION.value();
    }

    public MinecartInsulationBlock(Properties properties)
    {
        super(properties);
        this.registerDefaultState(this.defaultBlockState());
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder)
    {   return Collections.emptyList();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState();
    }

    @Override
    public BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos blockPos, Direction direction, BlockPos otherBlockPos, BlockState otherState, RandomSource random)
    {
        return Blocks.AIR.defaultBlockState();
    }
}
