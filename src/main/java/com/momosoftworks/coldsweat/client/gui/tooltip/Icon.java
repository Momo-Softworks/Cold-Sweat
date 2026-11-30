package com.momosoftworks.coldsweat.client.gui.tooltip;

import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import net.minecraft.util.ResourceLocation;

import java.util.function.Supplier;

public final class Icon
{
    private final ResourceLocation location;
    private final int width;
    private final int height;
    private final int u;
    private final int v;
    private final int texWidth;
    private final int texHeight;

    public Icon(ResourceLocation location, int width, int height, int u, int v, int texWidth, int texHeight)
    {
        this.location = location;
        this.width = width;
        this.height = height;
        this.u = u;
        this.v = v;
        this.texWidth = texWidth;
        this.texHeight = texHeight;
    }

    public ResourceLocation location()
    {   return location;
    }
    public int width()
    {   return width;
    }
    public int height()
    {   return height;
    }
    public int u()
    {   return u;
    }
    public int v()
    {   return v;
    }
    public int texWidth()
    {   return texWidth;
    }
    public int texHeight()
    {   return texHeight;
    }

    private static Icon INSULATION_NORMAL = new Icon(new ResourceLocation("cold_sweat:textures/gui/tooltip/insulation_bar.png"), 8, 8, 10, 8, 26, 16);
    private static Icon INSULATION_CONTRAST = new Icon(new ResourceLocation("cold_sweat:textures/gui/tooltip/insulation_bar_hc.png"), 8, 8, 10, 8, 26, 16);

    public static Supplier<Icon> INSULATION = () -> ConfigSettings.HIGH_CONTRAST.get() ? INSULATION_CONTRAST : INSULATION_NORMAL;

    public void render(GuiGraphics graphics, int x, int y, int z)
    {   graphics.blit(location, x, y, z, u, v, width, height, texWidth, texHeight);
    }
}
