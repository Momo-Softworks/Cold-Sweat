package com.momosoftworks.coldsweat.client.gui.config;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A button that opens a list of values to pick from
 */
public class ConfigDropdownButton<T> extends AbstractButton
{
    private static final int ARROW_U = 246;
    private static final int ARROW_V = 18;
    private static final int ARROW_WIDTH = 10;
    private static final int ARROW_HEIGHT = 6;
    private static final int ARROW_MARGIN = 7;

    private final Component label;
    private final List<T> values;
    private final Function<T, String> nameGetter;
    private final Consumer<T> onPicked;
    private final DropdownList dropdown = new ValueList();
    private T value;
    private boolean open = false;

    public ConfigDropdownButton(int width, int height, Component label, List<T> values, T value, Function<T, String> nameGetter, Consumer<T> onPicked)
    {
        super(0, 0, width, height, label);
        this.label = label;
        this.values = values;
        this.nameGetter = nameGetter;
        this.onPicked = onPicked;
        this.setValue(value);
    }

    private void setValue(T value)
    {   this.value = value;
        this.setMessage(label.copy().append(": " + nameGetter.apply(value)));
    }

    public DropdownList getDropdown()
    {   return dropdown;
    }

    @Override
    public void onPress()
    {
        this.open = !dropdown.isOpen();
        if (open) dropdown.setOptions(values.stream().map(nameGetter).toList(), values.indexOf(value));
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers)
    {
        // Tab moves to the next widget instead of picking a value
        if (key == InputConstants.KEY_TAB) this.open = false;
        return dropdown.keyPressed(key) || super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void renderButton(PoseStack poseStack, int mouseX, int mouseY, float partialTick)
    {
        GuiGraphics graphics = new GuiGraphics(poseStack);
        Font font = Minecraft.getInstance().font;
        int backgroundV = 46 + this.getYImage(this.isHoveredOrFocused()) * 20;
        graphics.blit(WIDGETS_LOCATION, this.x, this.y, 0, backgroundV, this.width / 2, this.height);
        graphics.blit(WIDGETS_LOCATION, this.x + this.width / 2, this.y, 200 - this.width / 2, backgroundV, this.width / 2, this.height);

        int arrowX = this.x + this.width - ARROW_MARGIN - ARROW_WIDTH;
        // Long text scrolls instead of overlapping the arrow
        int margin = (this.width + font.width(this.getMessage())) / 2 > this.width - ARROW_MARGIN - ARROW_WIDTH - 2 ? ARROW_MARGIN + ARROW_WIDTH + 2 : 2;
        graphics.drawScrollingString(font, this.getMessage(), this.x + 2, this.y, this.x + this.width - margin, this.y + this.height, this.getFGColor());

        // The up arrow is below the down arrow, and each has a highlighted version
        int v = ARROW_V + (dropdown.isOpen() ? ARROW_HEIGHT * 2 : 0) + (this.isHoveredOrFocused() ? ARROW_HEIGHT : 0);
        graphics.blit(AbstractConfigPage.TEXTURE, arrowX, this.y + (this.height - ARROW_HEIGHT) / 2, ARROW_U, v, ARROW_WIDTH, ARROW_HEIGHT);
    }

    @Override
    public void updateNarration(NarrationElementOutput narration)
    {   this.defaultButtonNarrationText(narration);
    }

    private class ValueList extends DropdownList
    {
        ValueList()
        {   super(ConfigDropdownButton.this, 0);
        }

        @Override
        public boolean isOpen()
        {   return open && this.getRows() > 0;
        }

        @Override
        protected void close()
        {   open = false;
        }

        @Override
        protected void pick(int index)
        {
            T picked = values.get(index);
            this.close();
            setValue(picked);
            onPicked.accept(picked);
            playDownSound(Minecraft.getInstance().getSoundManager());
        }
    }
}
