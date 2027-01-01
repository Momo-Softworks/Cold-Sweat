package com.momosoftworks.coldsweat.api.registry;

import com.google.common.collect.Multimap;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.annotation.Internal;
import com.momosoftworks.coldsweat.api.temperature.block_temp.BlockTemp;
import com.momosoftworks.coldsweat.api.temperature.block_temp.ConfiguredBlockTemp;
import com.momosoftworks.coldsweat.data.codec.configuration.BlockTempData;
import com.momosoftworks.coldsweat.util.math.RegistryMultiMap;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.*;
import java.util.stream.Collectors;

public class BlockTempRegistry
{
    public static final List<BlockTemp> BLOCK_TEMPS = new ArrayList<>();
    public static final Multimap<Block, BlockTemp> MAPPED_BLOCKS = new RegistryMultiMap<>();
    public static final BlockTemp DEFAULT_BLOCK_TEMP = new BlockTemp()
    {
        @Override
        public double getTemperature(World world, LivingEntity entity, BlockState state, BlockPos pos, double distance)
        {   return 0;
        }
    };

    private static final Map<BlockTemp, ResourceLocation> IDS = new IdentityHashMap<>();

    public static synchronized void register(ResourceLocation id, BlockTemp blockTemp)
    {   IDS.put(blockTemp, id);
        register(blockTemp, false);
    }

    public static synchronized void registerFirst(ResourceLocation id, BlockTemp blockTemp)
    {   IDS.put(blockTemp, id);
        register(blockTemp, true);
    }

    /**
     * @return The ID that the BlockTemp was registered with, if it has one
     */
    public static synchronized Optional<ResourceLocation> getId(BlockTemp blockTemp)
    {   return Optional.ofNullable(IDS.get(blockTemp));
    }

    public static synchronized void register(BlockTemp blockTemp)
    {   register(blockTemp, false);
    }

    public static synchronized void registerFirst(BlockTemp blockTemp)
    {   register(blockTemp, true);
    }

    private static synchronized void register(BlockTemp blockTemp, boolean front)
    {
        blockTemp.getAffectedBlocks().forEach(block ->
        {
            Collection<BlockTemp> blockTemps = MAPPED_BLOCKS.get(block);
            if (!blockTemps.isEmpty() && blockTemp instanceof ConfiguredBlockTemp)
            {
                ConfiguredBlockTemp cfg = (ConfiguredBlockTemp) blockTemp;
                for (BlockTemp temp : blockTemps)
                {
                    if (temp instanceof ConfiguredBlockTemp && cfg.equals(temp))
                    {   ColdSweat.LOGGER.error("Skipping duplicate BlockTemp for \"{}\" as an identical one is already registered", block);
                        ColdSweat.LOGGER.debug("{}", cfg);
                        return;
                    }
                }
            }
            if (front)
            {
                List<BlockTemp> blockTempList = new ArrayList<>(blockTemps);
                blockTempList.add(0, blockTemp);
                blockTemps.clear();
                blockTemps.addAll(blockTempList);
            }
            else blockTemps.add(blockTemp);
        });
        if (front) BLOCK_TEMPS.add(0, blockTemp);
        else BLOCK_TEMPS.add(blockTemp);
    }

    /**
     * Sorts registered BlockTemps by priority
     * @param order The entries for all BlockTemps, starting with the highest priority
     */
    @Internal
    public static synchronized void sort(List<BlockTempData> order)
    {
        // Mapped to either the BlockTemp itself, or the config that it is created from
        Map<Object, Integer> priorities = new IdentityHashMap<>();
        for (int i = 0; i < order.size(); i++)
        {   BlockTempData data = order.get(i);
            priorities.putIfAbsent(data.blockTemp().isPresent() ? data.blockTemp().get() : data, i);
        }
        Comparator<BlockTemp> comparator = Comparator.comparingInt(blockTemp ->
        {   Object config = blockTemp instanceof ConfiguredBlockTemp ? ((ConfiguredBlockTemp) blockTemp).getData() : blockTemp;
            return priorities.getOrDefault(blockTemp, priorities.getOrDefault(config, Integer.MAX_VALUE));
        });
        BLOCK_TEMPS.sort(comparator);
        List<Map.Entry<Block, BlockTemp>> blocks = new ArrayList<>(MAPPED_BLOCKS.entries());
        blocks.sort(Map.Entry.comparingByValue(comparator));
        MAPPED_BLOCKS.clear();
        blocks.forEach(entry -> MAPPED_BLOCKS.put(entry.getKey(), entry.getValue()));
    }

    public static synchronized void flush()
    {
        MAPPED_BLOCKS.clear();
        BLOCK_TEMPS.clear();
        IDS.clear();
    }

    public static Collection<BlockTemp> getBlockTempsFor(BlockState blockstate)
    {
        if (blockstate.isAir()) return Arrays.asList(DEFAULT_BLOCK_TEMP);

        Block block = blockstate.getBlock();
        Collection<BlockTemp> blockTemps = MAPPED_BLOCKS.get(block);
        if (blockTemps.isEmpty())
        {
            blockTemps = new ArrayList<>(BLOCK_TEMPS.stream().filter(bt -> bt.hasBlock(block)).collect(Collectors.toList()));
            // If this block has no associated BlockTemps, give default implementation
            if (blockTemps.isEmpty())
            {   blockTemps.add(DEFAULT_BLOCK_TEMP);
            }
            MAPPED_BLOCKS.putAll(block, blockTemps);
            return blockTemps;
        }
        return blockTemps;
    }

    public static Optional<BlockTemp> getFirstBlockTempFor(BlockState blockstate, World level, BlockPos pos)
    {
        Collection<BlockTemp> blockTemps = getBlockTempsFor(blockstate);
        return blockTemps.stream().filter(temp -> temp.isValid(level, pos, blockstate)).findFirst();
    }
}
