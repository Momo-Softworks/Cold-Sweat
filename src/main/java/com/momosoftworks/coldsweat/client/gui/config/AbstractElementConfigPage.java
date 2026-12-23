package com.momosoftworks.coldsweat.client.gui.config;

import net.minecraft.client.gui.GuiGraphicsExtractor;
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
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick)
    {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    public abstract void saveConfig();
}
