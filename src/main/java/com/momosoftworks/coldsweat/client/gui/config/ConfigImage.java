package com.momosoftworks.coldsweat.client.gui.config;

import net.minecraft.util.text.StringTextComponent;
import com.mojang.blaze3d.matrix.MatrixStack;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.gui.widget.Widget;
import net.minecraft.util.ResourceLocation;

public class ConfigImage extends Widget
{
    ResourceLocation texture;
    int u, v;

    public ConfigImage(ResourceLocation texture, int x, int y, int width, int height, int u, int v)
    {   super(x, y, width, height, StringTextComponent.EMPTY);
        this.texture = texture;
        this.u = u;
        this.v = v;
    }

    @Override
    public void renderButton(MatrixStack poseStack, int mouseX, int mouseY, float partialTick)
    {
        GuiGraphics graphics = new GuiGraphics(poseStack);
        graphics.blit(texture, this.x, this.y, u, v, width, height);
    }

    @Override
    public boolean isMouseOver(double mouseX, double mouseY)
    {   return mouseX >= this.x && mouseY >= this.y && mouseX < this.x + this.width && mouseY < this.y + this.height;
    }
}
