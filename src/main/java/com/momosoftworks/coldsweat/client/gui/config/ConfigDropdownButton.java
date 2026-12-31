package com.momosoftworks.coldsweat.client.gui.config;

import com.mojang.blaze3d.platform.InputConstants;
import com.momosoftworks.coldsweat.ColdSweat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A button that opens a list of values to pick from
 */
public class ConfigDropdownButton<T> extends AbstractButton
{
    private static final WidgetSprites DOWN_ARROW_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "config/dropdown_arrow_down"),
                                                                              Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "config/dropdown_arrow_down_focus"));
    private static final WidgetSprites UP_ARROW_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "config/dropdown_arrow_up"),
                                                                            Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "config/dropdown_arrow_up_focus"));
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
    public void onPress(InputWithModifiers input)
    {
        this.open = !dropdown.isOpen();
        if (open) dropdown.setOptions(values.stream().map(nameGetter).toList(), values.indexOf(value));
    }

    @Override
    public boolean keyPressed(KeyEvent event)
    {
        // Tab moves to the next widget instead of picking a value
        if (event.key() == InputConstants.KEY_TAB) this.open = false;
        return dropdown.keyPressed(event.key()) || super.keyPressed(event);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick)
    {
        this.extractDefaultSprite(graphics);
        int arrowX = this.getX() + this.width - ARROW_MARGIN - ARROW_WIDTH;
        // Long text scrolls instead of overlapping the arrow
        int margin = (this.width + Minecraft.getInstance().font.width(this.getMessage())) / 2 > this.width - ARROW_MARGIN - ARROW_WIDTH - 2 ? ARROW_MARGIN + ARROW_WIDTH + 2 : 2;
        graphics.textRendererForWidget(this, GuiGraphicsExtractor.HoveredTextEffects.NONE)
                .acceptScrollingWithDefaultCenter(this.getMessage(), this.getX() + 2, this.getX() + this.width - margin, this.getY(), this.getY() + this.height);

        WidgetSprites sprites = dropdown.isOpen() ? UP_ARROW_SPRITES : DOWN_ARROW_SPRITES;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprites.get(true, this.isHoveredOrFocused()), arrowX, this.getY() + (this.height - ARROW_HEIGHT) / 2, ARROW_WIDTH, ARROW_HEIGHT);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput narration)
    {   this.defaultButtonNarrationText(narration);
    }

    private class ValueList extends DropdownList
    {
        ValueList()
        {   super(ConfigDropdownButton.this, 0);
        }

        @Override
        public boolean isOpen()
        {   return open && isFocused() && this.getRows() > 0;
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
