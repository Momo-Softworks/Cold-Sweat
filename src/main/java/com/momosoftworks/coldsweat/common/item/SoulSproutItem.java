package com.momosoftworks.coldsweat.common.item;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.dispenser.DispenseBehavior;
import com.momosoftworks.coldsweat.common.block.SoulStalkBlock;
import com.momosoftworks.coldsweat.core.init.ModBlocks;
import com.momosoftworks.coldsweat.data.tag.ModBlockTags;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.state.BlockState;

public class SoulSproutItem extends BlockItem
{
    public SoulSproutItem(Block block, Properties properties)
    {   super(block, properties);
    }

    @Override
    protected boolean placeBlock(BlockPlaceContext context, BlockState state)
    {
        boolean placed = super.placeBlock(context, state);
        if (placed && context.getPlayer() instanceof ServerPlayer player)
        {
            // Grant the player the "A Seedy Place" advancement
            if (player.level().getServer() != null)
            {   AdvancementHolder seedyPlace = player.level().getServer().getAdvancements().get(Identifier.withDefaultNamespace("husbandry/plant_seed"));
                if (seedyPlace != null)
                {   player.getAdvancements().award(seedyPlace, "nether_wart");
                }
            }
        }
        return placed;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity)
    {   entity.clearFire();
        return super.finishUsingItem(stack, level, entity);
    }

    /**
     * Plants the soul sprout in front of the dispenser
     */
    public static class PlantDispenseBehavior implements DispenseBehavior
    {
        public static final PlantDispenseBehavior INSTANCE = new PlantDispenseBehavior();
        public static final MapCodec<PlantDispenseBehavior> MAP_CODEC = MapCodec.unit(INSTANCE);

        @Override
        public DispenseResult execute(BlockSource source, ItemStack stack)
        {
            Level level = source.level();
            BlockPos frontPos = BlockPos.containing(DispenserBlock.getDispensePosition(source));
            BlockState frontState = level.getBlockState(frontPos);
            BlockState groundState = level.getBlockState(frontPos.below());

            if (frontState.canBeReplaced() && frontState.getFluidState().isEmpty()
            && groundState.is(ModBlockTags.SOUL_STALK_PLACEABLE_ON))
            {
                level.setBlock(frontPos, ModBlocks.SOUL_STALK.value().defaultBlockState().setValue(SoulStalkBlock.SECTION, SoulStalkBlock.Section.BUD), 3);
                stack.shrink(1);
                return DispenseResult.success(stack);
            }
            return DispenseResult.failure();
        }

        @Override
        public MapCodec<PlantDispenseBehavior> codec()
        {   return MAP_CODEC;
        }
    }
}
