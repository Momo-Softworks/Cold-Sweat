package com.momosoftworks.coldsweat.client.gui.util;

import javax.annotation.Nullable;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.widget.Widget;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.IReorderingProcessor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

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
    private static final Map<Widget, ITextComponent> TOOLTIPS = new WeakHashMap<>();
    private static List<IReorderingProcessor> NEXT_TOOLTIP = Arrays.asList();

    /**
     * @param tooltip Null to remove the current tooltip
     */
    public static void set(Widget widget, @Nullable ITextComponent tooltip)
    {   if (tooltip == null) TOOLTIPS.remove(widget);
        else TOOLTIPS.put(widget, tooltip);
    }

    /**
     * Displays the tooltip at the mouse once the current screen is done rendering
     */
    public static void setForNextRenderPass(List<IReorderingProcessor> tooltip)
    {   NEXT_TOOLTIP = tooltip;
    }

    @SubscribeEvent
    public static void onScreenRendered(GuiScreenEvent.DrawScreenEvent.Post event)
    {
        Screen screen = event.getGui();
        FontRenderer font = Minecraft.getInstance().font;
        List<IReorderingProcessor> tooltip = NEXT_TOOLTIP;
        NEXT_TOOLTIP = Arrays.asList();
        if (tooltip.isEmpty() && !TOOLTIPS.isEmpty())
        {
            tooltip = screen.children().stream()
                      .filter(child -> TOOLTIPS.containsKey(child) && ((Widget) child).visible && ((Widget) child).isHovered())
                      .findFirst().map(child -> font.split(TOOLTIPS.get(child), MAX_WIDTH)).orElse(Arrays.asList());
        }
        if (!tooltip.isEmpty())
        {   screen.renderToolTip(event.getMatrixStack(), tooltip, event.getMouseX(), event.getMouseY(), font);
        }
    }
}
