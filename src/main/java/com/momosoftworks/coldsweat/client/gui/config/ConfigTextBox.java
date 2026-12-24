package com.momosoftworks.coldsweat.client.gui.config;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/**
 * A text box that can be displayed in an {@link ExpandedTextScreen}
 */
public class ConfigTextBox extends EditBox
{
    public static final int MAX_LENGTH = 4096;

    private int textColor = DEFAULT_TEXT_COLOR;

    public ConfigTextBox(Font font, int x, int y, int width, int height, Component message)
    {   super(font, x, y, width, height, message);
        this.setMaxLength(MAX_LENGTH);
    }

    public int getTextColor()
    {   return textColor;
    }

    @Override
    public void setTextColor(int color)
    {   super.setTextColor(color);
        this.textColor = color;
    }
}
