package com.momosoftworks.coldsweat.client.gui.config;

import net.minecraft.client.gui.widget.button.Button;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import net.minecraft.util.text.ITextComponent;

public class ConfigButton extends Button
{
    public ConfigButton(int x, int y, int width, int height, ITextComponent title, Button.IPressable pressedAction)
    {   super(x, y, width, height, title, pressedAction);
    }

    public boolean setsCustomDifficulty() {
        return true;
    }

    @Override
    public void onPress()
    {
        if (setsCustomDifficulty())
        {   ConfigSettings.DIFFICULTY.set(ConfigSettings.Difficulty.CUSTOM);
        }
        super.onPress();
    }
}
