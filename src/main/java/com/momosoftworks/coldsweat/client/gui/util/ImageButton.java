package com.momosoftworks.coldsweat.client.gui.util;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.StringTextComponent;

/**
 * An image button with a texture for when it is disabled (below the highlighted one), which is part of Minecraft in 1.19+
 */
public class ImageButton extends net.minecraft.client.gui.widget.button.ImageButton
{
    private final ResourceLocation texture;
    private final int u;
    private final int v;
    private final int hoverOffset;
    private final int textureWidth;
    private final int textureHeight;

    public ImageButton(int x, int y, int width, int height, int u, int v, int hoverOffset, ResourceLocation texture, IPressable onPress)
    {   this(x, y, width, height, u, v, hoverOffset, texture, 256, 256, onPress, StringTextComponent.EMPTY);
    }

    public ImageButton(int x, int y, int width, int height, int u, int v, int hoverOffset, ResourceLocation texture, int textureWidth, int textureHeight, IPressable onPress, ITextComponent message)
    {
        super(x, y, width, height, u, v, hoverOffset, texture, textureWidth, textureHeight, onPress, message);
        this.texture = texture;
        this.u = u;
        this.v = v;
        this.hoverOffset = hoverOffset;
        this.textureWidth = textureWidth;
        this.textureHeight = textureHeight;
    }

    @Override
    public void renderButton(MatrixStack poseStack, int mouseX, int mouseY, float partialTick)
    {
        if (this.active)
        {   super.renderButton(poseStack, mouseX, mouseY, partialTick);
            return;
        }
        new GuiGraphics(poseStack).blit(texture, this.x, this.y, u, v + hoverOffset * 2, this.width, this.height, textureWidth, textureHeight);
        if (this.isHovered)
        {   this.renderToolTip(poseStack, mouseX, mouseY);
        }
    }
}
