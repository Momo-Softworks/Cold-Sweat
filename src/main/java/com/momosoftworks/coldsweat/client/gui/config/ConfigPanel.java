package com.momosoftworks.coldsweat.client.gui.config;

import net.minecraft.client.renderer.RenderPipelines;
import com.momosoftworks.coldsweat.ColdSweat;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.resources.Identifier;

/**
 * A bordered background for grouping the widgets of an element. Looks like an unselected tab.
 */
public class ConfigPanel extends AbstractWidget
{
    public static final int HEIGHT = 24;

    public ConfigPanel()
    {   this(HEIGHT);
    }

    public ConfigPanel(int height)
    {   super(0, 0, 0, height, CommonComponents.EMPTY);
        this.active = false;
    }

    public static void render(GuiGraphicsExtractor graphics, int x, int y, int width, int height)
    {   render(graphics, Background.PANEL, x, y, width, height);
    }

    public static void render(GuiGraphicsExtractor graphics, Background background, int x, int y, int width, int height)
    {   render(graphics, background, x, y, width, height, 1f);
    }

    public static void render(GuiGraphicsExtractor graphics, Background background, int x, int y, int width, int height, float alpha)
    {   graphics.blitSprite(RenderPipelines.GUI_TEXTURED, background.sprite, x, y, width, height, alpha);
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick)
    {   render(graphics, this.getX(), this.getY(), this.width, this.height);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput narration) {}

    public enum Background
    {
        PANEL("panel"),
        ENTRY("entry"),
        HOVERED_ENTRY("entry_focus"),
        SCROLLBAR("scrollbar"),
        SUGGESTIONS("suggestions"),
        SELECTED_SUGGESTION("suggestion_selected"),
        HOVERED_PANEL("panel_focus"),
        SELECTED_SLOT("slot_selected"),
        HOVERED_SLOT("slot_focus");

        private final Identifier sprite;

        Background(String sprite)
        {   this.sprite = Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "config/" + sprite);
        }
    }
}
