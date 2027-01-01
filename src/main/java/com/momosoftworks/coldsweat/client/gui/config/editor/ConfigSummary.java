package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.util.IReorderingProcessor;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.Style;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The most important properties of a config entry. Created with a {@link SummaryBuilder}
 */
public class ConfigSummary
{
    private final List<Property> properties;

    public ConfigSummary(List<Property> properties)
    {   this.properties = properties;
    }

    public List<Property> properties()
    {   return properties;
    }

    public static final int LINE_HEIGHT = 10;
    public static final int TEXT_COLOR = 0xA0A0A0;
    private static final int DISABLED_COLOR = 0x606060;
    private static final ITextComponent SEPARATOR = new StringTextComponent("  \u2022 ");
    private static final ITextComponent BULLET = new StringTextComponent("\u2022 ");

    /**
     * Splits the summary into lines. Properties are kept on one line if possible.
     */
    public Wrapped wrap(FontRenderer font, int maxWidth)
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
            List<IReorderingProcessor> lines = font.split(property.text(), maxWidth - textX);
            for (int i = 0; i < lines.size(); i++)
            {
                if (i > 0) line++;
                texts.add(new Text(textX, line, i == 0 ? property : null, lines.get(i)));
                x = textX + font.width(lines.get(i));
            }
        }
        return new Wrapped(texts, line + 1);
    }

    public static class Wrapped
    {
        private final List<Text> texts;
        private final int lines;

        public Wrapped(List<Text> texts, int lines)
        {   this.texts = texts;
            this.lines = lines;
        }

        public List<Text> texts()
        {   return texts;
        }
        public int lines()
        {   return lines;
        }

        public void render(GuiGraphics graphics, FontRenderer font, int x, int y, boolean disabled)
        {
            for (Text text : texts)
            {
                int textX = x + text.x();
                int textY = y + text.line() * LINE_HEIGHT;
                if (text.property() != null && text.property().icon() != null)
                {   text.property().icon().render(graphics, textX - text.property().iconWidth(), textY);
                }
                // Disabled entries are a single color
                IReorderingProcessor line = disabled ? sink -> text.text().accept((index, style, codePoint) -> sink.accept(index, Style.EMPTY, codePoint)) : text.text();
                graphics.drawString(font, line, textX, textY, disabled ? DISABLED_COLOR : TEXT_COLOR);
            }
        }
    }

    /**
     * @param label Shown before the icon, if there is one
     */
    public static class Property
    {
        private final ITextComponent label;
        private final ITextComponent text;
        private final int iconWidth;
        private final IconRenderer icon;

        public Property(@Nullable ITextComponent label, ITextComponent text, int iconWidth, @Nullable IconRenderer icon)
        {   this.label = label;
            this.text = text;
            this.iconWidth = iconWidth;
            this.icon = icon;
        }

        public ITextComponent label()
        {   return label;
        }
        public ITextComponent text()
        {   return text;
        }
        public int iconWidth()
        {   return iconWidth;
        }
        public IconRenderer icon()
        {   return icon;
        }

        public Property(ITextComponent text, int iconWidth, @Nullable IconRenderer icon)
        {   this(null, text, iconWidth, icon);
        }
    }

    // A piece of a wrapped summary. The property is only set if its icon is on this line.
    private static class Text
    {
        private final int x;
        private final int line;
        private final Property property;
        private final IReorderingProcessor text;

        Text(int x, int line, @Nullable Property property, IReorderingProcessor text)
        {   this.x = x;
            this.line = line;
            this.property = property;
            this.text = text;
        }

        public int x()
        {   return x;
        }
        public int line()
        {   return line;
        }
        public Property property()
        {   return property;
        }
        public IReorderingProcessor text()
        {   return text;
        }
    }

    @FunctionalInterface
    public interface IconRenderer
    {   void render(GuiGraphics graphics, int x, int y);
    }
}
