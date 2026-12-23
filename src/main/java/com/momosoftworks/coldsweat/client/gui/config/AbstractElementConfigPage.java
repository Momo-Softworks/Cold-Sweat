package com.momosoftworks.coldsweat.client.gui.config;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.ITextComponent;

public abstract class AbstractElementConfigPage<C, E> extends AbstractConfigPage
{
    protected C config;
    protected E element;

    public AbstractElementConfigPage(Screen parentScreen, ITextComponent title)
    {   super(parentScreen, title);
    }

    @Override
    public void render(MatrixStack poseStack, int mouseX, int mouseY, float partialTick)
    {
        GuiGraphics graphics = new GuiGraphics(poseStack);
        super.render(poseStack, mouseX, mouseY, partialTick);
    }

    public abstract void saveConfig();
}
