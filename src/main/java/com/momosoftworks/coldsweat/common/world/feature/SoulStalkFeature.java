package com.momosoftworks.coldsweat.common.world.feature;

import java.util.List;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.block.Blocks;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;
import com.momosoftworks.coldsweat.common.block.SoulStalkBlock;
import com.momosoftworks.coldsweat.core.init.ModBlocks;
import com.momosoftworks.coldsweat.data.tag.ModBlockTags;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.stateproviders.RuleBasedStateProvider;

import java.util.Random;

public record SoulStalkFeature(int tries, int minCount, int maxCount, int spreadXZ, int spreadY, int diskWidth, int diskHeight, double diskDecay, RuleBasedStateProvider diskStateProvider, BlockPredicate replaceBlocks) implements Feature
{
    public static final MapCodec<SoulStalkFeature> CODEC = RecordCodecBuilder.mapCodec((instance) -> {
        return instance.group(
                // Required fields
                Codec.INT.fieldOf("tries").orElse(1).forGetter(config -> config.tries),
                Codec.INT.fieldOf("min_count").orElse(0).forGetter(config -> config.minCount),
                Codec.INT.fieldOf("max_count").orElse(1).forGetter(config -> config.maxCount),
                Codec.INT.fieldOf("spread_xz").orElse(1).forGetter(config -> config.spreadXZ),
                Codec.INT.fieldOf("spread_y").orElse(1).forGetter(config -> config.spreadY),
                // Optional fields
                Codec.INT.fieldOf("disk_width").orElse(0).forGetter(config -> config.diskWidth),
                Codec.INT.fieldOf("disk_height").orElse(0).forGetter(config -> config.diskHeight),
                ExtraCodecs.DOUBLE.fieldOf("disk_decay").orElse(0.0).forGetter(config -> config.diskDecay),
                RuleBasedStateProvider.CODEC.codec().fieldOf("disk_state_provider").orElse(new RuleBasedStateProvider(BlockStateProvider.holderOf(Blocks.AIR), List.of())).forGetter(config -> config.diskStateProvider),
                BlockPredicate.CODEC.fieldOf("disk_replace_target").orElse(BlockPredicate.not(BlockPredicate.alwaysTrue())).forGetter(config -> config.replaceBlocks)
        ).apply(instance, SoulStalkFeature::new);
    });

    @Override
    public MapCodec<SoulStalkFeature> codec()
    {   return CODEC;
    }

    public boolean isAirOrLeaves(WorldGenLevel level, BlockPos pos)
    {   return level.getBlockState(pos).isAir() || level.getBlockState(pos).is(BlockTags.LEAVES);
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator chunkGenerator, RandomSource random, BlockPos origin)
    {
        BlockPos.MutableBlockPos pos = origin.mutable();

        int successes = 0;
        for (int t = 0; t < this.tries; t++)
        {   pos.set(origin).move(random.nextInt(this.spreadXZ) - this.spreadXZ / 2,
                                           random.nextInt(this.spreadY)  - this.spreadY / 2,
                                           random.nextInt(this.spreadXZ) - this.spreadXZ / 2);
            // Get ground level
            int startY = pos.getY();
            int minHeight = level.getMinY();
            int maxHeight = (level.getMaxY() + 1);
            for (int i = -10; i < 10; i++)
            {   pos.setY(startY + i);
                if (pos.getY() < minHeight) continue;
                if (pos.getY() > maxHeight) break;
                if (level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).isCollisionShapeFullBlock(level, pos.below()))
                {   break;
                }
            }
            // Spawn a disk of soul sand under the soul stalk if needed
            if (!level.getBlockState(pos.below()).is(ModBlockTags.SOUL_STALK_PLACEABLE_ON))
            {   placeDisk(level, pos);
            }

            // Place the soul stalk
            if (level.getBlockState(pos.below()).is(ModBlockTags.SOUL_STALK_PLACEABLE_ON) && level.getBlockState(pos.above()).isAir())
            {
                level.setBlock(pos, ModBlocks.SOUL_STALK.value().defaultBlockState().setValue(SoulStalkBlock.SECTION, SoulStalkBlock.Section.BASE), 2);
                int height = new Random().nextInt(5) + 2;
                for (int i = 0; i < height && isAirOrLeaves(level, pos.above()); i++)
                {   pos.move(0, 1, 0);
                    level.setBlock(pos, ModBlocks.SOUL_STALK.value().defaultBlockState().setValue(SoulStalkBlock.SECTION, SoulStalkBlock.getRandomMidsection()), 2);
                }
                level.setBlock(pos, ModBlocks.SOUL_STALK.value().defaultBlockState().setValue(SoulStalkBlock.SECTION, SoulStalkBlock.Section.TOP), 2);

                successes++;
                int minCount = this.minCount;
                int maxCount = this.maxCount;
                if (successes >= maxCount
                || (successes >= minCount && random.nextInt(0, maxCount - minCount) == 0))
                {   break;
                }
            }
        }
        return successes > 0;
    }

    private void placeDisk(WorldGenLevel level, BlockPos pos)
    {
        int diskWidth = this.diskWidth;
        int diskHeight = this.diskHeight;
        double diskDecay = this.diskDecay;
        RuleBasedStateProvider diskProvider = this.diskStateProvider;
        BlockPredicate diskReplacer = this.replaceBlocks;

        if (diskWidth <= 0 || diskHeight <= 0 || diskProvider == null || diskReplacer == null)
        {   return;
        }
        for (int x = -diskWidth; x <= diskWidth; x++)
        {
            for (int y = -diskHeight; y <= diskHeight; y++)
            {
                for (int z = -diskWidth; z <= diskWidth; z++)
                {
                    if (Math.pow((double) x / diskWidth, 2) + Math.pow((double) y / diskHeight, 2) + Math.pow((double) z / diskWidth, 2) < 1)
                    {
                        BlockPos diskPos = pos.offset(x, y, z);
                        double distance = Math.sqrt(diskPos.distSqr(pos));
                        double distFactor = CSMath.blend(level.getRandom().nextDouble(), 0, distance, 0, diskWidth);
                        // Place block
                        if ((distance <= 1 || distFactor > diskDecay)
                        && diskReplacer.test(level, diskPos))
                        {   level.setBlock(diskPos, diskProvider.getState(level, level.getRandom(), diskPos), 2);
                        }
                    }
                }
            }
        }
    }
}
