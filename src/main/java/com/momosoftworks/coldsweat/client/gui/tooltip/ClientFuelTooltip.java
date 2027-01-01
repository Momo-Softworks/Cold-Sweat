package com.momosoftworks.coldsweat.client.gui.tooltip;

import com.momosoftworks.coldsweat.client.gui.AbstractHearthScreen;
import com.momosoftworks.coldsweat.common.blockentity.HearthBlockEntity;
import com.momosoftworks.coldsweat.data.codec.configuration.FuelData.FuelType;
import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public class ClientFuelTooltip implements ClientTooltipComponent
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
    public int getHeight(Font font)
    {   return type == FuelType.SOUL_LAMP ? 8 : 14;
    }

    @Override
    public int getWidth(Font font)
    {   return this.getGaugeWidth() + 4 + font.width(this.getText());
    }

    @Override
    public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor graphics)
    {
        if (type == FuelType.SOUL_LAMP)
        {
            Identifier texture = ClientSoulspringTooltip.TOOLTIP_LOCATION.get();
            graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0, 0, 30, 8, 30, 34);
            graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0, 16, (int) CSMath.blend(0f, 30f, fuel, 0, maxFuel), 8, 30, 34);
        }
        else AbstractHearthScreen.renderFuelGauge(cold ? HearthBlockEntity.FuelType.COLD : HearthBlockEntity.FuelType.HOT, graphics, x, y, fuel, maxFuel);
        graphics.text(font, this.getText(), x + this.getGaugeWidth() + 4, y + (this.getHeight(font) - font.lineHeight) / 2 + 1, ClientOnlyHelper.legacyTextColor(0xFFFFFF));
    }
}
