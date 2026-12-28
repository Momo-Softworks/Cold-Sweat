package com.momosoftworks.coldsweat.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.momosoftworks.coldsweat.api.event.vanilla.RenderHungerShankEvent;
import net.minecraft.client.gui.Gui;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Gui.class)
public class MixinHungerRender
{
    // The first blit of each shank is its background, which has its final (jittered) position
    @ModifyArg(method = "extractFood", index = 3,
               at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V", ordinal = 0))
    private int captureShank(RenderPipeline pipeline, Identifier sprite, int x, int y, int width, int height)
    {
        NeoForge.EVENT_BUS.post(new RenderHungerShankEvent(x, y));
        return y;
    }
}
