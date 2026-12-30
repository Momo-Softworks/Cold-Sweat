package com.momosoftworks.coldsweat.client.event;

import com.momosoftworks.coldsweat.ColdSweat;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import com.momosoftworks.coldsweat.client.renderer.block.HearthBlockEntityRenderer;
import com.momosoftworks.coldsweat.client.renderer.block.IceboxBlockEntityRenderer;
import com.momosoftworks.coldsweat.core.init.ModBlockEntities;

public class RegisterBERs
{
    public static final DependentDeferredRegister.BlockEntityRenderers BLOCK_ENTITY_RENDERERS = DependentDeferredRegister.createBlockEntityRenderers(ColdSweat.MOD_ID);

    static
    {
        BLOCK_ENTITY_RENDERERS.registerRenderer(ModBlockEntities.ICEBOX, IceboxBlockEntityRenderer::new);
        BLOCK_ENTITY_RENDERERS.registerRenderer(ModBlockEntities.HEARTH, HearthBlockEntityRenderer::new);
    }
}
