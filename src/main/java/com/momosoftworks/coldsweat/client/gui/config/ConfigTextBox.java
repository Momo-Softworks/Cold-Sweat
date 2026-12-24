package com.momosoftworks.coldsweat.client.gui.config;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.util.text.ITextComponent;

import javax.annotation.Nullable;

public class ConfigTextBox extends TextFieldWidget
{
    public static final int DEFAULT_TEXT_COLOR = 0xE0E0E0;

    @Nullable
    private ITextComponent hint = null;

    public ConfigTextBox(FontRenderer font, int x, int y, int width, int height, ITextComponent message)
    {   super(font, x, y, width, height, message);
    }

    /**
     * @param hint Displayed while the text box is empty
     */
    public void setHint(@Nullable ITextComponent hint)
    {   this.hint = hint;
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
