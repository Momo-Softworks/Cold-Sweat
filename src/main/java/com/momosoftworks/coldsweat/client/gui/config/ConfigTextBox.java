package com.momosoftworks.coldsweat.client.gui.config;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.util.text.ITextComponent;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Function;

public class ConfigTextBox extends TextFieldWidget
{
    public static final int DEFAULT_TEXT_COLOR = 0xE0E0E0;
    public static final int MAX_LENGTH = 4096;

    private int textColor = DEFAULT_TEXT_COLOR;
    @Nullable
    private ITextComponent hint = null;
    @Nullable
    private SuggestionList suggestions = null;

    public ConfigTextBox(FontRenderer font, int x, int y, int width, int height, ITextComponent message)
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

    /**
     * @param hint Displayed while the text box is empty
     */
    public void setHint(@Nullable ITextComponent hint)
    {   this.hint = hint;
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
    protected void setFocused(boolean focused)
    {   super.setFocused(focused);
        if (suggestions != null) suggestions.show();
    }

    // Called instead of setFocused() when tab is pressed
    @Override
    protected void onFocusedChanged(boolean focused)
    {   super.onFocusedChanged(focused);
        if (suggestions != null) suggestions.show();
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers)
    {   return suggestions != null && suggestions.keyPressed(key) || super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void renderButton(MatrixStack poseStack, int mouseX, int mouseY, float partialTick)
    {
        super.renderButton(poseStack, mouseX, mouseY, partialTick);
        if (hint != null && this.isVisible() && !this.isFocused() && this.getValue().isEmpty())
        {   new GuiGraphics(poseStack).drawString(Minecraft.getInstance().font, hint, this.x + 4, this.y + (this.height - 8) / 2, DEFAULT_TEXT_COLOR);
        }
    }
}
