package com.momosoftworks.coldsweat.client.gui.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Tooltips for widgets, which are part of Minecraft in 1.19.4+
 */
@Mod.EventBusSubscriber(Dist.CLIENT)
public class WidgetTooltip
{
    private static final int MAX_WIDTH = 170;
    private static final Map<AbstractWidget, Component> TOOLTIPS = new WeakHashMap<>();
    private static List<FormattedCharSequence> NEXT_TOOLTIP = List.of();

    /**
     * @param tooltip Null to remove the current tooltip
     */
    public static void set(AbstractWidget widget, @Nullable Component tooltip)
    {   if (tooltip == null) TOOLTIPS.remove(widget);
        else TOOLTIPS.put(widget, tooltip);
    }

    /**
     * Displays the tooltip at the mouse once the current screen is done rendering
     */
    public static void setForNextRenderPass(List<FormattedCharSequence> tooltip)
    {   NEXT_TOOLTIP = tooltip;
    }

    @SubscribeEvent
    public static void onScreenRendered(ScreenEvent.DrawScreenEvent.Post event)
    {
        Screen screen = event.getScreen();
        Font font = Minecraft.getInstance().font;
        List<FormattedCharSequence> tooltip = NEXT_TOOLTIP;
        NEXT_TOOLTIP = List.of();
        if (tooltip.isEmpty() && !TOOLTIPS.isEmpty())
        {
            tooltip = screen.children().stream()
                      .filter(child -> TOOLTIPS.containsKey(child) && ((AbstractWidget) child).visible && ((AbstractWidget) child).isHoveredOrFocused())
                      .findFirst().map(child -> font.split(TOOLTIPS.get(child), MAX_WIDTH)).orElse(List.of());
        }
        if (!tooltip.isEmpty())
        {   screen.renderTooltip(event.getPoseStack(), tooltip, event.getMouseX(), event.getMouseY(), font);
        }
    }
}
