package com.momosoftworks.coldsweat.client.gui.config;

import com.momosoftworks.coldsweat.ColdSweat;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Draws the scrollbars of config screens
 */
public class ConfigScrollbar
{
    private static final WidgetSprites HANDLE_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "config/scrollbar_handle"),
                                                                          Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "config/scrollbar_handle_focus"));
    public static final int WIDTH = 8;

    /**
     * @return The height of the handle, adjusted so the middle of its texture repeats evenly
     */
    public static int getHandleHeight(int minHeight, int trackHeight, int contentHeight)
    {   return Math.max(minHeight, trackHeight * trackHeight / contentHeight) | 1;
    }

    public static boolean isMouseOverHandle(double mouseX, double mouseY, int x, int handleY, int handleHeight)
    {   return mouseX >= x && mouseX < x + WIDTH && mouseY >= handleY && mouseY < handleY + handleHeight;
    }

    /**
     * @return The distance from the top of the handle to the mouse, to be kept while dragging.<br>
     * If the handle wasn't clicked, its center moves to the mouse
     */
    public static double getGrabOffset(double mouseY, double handleY, int handleHeight)
    {   return mouseY >= handleY && mouseY < handleY + handleHeight ? mouseY - handleY : handleHeight / 2.0;
    }

    public static void render(GuiGraphicsExtractor graphics, int x, int y, int trackHeight, int handleY, int handleHeight, boolean highlighted)
    {
        ConfigPanel.render(graphics, ConfigPanel.Background.SCROLLBAR, x, y, WIDTH, trackHeight);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, HANDLE_SPRITES.get(true, highlighted), x, handleY, WIDTH, handleHeight);
    }
}
