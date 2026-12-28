package com.momosoftworks.coldsweat.mixin;

import com.momosoftworks.coldsweat.api.event.vanilla.RenderHungerShankEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.common.MinecraftForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ForgeGui.class)
public class MixinHungerRender
{
    // The first blit of each shank is its background, which has its final (jittered) position
    @ModifyArg(method = "renderFood", remap = false, index = 2,
               at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V", ordinal = 0, remap = true))
    private int captureShank(ResourceLocation texture, int x, int y, int u, int v, int width, int height)
    {
        MinecraftForge.EVENT_BUS.post(new RenderHungerShankEvent(x, y));
        return y;
    }
}
