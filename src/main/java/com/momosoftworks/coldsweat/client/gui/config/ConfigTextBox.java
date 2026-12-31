package com.momosoftworks.coldsweat.client.gui.config;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Function;

/**
 * A text box that can be displayed in an {@link ExpandedTextScreen}
 */
public class ConfigTextBox extends EditBox
{
    public static final int MAX_LENGTH = 4096;

    private int textColor = DEFAULT_TEXT_COLOR;
    @Nullable
    private SuggestionList suggestions = null;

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

    @Nullable
    public SuggestionList getSuggestions()
    {   return suggestions;
    }

    /**
     * Shows a dropdown of suggestions while the text box is focused
     * @param provider Returns the suggestions for the current text. Each one replaces the whole text when picked
     */
    public void setSuggestions(Function<String, List<String>> provider)
    {   this.suggestions = new SuggestionList(this, provider);
    }

    @Override
    public void setFocused(boolean focused)
    {   super.setFocused(focused);
        if (suggestions != null) suggestions.show();
    }

    @Override
    public boolean keyPressed(KeyEvent event)
    {   return suggestions != null && suggestions.keyPressed(event.key()) || super.keyPressed(event);
    }
}
