package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The most important properties of a config entry. Created with a {@link SummaryBuilder}
 */
public record ConfigSummary(List<Property> properties)
{
    public static final int LINE_HEIGHT = 10;
    public static final int TEXT_COLOR = 0xA0A0A0;
    private static final int DISABLED_COLOR = 0x606060;
    private static final Component SEPARATOR = Component.literal("  \u2022 ");
    private static final Component BULLET = Component.literal("\u2022 ");

    /**
     * Splits the summary into lines. Properties are kept on one line if possible.
     */
    public Wrapped wrap(Font font, int maxWidth)
    {
        List<Text> texts = new ArrayList<>();
        int separatorWidth = font.width(SEPARATOR);
        int x = 0;
        int line = 0;
        for (Property property : properties)
        {
            int labelWidth = property.label() != null ? font.width(property.label()) : 0;
            if (x > 0 && x + separatorWidth + labelWidth + property.iconWidth() + font.width(property.text()) <= maxWidth)
            {   texts.add(new Text(x, line, null, SEPARATOR.getVisualOrderText()));
                x += separatorWidth;
            }
            else
            {   if (x > 0) line++;
                texts.add(new Text(0, line, null, BULLET.getVisualOrderText()));
                x = font.width(BULLET);
            }
            if (property.label() != null)
            {   texts.add(new Text(x, line, null, property.label().getVisualOrderText()));
                x += labelWidth;
            }
            int textX = x + property.iconWidth();
            List<FormattedCharSequence> lines = font.split(property.text(), maxWidth - textX);
            for (int i = 0; i < lines.size(); i++)
            {
                if (i > 0) line++;
                texts.add(new Text(textX, line, i == 0 ? property : null, lines.get(i)));
                x = textX + font.width(lines.get(i));
            }
        }
        return new Wrapped(texts, line + 1);
    }

    public record Wrapped(List<Text> texts, int lines)
    {
        public void render(GuiGraphicsExtractor graphics, Font font, int x, int y, boolean disabled)
        {
            for (Text text : texts)
            {
                int textX = x + text.x();
                int textY = y + text.line() * LINE_HEIGHT;
                if (text.property() != null && text.property().icon() != null)
                {   text.property().icon().render(graphics, textX - text.property().iconWidth(), textY);
                }
                // Disabled entries are a single color
                FormattedCharSequence line = disabled ? sink -> text.text().accept((index, style, codePoint) -> sink.accept(index, Style.EMPTY, codePoint)) : text.text();
                graphics.text(font, line, textX, textY, ClientOnlyHelper.legacyTextColor(disabled ? DISABLED_COLOR : TEXT_COLOR));
            }
        }
    }

    /**
     * @param label Shown before the icon, if there is one
     */
    public record Property(@Nullable Component label, Component text, int iconWidth, @Nullable IconRenderer icon)
    {
        public Property(Component text, int iconWidth, @Nullable IconRenderer icon)
        {   this(null, text, iconWidth, icon);
        }
    }

    // A piece of a wrapped summary. The property is only set if its icon is on this line.
    private record Text(int x, int line, @Nullable Property property, FormattedCharSequence text) {}

    @FunctionalInterface
    public interface IconRenderer
    {   void render(GuiGraphicsExtractor graphics, int x, int y);
    }
}
