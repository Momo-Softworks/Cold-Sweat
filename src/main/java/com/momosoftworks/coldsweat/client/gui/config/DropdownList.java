package com.momosoftworks.coldsweat.client.gui.config;

import com.mojang.blaze3d.platform.InputConstants;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

/**
 * A list of options that is shown below a widget, or above it if there isn't enough room.<br>
 * The screen must render this above its other widgets, and pass it mouse events first.
 */
public abstract class DropdownList
{
    private static final int MAX_ROWS = 8;
    private static final int ROW_HEIGHT = 12;
    private static final int PADDING = 2;
    private static final int SCROLLBAR_WIDTH = 2;

    private final AbstractWidget anchor;
    // The size of the border that is drawn outside of the widget
    private final int border;
    private final Font font = Minecraft.getInstance().font;

    protected List<String> options = List.of();
    private int textWidth = 0;
    private int selected = -1;
    private int scroll = 0;
    private int lastMouseX = 0;
    private int lastMouseY = 0;

    protected DropdownList(AbstractWidget anchor, int border)
    {   this.anchor = anchor;
        this.border = border;
    }

    public abstract boolean isOpen();

    protected abstract void close();

    protected abstract void pick(int index);

    /**
     * @param selected The option that is highlighted at first, or -1 for none
     */
    protected void setOptions(List<String> options, int selected)
    {
        this.options = options;
        this.textWidth = options.stream().mapToInt(font::width).max().orElse(0);
        this.selected = selected;
        this.scroll = Math.max(0, selected - this.getRows() + 1);
    }

    private int getSpaceBelow()
    {   return Minecraft.getInstance().getWindow().getGuiScaledHeight() - (anchor.getY() + anchor.getHeight() + border);
    }
    private int getSpaceAbove()
    {   return anchor.getY() - border;
    }
    private boolean isBelow()
    {   return this.getSpaceBelow() >= Math.min(MAX_ROWS, options.size()) * ROW_HEIGHT + PADDING * 2 || this.getSpaceBelow() >= this.getSpaceAbove();
    }
    protected int getRows()
    {   int space = this.isBelow() ? this.getSpaceBelow() : this.getSpaceAbove();
        return Math.min((space - PADDING * 2) / ROW_HEIGHT, Math.min(MAX_ROWS, options.size()));
    }
    private int getWidth()
    {   int screenWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        return Math.min(screenWidth - 4, Math.max(anchor.getWidth() + border * 2, textWidth + PADDING * 2 + SCROLLBAR_WIDTH + 6));
    }
    private int getHeight()
    {   return this.getRows() * ROW_HEIGHT + PADDING * 2;
    }
    private int getX()
    {   return Math.max(2, Math.min(anchor.getX() - border, Minecraft.getInstance().getWindow().getGuiScaledWidth() - this.getWidth() - 2));
    }
    private int getY()
    {   return this.isBelow() ? anchor.getY() + anchor.getHeight() + border : anchor.getY() - border - this.getHeight();
    }

    public boolean isMouseOver(double mouseX, double mouseY)
    {
        return this.isOpen() && mouseX >= this.getX() && mouseX < this.getX() + this.getWidth()
                             && mouseY >= this.getY() && mouseY < this.getY() + this.getHeight();
    }

    private int getIndexAt(double mouseY)
    {   return scroll + CSMath.clamp((int) (mouseY - this.getY() - PADDING) / ROW_HEIGHT, 0, this.getRows() - 1);
    }

    private void setScroll(int row)
    {   this.scroll = CSMath.clamp(row, 0, options.size() - this.getRows());
    }

    public void render(GuiGraphics graphics, int mouseX, int mouseY)
    {
        if (!this.isOpen()) return;
        // The window may have been resized
        this.setScroll(scroll);
        // Resting the mouse on the list doesn't interfere with the arrow keys
        if ((mouseX != lastMouseX || mouseY != lastMouseY) && this.isMouseOver(mouseX, mouseY))
        {   this.selected = this.getIndexAt(mouseY);
        }
        this.lastMouseX = mouseX;
        this.lastMouseY = mouseY;

        int x = this.getX();
        int y = this.getY();
        int width = this.getWidth();
        int height = this.getHeight();
        int rows = this.getRows();
        int rowWidth = width - PADDING * 2 - (options.size() > rows ? SCROLLBAR_WIDTH + 1 : 0);

        graphics.pose().pushPose();
        // Items are drawn in front of other widgets
        graphics.pose().translate(0, 0, 300);
        ConfigPanel.render(graphics, ConfigPanel.Background.SUGGESTIONS, x, y, width, height);
        for (int i = 0; i < rows; i++)
        {
            int index = scroll + i;
            int rowY = y + PADDING + i * ROW_HEIGHT;
            if (index == selected)
            {   ConfigPanel.render(graphics, ConfigPanel.Background.SELECTED_SUGGESTION, x + PADDING, rowY, rowWidth, ROW_HEIGHT);
            }
            graphics.drawString(font, font.plainSubstrByWidth(options.get(index), rowWidth - 6), x + PADDING + 3, rowY + 2, index == selected ? 0xFFFFFF : 0xC0C0C0);
        }
        // Scrollbar
        if (options.size() > rows)
        {
            int trackHeight = height - PADDING * 2;
            int barHeight = Math.max(6, trackHeight * rows / options.size());
            int barX = x + width - PADDING - SCROLLBAR_WIDTH;
            int barY = y + PADDING + (trackHeight - barHeight) * scroll / (options.size() - rows);
            graphics.fill(barX, barY, barX + SCROLLBAR_WIDTH, barY + barHeight, 0xFFA0A0A0);
        }
        graphics.pose().popPose();
    }

    public boolean mouseClicked(double mouseX, double mouseY)
    {
        if (!this.isMouseOver(mouseX, mouseY))
        {   if (!anchor.isMouseOver(mouseX, mouseY)) this.close();
            return false;
        }
        this.pick(this.getIndexAt(mouseY));
        return true;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY)
    {
        if (!this.isMouseOver(mouseX, mouseY)) return false;
        this.setScroll(scroll - (int) Math.signum(deltaY));
        this.selected = this.getIndexAt(mouseY);
        return true;
    }

    public boolean keyPressed(int key)
    {
        if (!this.isOpen()) return false;
        switch (key)
        {
            case InputConstants.KEY_UP, InputConstants.KEY_DOWN ->
            {
                int direction = key == InputConstants.KEY_DOWN ? 1 : -1;
                this.selected = selected < 0 && direction < 0 ? options.size() - 1 : Math.floorMod(selected + direction, options.size());
                // Keep the selected row in view
                this.setScroll(CSMath.clamp(scroll, selected - this.getRows() + 1, selected));
                return true;
            }
            case InputConstants.KEY_TAB, InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER ->
            {
                if (selected < 0 || Screen.hasShiftDown()) return false;
                this.pick(selected);
                return true;
            }
            case InputConstants.KEY_ESCAPE ->
            {   this.close();
                return true;
            }
        }
        return false;
    }
}
