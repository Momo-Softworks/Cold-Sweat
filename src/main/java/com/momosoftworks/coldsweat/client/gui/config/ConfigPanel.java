package com.momosoftworks.coldsweat.client.gui.config;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.systems.RenderSystem;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.resources.ResourceLocation;

/**
 * A bordered background for grouping the widgets of an element. Looks like an unselected tab.
 */
public class ConfigPanel extends AbstractWidget
{
    private static final ResourceLocation TEXTURE = new ResourceLocation("cold_sweat:textures/gui/screen/config_panes.png");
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
    {   render(graphics, Background.PANEL, x, y, width, height);
    }

    public static void render(GuiGraphics graphics, Background background, int x, int y, int width, int height)
    {
        RenderSystem.enableBlend();
        graphics.blitNineSliced(TEXTURE, x, y, width, height, EDGE_WIDTH, EDGE_WIDTH, TEXTURE_WIDTH, HEIGHT, background.u, background.v);
        RenderSystem.disableBlend();
    }

    @Override
    public void renderButton(PoseStack poseStack, int mouseX, int mouseY, float partialTick)
    {
        GuiGraphics graphics = new GuiGraphics(poseStack);
        render(graphics, this.x, this.y, this.width, this.height);
    }

    @Override
    public void updateNarration(NarrationElementOutput narration) {}

    public enum Background
    {
        PANEL(0, 0),
        ENTRY(64, 0),
        HOVERED_ENTRY(64, 24),
        SCROLLBAR(64, 48),
        SUGGESTIONS(128, 0),
        SELECTED_SUGGESTION(128, 24),
        HOVERED_PANEL(128, 48),
        SELECTED_SLOT(192, 0),
        HOVERED_SLOT(192, 24);

        private final int u;
        private final int v;

        Background(int u, int v)
        {   this.u = u;
            this.v = v;
        }
    }
}
