package com.momosoftworks.coldsweat.data.tag;

import com.momosoftworks.coldsweat.ColdSweat;
import net.minecraft.block.Block;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ITag;
import net.minecraft.util.ResourceLocation;

public class ModBlockTags
{
    public static final ITag.INamedTag<Block> SOUL_STALK_PLACEABLE_ON = createTag("may_place_on/soul_stalk");
    public static final ITag.INamedTag<Block> SOUL_SAND_REPLACEABLE = createTag("soul_sand_replaceable");

    public static final ITag.INamedTag<Block> HEARTH_SPREAD_WHITELIST = createTag("hearth/spread_whitelist");
    public static final ITag.INamedTag<Block> HEARTH_SPREAD_BLACKLIST = createTag("hearth/spread_blacklist");

    public static final ITag.INamedTag<Block> IGNORE_SLEEP_CHECK = createTag("ignore_sleep_check");
    public static final ITag.INamedTag<Block> CONNECTS_SMOKESTACK = createTag("connects_smokestack");
    public static final ITag.INamedTag<Block> THERMAL_SOURCE = createTag("thermal_source");

    public static final ITag.INamedTag<Block> GOATS_SPAWNABLE_ON = createTag("goats_spawnable_on");

    public static final ITag.INamedTag<Block> SOUL_FIRE = createForgeTag("soul_fire");

    public static final ITag.INamedTag<Block> FURNACES = createForgeTag("furnaces");

    private static ITag.INamedTag<Block> createTag(String name)
    {   return BlockTags.bind(new ResourceLocation(ColdSweat.MOD_ID, name).toString());
    }

    private static ITag.INamedTag<Block> createForgeTag(String name)
    {   return BlockTags.bind(new ResourceLocation("forge", name).toString());
    }
}
