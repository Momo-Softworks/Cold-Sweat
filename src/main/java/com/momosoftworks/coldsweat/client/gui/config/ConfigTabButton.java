package com.momosoftworks.coldsweat.client.gui.config;

import com.mojang.blaze3d.systems.RenderSystem;
import com.momosoftworks.coldsweat.ColdSweat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.resources.ResourceLocation;

public class ConfigTabButton extends Button
{
    private static final WidgetSprites TAB_SPRITES = new WidgetSprites(ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "config/tab"),
                                                                       ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "config/tab_focus"));
    private static final ResourceLocation SELECTED_SPRITE = ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "config/tab_selected");
    private static final ResourceLocation UNDERLINE_SPRITE = ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "config/tab_underline");

    private static final int PADDING = 5;
    private static final int ICON_SIZE = 16;
    private static final int LABEL_X = PADDING + ICON_SIZE + 3;
    public static final int HEIGHT = 24;

    private final ConfigTab tab;
    private final boolean selected;
    private final boolean showLabel;

    public ConfigTabButton(int x, int y, ConfigTab tab, boolean selected, boolean showLabel, OnPress onPress)
    {
        super(x, y, getWidth(tab, showLabel), HEIGHT, tab.getName(), onPress, DEFAULT_NARRATION);
        this.tab = tab;
        this.selected = selected;
        this.showLabel = showLabel;
        if (!showLabel) // Show label as tooltip if hidden
        {   this.setTooltip(Tooltip.create(tab.getName()));
        }
    }

    public static int getWidth(ConfigTab tab, boolean showLabel)
    {   return showLabel ? LABEL_X + Minecraft.getInstance().font.width(tab.getName()) + PADDING + 2 : PADDING * 2 + ICON_SIZE;
    }

    public static void renderUnderline(GuiGraphics graphics, int left, int right, int y)
    {
        RenderSystem.enableBlend();
        graphics.blitSprite(UNDERLINE_SPRITE, left, y - 1, right - left, 1);
        RenderSystem.disableBlend();
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        Font font = Minecraft.getInstance().font;
        int left = this.getX();
        int top = this.getY();
        // Background
        RenderSystem.enableBlend();
        graphics.blitSprite(selected ? SELECTED_SPRITE : TAB_SPRITES.get(true, this.isHoveredOrFocused()), left, top, this.width, HEIGHT);
        RenderSystem.disableBlend();
        // Icon
        graphics.renderItem(tab.getIcon(), left + PADDING, top + 4);
        // Label
        if (showLabel)
        {   graphics.drawString(font, this.getMessage(), left + LABEL_X, top + 9, selected ? 0xFFFFFF : 0xC0C0C0, true);
        }
    }
}
