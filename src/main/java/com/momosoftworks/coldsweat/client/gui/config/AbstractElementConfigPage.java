package com.momosoftworks.coldsweat.client.gui.config;

import com.mojang.blaze3d.vertex.PoseStack;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public abstract class AbstractElementConfigPage<C, E> extends AbstractConfigPage
{
    protected C config;
    protected E element;

    public AbstractElementConfigPage(Screen parentScreen, Component title)
    {   super(parentScreen, title);
    }

    @Override
    public void render(PoseStack poseStack, int mouseX, int mouseY, float partialTick)
    {
        GuiGraphics graphics = new GuiGraphics(poseStack);
        super.render(poseStack, mouseX, mouseY, partialTick);
    }

    public abstract void saveConfig();
}
