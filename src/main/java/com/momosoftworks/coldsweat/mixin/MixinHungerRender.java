package com.momosoftworks.coldsweat.mixin;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.momosoftworks.coldsweat.api.event.vanilla.RenderHungerShankEvent;
import net.minecraftforge.client.gui.ForgeIngameGui;
import net.minecraftforge.common.MinecraftForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ForgeIngameGui.class)
public class MixinHungerRender
{
    // The first blit of each shank is its background, which has its final (jittered) position
    @ModifyArg(method = "renderFood", remap = false, index = 2,
               at = @At(value = "INVOKE", target = "Lnet/minecraftforge/client/gui/ForgeIngameGui;blit(Lcom/mojang/blaze3d/matrix/MatrixStack;IIIIII)V", ordinal = 0, remap = true))
    private int captureShank(MatrixStack matrixStack, int x, int y, int u, int v, int width, int height)
    {
        MinecraftForge.EVENT_BUS.post(new RenderHungerShankEvent(x, y));
        return y;
    }
}
