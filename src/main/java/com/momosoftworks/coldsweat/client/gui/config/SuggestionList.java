package com.momosoftworks.coldsweat.client.gui.config;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/**
 * A dropdown of suggestions for a {@link ConfigTextBox}, shown while it is focused
 */
public class SuggestionList extends DropdownList
{
    private final ConfigTextBox textBox;
    private final Function<String, List<String>> provider;

    private String lastText = null;
    private boolean hidden = false;

    /**
     * @param provider Returns the suggestions for the current text. Each one replaces the whole text when picked
     */
    public SuggestionList(ConfigTextBox textBox, Function<String, List<String>> provider)
    {   super(textBox, 1);
        this.textBox = textBox;
        this.provider = provider;
    }

    public Function<String, List<String>> getProvider()
    {   return provider;
    }

    /**
     * Opens the list again if it was closed
     */
    public void show()
    {   this.hidden = false;
    }

    @Override
    public boolean isOpen()
    {
        if (!textBox.canConsumeInput()) return false;
        String text = textBox.getValue();
        if (!text.equals(lastText))
        {
            this.lastText = text;
            List<String> suggestions = provider.apply(text);
            // Nothing is shown if the text is already complete.
            // Nothing is selected at first, so pressing tab can still move to the next widget
            this.setOptions(suggestions.contains(text) ? Arrays.asList() : suggestions, text.trim().isEmpty() ? -1 : 0);
            this.hidden = false;
        }
        return !hidden && !options.isEmpty() && this.getRows() > 0;
    }

    @Override
    protected void close()
    {   this.hidden = true;
    }

    @Override
    protected void pick(int index)
    {   textBox.setValue(options.get(index));
    }

    // Clicking the text box opens the list again
    @Override
    public boolean mouseClicked(double mouseX, double mouseY)
    {
        if (textBox.isMouseOver(mouseX, mouseY)) this.show();
        return super.mouseClicked(mouseX, mouseY);
    }
}
