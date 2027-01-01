package com.momosoftworks.coldsweat.client.gui.config;

import com.mojang.blaze3d.systems.RenderSystem;
import com.momosoftworks.coldsweat.ColdSweat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.resources.ResourceLocation;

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

    public static void render(GuiGraphics graphics, int x, int y, int width, int height)
    {   render(graphics, Background.PANEL, x, y, width, height);
    }

    public static void render(GuiGraphics graphics, Background background, int x, int y, int width, int height)
    {
        RenderSystem.enableBlend();
        graphics.blitSprite(background.sprite, x, y, width, height);
        RenderSystem.disableBlend();
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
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

        private final ResourceLocation sprite;

        Background(String sprite)
        {   this.sprite = ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "config/" + sprite);
        }
    }
}
