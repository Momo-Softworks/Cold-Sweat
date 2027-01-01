package com.momosoftworks.coldsweat.client.gui.tooltip;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.momosoftworks.coldsweat.client.gui.AbstractHearthScreen;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import com.momosoftworks.coldsweat.common.blockentity.HearthBlockEntity;
import com.momosoftworks.coldsweat.data.codec.configuration.FuelData.FuelType;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.util.ResourceLocation;

public class ClientFuelTooltip extends Tooltip
{
    private final FuelType type;
    private final boolean cold;
    private final int fuel;
    private final int maxFuel;

    public ClientFuelTooltip(FuelType type, int fuel)
    {
        this.type = type;
        this.cold = type.isCold(fuel);
        this.fuel = type == FuelType.HEARTH ? Math.abs(fuel) : fuel;
        this.maxFuel = type == FuelType.SOUL_LAMP ? 64 : 1000;
    }

    private String getText()
    {   return fuel + "/" + maxFuel;
    }

    private int getGaugeWidth()
    {   return type == FuelType.SOUL_LAMP ? 30 : 14;
    }

    @Override
    public int getHeight()
    {   return type == FuelType.SOUL_LAMP ? 8 : 14;
    }

    @Override
    public int getWidth(FontRenderer font)
    {   return this.getGaugeWidth() + 4 + font.width(this.getText());
    }

    @Override
    public void renderImage(FontRenderer font, int x, int y, MatrixStack poseStack, ItemRenderer itemRenderer, int blitOffset)
    {
        GuiGraphics graphics = new GuiGraphics(poseStack);
        graphics.setColor(1, 1, 1, 1);
        if (type == FuelType.SOUL_LAMP)
        {
            ResourceLocation texture = ClientSoulspringTooltip.TOOLTIP_LOCATION.get();
            graphics.blit(texture, x, y, 0, 0, 30, 8, 30, 34);
            graphics.blit(texture, x, y, 0, 16, (int) CSMath.blend(0f, 30f, fuel, 0, maxFuel), 8, 30, 34);
        }
        else AbstractHearthScreen.renderFuelGauge(cold ? HearthBlockEntity.FuelType.COLD : HearthBlockEntity.FuelType.HOT, poseStack, x, y, fuel, maxFuel);
        graphics.drawString(font, this.getText(), x + this.getGaugeWidth() + 4, y + (this.getHeight() - font.lineHeight) / 2 + 1, 0xFFFFFF);
    }
}
