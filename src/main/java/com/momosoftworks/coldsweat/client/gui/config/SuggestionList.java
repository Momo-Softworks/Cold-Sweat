package com.momosoftworks.coldsweat.client.gui.config;

import com.mojang.blaze3d.platform.InputConstants;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;
import java.util.function.Function;

/**
 * A dropdown of suggestions for a {@link ConfigTextBox}, shown while it is focused.<br>
 * The screen must render this above its other widgets, and pass it mouse events first.
 */
public class SuggestionList
{
    private static final int MAX_ROWS = 8;
    private static final int ROW_HEIGHT = 12;
    private static final int PADDING = 2;
    private static final int SCROLLBAR_WIDTH = 2;

    private final ConfigTextBox textBox;
    private final Function<String, List<String>> provider;
    private final Font font = Minecraft.getInstance().font;

    private List<String> suggestions = List.of();
    private String lastText = null;
    private int textWidth = 0;
    private int selected = -1;
    private int scroll = 0;
    private boolean hidden = false;
    private int lastMouseX = 0;
    private int lastMouseY = 0;

    /**
     * @param provider Returns the suggestions for the current text. Each one replaces the whole text when picked
     */
    public SuggestionList(ConfigTextBox textBox, Function<String, List<String>> provider)
    {   this.textBox = textBox;
        this.provider = provider;
    }

    public Function<String, List<String>> getProvider()
    {   return provider;
    }

    /**
     * Opens the list again if it was closed
     */
    public void show()
    {   this.hidden = false;
    }

    public boolean isOpen()
    {
        if (!textBox.canConsumeInput()) return false;
        String text = textBox.getValue();
        if (!text.equals(lastText))
        {
            this.lastText = text;
            this.suggestions = provider.apply(text);
            // The text is already complete
            if (suggestions.contains(text)) this.suggestions = List.of();
            this.textWidth = suggestions.stream().mapToInt(font::width).max().orElse(0);
            // Nothing is selected at first, so pressing tab can still move to the next widget
            this.selected = text.isBlank() ? -1 : 0;
            this.scroll = 0;
            this.hidden = false;
        }
        return !hidden && !suggestions.isEmpty() && this.getRows() > 0;
    }

    private int getSpaceBelow()
    {   return Minecraft.getInstance().getWindow().getGuiScaledHeight() - (textBox.getY() + textBox.getHeight() + 1);
    }
    private int getSpaceAbove()
    {   return textBox.getY() - 1;
    }
    private boolean isBelow()
    {   return this.getSpaceBelow() >= Math.min(MAX_ROWS, suggestions.size()) * ROW_HEIGHT + PADDING * 2 || this.getSpaceBelow() >= this.getSpaceAbove();
    }
    private int getRows()
    {   int space = this.isBelow() ? this.getSpaceBelow() : this.getSpaceAbove();
        return Math.min((space - PADDING * 2) / ROW_HEIGHT, Math.min(MAX_ROWS, suggestions.size()));
    }
    private int getWidth()
    {   int screenWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        return Math.min(screenWidth - 4, Math.max(textBox.getWidth() + 2, textWidth + PADDING * 2 + SCROLLBAR_WIDTH + 6));
    }
    private int getHeight()
    {   return this.getRows() * ROW_HEIGHT + PADDING * 2;
    }
    private int getX()
    {   return Math.max(2, Math.min(textBox.getX() - 1, Minecraft.getInstance().getWindow().getGuiScaledWidth() - this.getWidth() - 2));
    }
    private int getY()
    {   return this.isBelow() ? textBox.getY() + textBox.getHeight() + 1 : textBox.getY() - 1 - this.getHeight();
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
    {   this.scroll = CSMath.clamp(row, 0, suggestions.size() - this.getRows());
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
        int rowWidth = width - PADDING * 2 - (suggestions.size() > rows ? SCROLLBAR_WIDTH + 1 : 0);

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
            graphics.drawString(font, font.plainSubstrByWidth(suggestions.get(index), rowWidth - 6), x + PADDING + 3, rowY + 2, index == selected ? 0xFFFFFF : 0xC0C0C0);
        }
        // Scrollbar
        if (suggestions.size() > rows)
        {
            int trackHeight = height - PADDING * 2;
            int barHeight = Math.max(6, trackHeight * rows / suggestions.size());
            int barX = x + width - PADDING - SCROLLBAR_WIDTH;
            int barY = y + PADDING + (trackHeight - barHeight) * scroll / (suggestions.size() - rows);
            graphics.fill(barX, barY, barX + SCROLLBAR_WIDTH, barY + barHeight, 0xFFA0A0A0);
        }
        graphics.pose().popPose();
    }

    public boolean mouseClicked(double mouseX, double mouseY)
    {
        if (!this.isMouseOver(mouseX, mouseY))
        {   // Clicking the text box opens the list again
            this.hidden = !textBox.isMouseOver(mouseX, mouseY);
            return false;
        }
        textBox.setValue(suggestions.get(this.getIndexAt(mouseY)));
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
                this.selected = selected < 0 && direction < 0 ? suggestions.size() - 1 : Math.floorMod(selected + direction, suggestions.size());
                // Keep the selected row in view
                this.setScroll(CSMath.clamp(scroll, selected - this.getRows() + 1, selected));
                return true;
            }
            case InputConstants.KEY_TAB, InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER ->
            {
                if (selected < 0 || Screen.hasShiftDown()) return false;
                textBox.setValue(suggestions.get(selected));
                return true;
            }
            case InputConstants.KEY_ESCAPE ->
            {   this.hidden = true;
                return true;
            }
        }
        return false;
    }
}
