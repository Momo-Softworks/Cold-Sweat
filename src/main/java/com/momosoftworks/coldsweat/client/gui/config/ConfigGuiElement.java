package com.momosoftworks.coldsweat.client.gui.config;

import com.momosoftworks.coldsweat.client.gui.config.AbstractConfigPage.Side;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import com.momosoftworks.coldsweat.util.math.Vec2i;

import java.util.List;
import java.util.function.IntConsumer;

public class ConfigGuiElement
{
    private final String id;
    private final Side side;
    private final int height;
    private final boolean enabled;
    private final List<AbstractWidget> widgets;
    private final List<Vec2i> offsets;
    private final List<Component> tooltip;
    private IntConsumer resizer = width -> {};

    // Widget positions are taken as offsets from the element's top-left corner
    public ConfigGuiElement(String id, Side side, int height, boolean enabled, List<AbstractWidget> widgets, List<Component> tooltip)
    {
        this.id = id;
        this.side = side;
        this.height = height;
        this.enabled = enabled;
        this.widgets = List.copyOf(widgets);
        this.offsets = widgets.stream().map(widget -> new Vec2i(widget.x, widget.y)).toList();
        this.tooltip = tooltip;
    }

    public String id()
    {   return id;
    }
    public Side side()
    {   return side;
    }
    public int height()
    {   return height;
    }
    public boolean enabled()
    {   return enabled;
    }
    public List<AbstractWidget> widgets()
    {   return widgets;
    }
    public List<Component> tooltip()
    {   return tooltip;
    }

    /**
     * Sets how the element's widgets adapt to the width of their column. This is called every frame.<br>
     * Widget positions are relative to the element's top-left corner at this point.
     */
    public ConfigGuiElement onResize(IntConsumer resizer)
    {   this.resizer = resizer;
        return this;
    }

    public void layout(int x, int y, int width)
    {
        for (int i = 0; i < widgets.size(); i++)
        {   widgets.get(i).x = offsets.get(i).x();
            widgets.get(i).y = offsets.get(i).y();
        }
        resizer.accept(width);
        for (AbstractWidget widget : widgets)
        {   widget.x = x + widget.x;
            widget.y = y + widget.y;
        }
    }

    public boolean isMouseOver(int mouseX, int mouseY)
    {
        if (widgets.isEmpty()) return false;
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
        for (AbstractWidget widget : widgets)
        {
            minX = Math.min(minX, widget.x);
            minY = Math.min(minY, widget.y);
            maxX = Math.max(maxX, widget.x + widget.getWidth());
            maxY = Math.max(maxY, widget.y + widget.getHeight());
        }
        return mouseX >= minX && mouseX < maxX && mouseY >= minY && mouseY < maxY;
    }

    @FunctionalInterface
    public interface Renderer
    {
        void render(GuiGraphics graphics, int x, int y, int width, int height, int mouseX, int mouseY, float partialTick);
    }
}
