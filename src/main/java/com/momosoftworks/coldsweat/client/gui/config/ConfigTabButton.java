package com.momosoftworks.coldsweat.client.gui.config;

import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import net.minecraft.client.renderer.RenderPipelines;
import com.momosoftworks.coldsweat.ColdSweat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.resources.Identifier;

public class ConfigTabButton extends Button.Plain
{
    private static final WidgetSprites TAB_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "config/tab"),
                                                                       Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "config/tab_focus"));
    private static final Identifier SELECTED_SPRITE = Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "config/tab_selected");
    private static final Identifier UNDERLINE_SPRITE = Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "config/tab_underline");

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

    public static void renderUnderline(GuiGraphicsExtractor graphics, int left, int right, int y)
    {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, UNDERLINE_SPRITE, left, y - 1, right - left, 1);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick)
    {
        Font font = Minecraft.getInstance().font;
        int left = this.getX();
        int top = this.getY();
        // Background
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, selected ? SELECTED_SPRITE : TAB_SPRITES.get(true, this.isHoveredOrFocused()), left, top, this.width, HEIGHT);
        // Icon
        graphics.item(tab.getIcon(), left + PADDING, top + 4);
        // Label
        if (showLabel)
        {   graphics.text(font, this.getMessage(), left + LABEL_X, top + 9, ClientOnlyHelper.legacyTextColor(selected ? 0xFFFFFF : 0xC0C0C0), true);
        }
    }
}
