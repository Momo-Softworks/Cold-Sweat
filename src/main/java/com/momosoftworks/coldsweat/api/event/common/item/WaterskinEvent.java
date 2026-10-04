package com.momosoftworks.coldsweat.api.event.common.item;

import net.minecraft.util.math.BlockPos;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fluids.FluidStack;

import javax.annotation.Nullable;

public abstract class WaterskinEvent extends PlayerEvent
{
    protected final ItemStack waterskin;
    protected ItemStack resultWaterskin;

    protected WaterskinEvent(ItemStack waterskin, ItemStack resultWaterskin, @Nullable PlayerEntity player)
    {   super(player);
        this.waterskin = waterskin;
        this.resultWaterskin = resultWaterskin;
    }

    public ItemStack getWaterskin()
    {   return waterskin;
    }
    public ItemStack getResultWaterskin()
    {   return resultWaterskin;
    }

    public void setResultWaterskin(ItemStack resultWaterskin)
    {   this.resultWaterskin = resultWaterskin;
    }

    public static class Fill extends WaterskinEvent
    {
        protected final World level;
        protected final BlockPos sourcePos;
        protected final FluidStack source;

        public Fill(ItemStack waterskin, ItemStack resultWaterskin, @Nullable PlayerEntity player, World level, BlockPos sourcePos, FluidStack source)
        {   super(waterskin, resultWaterskin, player);
            this.level = level;
            this.sourcePos = sourcePos;
            this.source = source;
        }

        public World getLevel()
        {   return level;
        }
        public BlockPos getSourcePos()
        {   return sourcePos;
        }
        public FluidStack getSource()
        {   return source;
        }
    }

    public static class Empty extends WaterskinEvent
    {
        public Empty(ItemStack waterskin, ItemStack resultWaterskin, @Nullable PlayerEntity player)
        {   super(waterskin, resultWaterskin, player);
        }
    }
}
