package com.momosoftworks.coldsweat.client.gui.config;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.resources.ResourceLocation;

/**
 * A bordered background for grouping the widgets of an element. Looks like an unselected tab.
 */
public class ConfigPanel extends AbstractWidget
{
    private static final ResourceLocation TEXTURE = new ResourceLocation("cold_sweat:textures/gui/screen/config_tabs.png");
    private static final int TEXTURE_WIDTH = 64;
    private static final int EDGE_WIDTH = 4;
    public static final int HEIGHT = 24;

    public ConfigPanel()
    {   this(HEIGHT);
    }

    public ConfigPanel(int height)
    {   super(0, 0, 0, height, CommonComponents.EMPTY);
        this.active = false;
    }

    public static void render(GuiGraphics graphics, int x, int y, int width, int height)
    {
        RenderSystem.enableBlend();
        graphics.blitNineSliced(TEXTURE, x, y, width, height, EDGE_WIDTH, EDGE_WIDTH, TEXTURE_WIDTH, HEIGHT, 0, 0);
        RenderSystem.disableBlend();
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {   render(graphics, this.getX(), this.getY(), this.width, this.height);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput narration) {}
}
