package com.momosoftworks.coldsweat.data.tag;

import com.momosoftworks.coldsweat.ColdSweat;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

public class ModBiomeTags
{
    private static TagKey<Biome> createTag(String name)
    {   return TagKey.create(Registry.BIOME_REGISTRY, new ResourceLocation(ColdSweat.MOD_ID, name));
    }

    private static TagKey<Biome> createForgeTag(String name)
    {   return TagKey.create(Registry.BIOME_REGISTRY, new ResourceLocation("forge", name));
    }
}