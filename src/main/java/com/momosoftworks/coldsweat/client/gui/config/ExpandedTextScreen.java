package com.momosoftworks.coldsweat.client.gui.config;

import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;

/**
 * An overlay with a wide version of a text box, for editing long text. Changes are applied to the original as they are typed.<br>
 * Must be opened with {@link Gui#pushScreenLayer}, so the screen below is still displayed.
 */
public class ExpandedTextScreen extends Screen
{
    private static final int MAX_WIDTH = 600;
    private static final int MARGIN = 10;

    private final ConfigTextBox source;
    private ConfigTextBox textBox = null;
    private boolean resized = false;

    public ExpandedTextScreen(ConfigTextBox source)
    {   super(source.getMessage());
        this.source = source;
    }

    @Override
    protected void init()
    {
        // The original text box is replaced when the window is resized
        this.resized = this.textBox != null;

        int panelWidth = this.getPanelWidth();
        int left = (this.width - panelWidth) / 2;
        this.textBox = new ConfigTextBox(font, left + 3, source.getY(), panelWidth - 27, source.getHeight(), title);
        this.textBox.setHint(title.copy().withStyle(ChatFormatting.DARK_GRAY));
        this.textBox.setValue(source.getValue());
        this.textBox.setTextColor(source.getTextColor());
        this.textBox.setResponder(text ->
        {   source.setValue(text);
            this.textBox.setTextColor(source.getTextColor());
        });
        if (source.getSuggestions() != null)
        {   this.textBox.setSuggestions(source.getSuggestions().getProvider());
        }
        this.addRenderableWidget(textBox);
        this.addRenderableWidget(new ImageButton(left + panelWidth - 22, source.getY() - 1, 20, 20, AbstractConfigPage.ENABLE_SPRITES,
                                                 button -> this.onClose(), CommonComponents.GUI_DONE));
        this.setInitialFocus(textBox);
    }

    private int getPanelWidth()
    {   return Math.min(this.width - MARGIN * 2, MAX_WIDTH);
    }

    @Override
    public void tick()
    {
        if (resized) this.onClose();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics)
    {
        graphics.fill(0, 0, this.width, this.height, 0x80000000);
        ConfigPanel.render(graphics, (this.width - this.getPanelWidth()) / 2, source.getY() - 3, this.getPanelWidth(), ConfigPanel.HEIGHT);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics)
    {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        SuggestionList suggestions = this.textBox.getSuggestions();
        boolean mouseOverSuggestions = suggestions != null && suggestions.isMouseOver(mouseX, mouseY);
        if (mouseOverSuggestions) graphics.extractWithoutMouse(() -> super.extractRenderState(graphics));
        else super.extractRenderState(graphics);
        if (suggestions != null) suggestions.render(graphics, mouseX, mouseY);
    }

    @Override
    public boolean keyPressed(KeyEvent event)
    {
        // Pick a suggestion before closing
        if (this.textBox.getSuggestions() != null && this.textBox.getSuggestions().keyPressed(event.key())) return true;
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)
        {   this.onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick)
    {
        if (this.textBox.getSuggestions() != null && this.textBox.getSuggestions().mouseClicked(event.x(), event.y())) return true;
        if (super.mouseClicked(event, doubleClick)) return true;
        this.onClose();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY)
    {   return this.textBox.getSuggestions() != null && this.textBox.getSuggestions().mouseScrolled(mouseX, mouseY, deltaX, deltaY) || super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
    }

    @Override
    public void onClose()
    {   source.moveCursorToStart(false);
        super.onClose();
    }
}
