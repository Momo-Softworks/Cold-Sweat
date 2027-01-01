package com.momosoftworks.coldsweat.api.event.core.registry;

import com.momosoftworks.coldsweat.api.registry.BlockTempRegistry;
import com.momosoftworks.coldsweat.api.temperature.block_temp.BlockTemp;
import com.momosoftworks.coldsweat.config.ConfigLoadingHandler;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.codec.configuration.BlockTempData;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.Event;

/**
 * Fired when the {@link BlockTemp} registry is being built ({@link BlockTempRegistry}). <br>
 * The event is fired during {@link net.minecraftforge.event.world.WorldEvent.Load}. <br>
 * <br>
 * Use {@code BlockTempRegistry.flush()} if calling manually to prevent duplicates. <br>
 * (You probably shouldn't ever do that anyway) <br>
 * <br>
 * This event is not {@link net.minecraftforge.eventbus.api.Cancelable}. <br>
 * <br>
 * This event is fired on the {@link MinecraftForge#EVENT_BUS}.
 */
public class BlockTempRegisterEvent extends Event
{
    /**
     * Adds a new {@link BlockTemp} to the registry.
     *
     * @param id Identifies the BlockTemp in the config menu. This should never change.
     * @param blockTemp The BlockTemp to add.
     */
    public void register(ResourceLocation id, BlockTemp blockTemp)
    {
        if (ConfigLoadingHandler.isRemoved(new BlockTempData(blockTemp), ModRegistries.BLOCK_TEMP_DATA))
        {   return;
        }
        BlockTempRegistry.register(id, blockTemp);
    }

    /**
     * Adds a new {@link BlockTemp} that is used before those that are already registered, including configs.
     *
     * @param id Identifies the BlockTemp in the config menu. This should never change.
     * @param blockTemp The BlockTemp to add.
     */
    public void registerFirst(ResourceLocation id, BlockTemp blockTemp)
    {
        if (ConfigLoadingHandler.isRemoved(new BlockTempData(blockTemp), ModRegistries.BLOCK_TEMP_DATA))
        {   return;
        }
        BlockTempRegistry.registerFirst(id, blockTemp);
    }

    /**
     * @deprecated Use {@link #register(ResourceLocation, BlockTemp)}
     */
    @Deprecated
    public void register(BlockTemp blockTemp)
    {
        if (ConfigLoadingHandler.isRemoved(new BlockTempData(blockTemp), ModRegistries.BLOCK_TEMP_DATA))
        {   return;
        }
        BlockTempRegistry.register(blockTemp);
    }

    /**
     * @deprecated Use {@link #registerFirst(ResourceLocation, BlockTemp)}
     */
    @Deprecated
    public void registerFirst(BlockTemp blockTemp)
    {
        if (ConfigLoadingHandler.isRemoved(new BlockTempData(blockTemp), ModRegistries.BLOCK_TEMP_DATA))
        {   return;
        }
        BlockTempRegistry.registerFirst(blockTemp);
    }
}
