package com.momosoftworks.coldsweat.client.gui.tooltip;

import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Supplier;

public record Icon(ResourceLocation location, int width, int height, int u, int v, int texWidth, int texHeight)
{
    private static Icon INSULATION_NORMAL = new Icon(new ResourceLocation("cold_sweat:textures/gui/tooltip/insulation_bar.png"), 8, 8, 10, 8, 26, 16);
    private static Icon INSULATION_CONTRAST = new Icon(new ResourceLocation("cold_sweat:textures/gui/tooltip/insulation_bar_hc.png"), 8, 8, 10, 8, 26, 16);

    public static Supplier<Icon> INSULATION = () -> ConfigSettings.HIGH_CONTRAST.get() ? INSULATION_CONTRAST : INSULATION_NORMAL;

    public void render(GuiGraphics graphics, int x, int y, int z)
    {   graphics.blit(location, x, y, z, u, v, width, height, texWidth, texHeight);
    }
}
