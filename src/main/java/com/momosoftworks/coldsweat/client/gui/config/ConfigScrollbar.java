package com.momosoftworks.coldsweat.client.gui.config;

import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws the scrollbars of config screens
 */
public class ConfigScrollbar
{
    private static final ResourceLocation TEXTURE = new ResourceLocation("cold_sweat:textures/gui/screen/config_gui.png");
    private static final int HANDLE_U = 246;
    private static final int HIGHLIGHTED_V = 9;
    private static final int TOP_HEIGHT = 3;
    private static final int MIDDLE_HEIGHT = 2;
    private static final int BOTTOM_HEIGHT = 4;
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

    public static void render(GuiGraphics graphics, int x, int y, int trackHeight, int handleY, int handleHeight, boolean highlighted)
    {
        ConfigPanel.render(graphics, ConfigPanel.Background.SCROLLBAR, x, y, WIDTH, trackHeight);
        int v = highlighted ? HIGHLIGHTED_V : 0;
        int bottomY = handleY + handleHeight - BOTTOM_HEIGHT;
        graphics.blit(TEXTURE, x, handleY, HANDLE_U, v, WIDTH, TOP_HEIGHT);
        for (int middleY = handleY + TOP_HEIGHT; middleY < bottomY; middleY += MIDDLE_HEIGHT)
        {   graphics.blit(TEXTURE, x, middleY, HANDLE_U, v + TOP_HEIGHT, WIDTH, Math.min(MIDDLE_HEIGHT, bottomY - middleY));
        }
        graphics.blit(TEXTURE, x, bottomY, HANDLE_U, v + TOP_HEIGHT + MIDDLE_HEIGHT, WIDTH, BOTTOM_HEIGHT);
    }
}
