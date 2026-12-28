package com.momosoftworks.coldsweat.mixin;

import com.momosoftworks.coldsweat.api.event.vanilla.RenderHungerShankEvent;
import net.minecraft.client.gui.Gui;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Gui.class)
public class MixinHungerRender
{
    // The first blit of each shank is its background, which has its final (jittered) position
    @ModifyArg(method = "renderFood", index = 2,
               at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V", ordinal = 0))
    private int captureShank(ResourceLocation sprite, int x, int y, int width, int height)
    {
        NeoForge.EVENT_BUS.post(new RenderHungerShankEvent(x, y));
        return y;
    }
}
