package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.util.text.IFormattableTextComponent;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.TranslationTextComponent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Creates the summary of a config entry, which lists its most important properties.<br>
 * Values can be of any type. Empty {@link Optional}s are left out, and {@link ValueGetter}s with formulas are shown as "Varies".
 */
public class SummaryBuilder
{
    private final List<ConfigSummary.Property> properties = new ArrayList<>();
    // Creates the current property from the text of its value
    @Nullable
    private Function<IFormattableTextComponent, ConfigSummary.Property> current = null;
    // Whether the current property has a value yet
    private boolean hasValue = false;

    private SummaryBuilder() {}

    public static SummaryBuilder start()
    {   return new SummaryBuilder();
    }

    /**
     * Adds a property with a highlighted label
     * @param translationKey The translation for the label, which contains the value (i.e. "Slots: %s")
     */
    public SummaryBuilder property(String translationKey, Object value)
    {   return this.property(translationKey, () -> value, () -> true);
    }

    /**
     * @param condition Whether the value is used
     */
    public SummaryBuilder property(String translationKey, Supplier<?> value, BooleanSupplier condition)
    {
        return this.add(text -> new ConfigSummary.Property(new TranslationTextComponent(translationKey, text.withStyle(style -> style.withColor(TextFormatting.WHITE)))
                                                                    .withStyle(TextFormatting.GRAY), 0, null), value, condition);
    }

    /**
     * Adds a property whose label is the name of something, such as a temperature trait
     * @param condition Whether the value is used
     */
    public SummaryBuilder property(ITextComponent label, Supplier<?> value, BooleanSupplier condition)
    {
        return this.add(text -> new ConfigSummary.Property(new TranslationTextComponent("cold_sweat.config.entries.property", label, text.withStyle(style -> style.withColor(TextFormatting.WHITE)))
                                                                    .withStyle(TextFormatting.GRAY), 0, null), value, condition);
    }

    /**
     * Adds a value without a label
     */
    public SummaryBuilder value(Object value)
    {   return this.value(() -> value, () -> true);
    }

    /**
     * @param condition Whether the value is used
     */
    public SummaryBuilder value(Supplier<?> value, BooleanSupplier condition)
    {   return this.add(text -> new ConfigSummary.Property(text, 0, null), value, condition);
    }

    /**
     * Adds a value with an icon before it
     * @param iconWidth The width of the icon, including the space after it
     */
    public SummaryBuilder icon(int iconWidth, ConfigSummary.IconRenderer icon, Object value)
    {   return this.add(text -> new ConfigSummary.Property(text, iconWidth, icon), () -> value, () -> true);
    }

    /**
     * Adds a property with an icon between its label and highlighted value
     * @param iconWidth The width of the icon, including the space after it
     */
    public SummaryBuilder icon(ITextComponent label, int iconWidth, ConfigSummary.IconRenderer icon, Object value)
    {
        return this.add(text -> new ConfigSummary.Property(label.copy().withStyle(TextFormatting.GRAY), text.withStyle(style -> style.withColor(TextFormatting.WHITE)),
                                                           iconWidth, icon), () -> value, () -> true);
    }

    /**
     * Sets the value of the last property if it doesn't have one yet. The property keeps its label or icon.
     * @param value Only called if the property doesn't have a value
     */
    public SummaryBuilder orElse(Supplier<?> value)
    {   return this.orElse(value, () -> true);
    }

    /**
     * @param condition Whether the value is used. If not, the next {@code orElse()} is tried
     */
    public SummaryBuilder orElse(Supplier<?> value, BooleanSupplier condition)
    {
        if (current == null) throw new IllegalStateException("orElse() must come after a property");
        if (!hasValue && condition.getAsBoolean())
        {
            getText(value.get()).ifPresent(text ->
            {   properties.add(current.apply(text));
                this.hasValue = true;
            });
        }
        return this;
    }

    public ConfigSummary build()
    {   return new ConfigSummary(new ArrayList<>(properties));
    }

    private SummaryBuilder add(Function<IFormattableTextComponent, ConfigSummary.Property> property, Supplier<?> value, BooleanSupplier condition)
    {
        this.current = property;
        this.hasValue = false;
        return this.orElse(value, condition);
    }

    private static Optional<IFormattableTextComponent> getText(Object value)
    {
        if (value instanceof Optional) return ((Optional<?>) value).flatMap(SummaryBuilder::getText);
        if (value instanceof ValueGetter)
        {
            ValueGetter<?> getter = (ValueGetter<?>) value;
            return getter.isConstant() ? getText(getter.get(CSMath.mapOf())) : Optional.of(new TranslationTextComponent("cold_sweat.config.entries.varies"));
        }
        return Optional.of(value instanceof ITextComponent ? ((ITextComponent) value).copy()
                         : new StringTextComponent(value instanceof Number ? AbstractConfigEditorPage.formatNumber(((Number) value).doubleValue()) : String.valueOf(value)));
    }
}
