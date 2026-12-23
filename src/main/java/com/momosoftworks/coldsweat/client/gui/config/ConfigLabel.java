package com.momosoftworks.coldsweat.client.gui.config;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.client.Minecraft;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.gui.widget.Widget;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Color;

public class ConfigLabel extends Widget
{
    public final String id;

    public ConfigLabel(String id, ITextComponent text, int x, int y)
    {
        super(x, y, Minecraft.getInstance().font.width(text), Minecraft.getInstance().font.lineHeight, text);
        this.id = id;
        this.x = x;
        this.y = y;
    }

    @Override
    public void renderButton(MatrixStack poseStack, int pmousex, int mouseY, float partialTick)
    {
        GuiGraphics graphics = new GuiGraphics(poseStack);
        int color = CSMath.getIfNotNull(this.getMessage().getStyle().getColor(), Color::getValue, 0xFFFFFF);
        graphics.drawString(Minecraft.getInstance().font, this.getMessage(), this.x, this.y, color, true);
    }

    @Override
    public boolean isMouseOver(double mouseX, double mouseY)
    {
        return mouseX >= this.x - 5 && mouseY >= this.y - 5 && mouseX < this.x + Minecraft.getInstance().font.width(this.getMessage()) + 5 && mouseY < this.y + Minecraft.getInstance().font.lineHeight + 5;
    }
}
