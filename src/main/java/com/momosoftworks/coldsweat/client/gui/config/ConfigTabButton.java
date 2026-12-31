package com.momosoftworks.coldsweat.client.gui.config;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.gui.widget.button.Button;
import com.momosoftworks.coldsweat.client.gui.util.WidgetTooltip;
import net.minecraft.util.ResourceLocation;

public class ConfigTabButton extends Button
{
    private static final ResourceLocation TEXTURE = new ResourceLocation("cold_sweat:textures/gui/screen/config_panes.png");
    private static final int TEXTURE_WIDTH = 64;
    private static final int EDGE_WIDTH = 4;

    private static final int PADDING = 5;
    private static final int ICON_SIZE = 16;
    private static final int LABEL_X = PADDING + ICON_SIZE + 3;
    public static final int HEIGHT = 24;

    private final ConfigTab tab;
    private final boolean selected;
    private final boolean showLabel;

    public ConfigTabButton(int x, int y, ConfigTab tab, boolean selected, boolean showLabel, Button.IPressable onPress)
    {
        super(x, y, getWidth(tab, showLabel), HEIGHT, tab.getName(), onPress);
        this.tab = tab;
        this.selected = selected;
        this.showLabel = showLabel;
        if (!showLabel) // Show label as tooltip if hidden
        {   WidgetTooltip.set(this, tab.getName());
        }
    }

    public static int getWidth(ConfigTab tab, boolean showLabel)
    {   return showLabel ? LABEL_X + Minecraft.getInstance().font.width(tab.getName()) + PADDING + 2 : PADDING * 2 + ICON_SIZE;
    }

    public static void renderUnderline(GuiGraphics graphics, int left, int right, int y)
    {
        RenderSystem.enableBlend();
        graphics.blitRepeating(TEXTURE, left, y - 1, right - left, 1, 0, HEIGHT * 3, TEXTURE_WIDTH, 1);
        RenderSystem.disableBlend();
    }

    @Override
    public void renderButton(MatrixStack poseStack, int mouseX, int mouseY, float partialTick)
    {
        GuiGraphics graphics = new GuiGraphics(poseStack);
        FontRenderer font = Minecraft.getInstance().font;
        int left = this.x;
        int top = this.y;
        int textureY = HEIGHT * (selected ? 2 : this.isHovered() ? 1 : 0);
        // Background
        RenderSystem.enableBlend();
        // Leave out the texture's bottom border
        graphics.blitNineSliced(TEXTURE, left, top, this.width, HEIGHT, EDGE_WIDTH, EDGE_WIDTH, TEXTURE_WIDTH, HEIGHT - EDGE_WIDTH, 0, textureY);
        RenderSystem.disableBlend();
        // Icon
        graphics.renderItem(tab.getIcon(), left + PADDING, top + 4);
        // Label
        if (showLabel)
        {   graphics.drawString(font, this.getMessage(), left + LABEL_X, top + 9, selected ? 0xFFFFFF : 0xC0C0C0, true);
        }
    }
}
