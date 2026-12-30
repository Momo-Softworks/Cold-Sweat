package com.momosoftworks.coldsweat.core.init;

import com.mojang.serialization.MapCodec;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.common.world.feature.SoulStalkFeature;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModFeatures
{
    public static final DeferredRegister<MapCodec<? extends Feature>> FEATURE_TYPES = DeferredRegister.create(Registries.FEATURE_TYPE, ColdSweat.MOD_ID);

    public static final DeferredHolder<MapCodec<? extends Feature>, MapCodec<SoulStalkFeature>> SOUL_STALK_FEATURE = FEATURE_TYPES.register("soul_stalk", () -> SoulStalkFeature.CODEC);
}
