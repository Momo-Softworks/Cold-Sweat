package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.mojang.datafixers.util.Pair;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.gui.config.ConfigLabel;
import com.momosoftworks.coldsweat.client.gui.config.ConfigTextBox;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.codec.configuration.BiomeTempData;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.util.serialization.OptionalHolder;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import com.momosoftworks.coldsweat.util.world.WorldHelper;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.widget.Widget;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.world.biome.Biome;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

public class BiomeTempEditorPage extends AbstractConfigEditorPage<BiomeTempData, Biome>
{
    private final BiomeTempData original;
    private Optional<Double> min;
    private Optional<Double> max;
    private Temperature.Units units;
    private Optional<Double> waterTemp;
    private Optional<Double> freezingPoint;
    private boolean isOffset;
    private boolean disabled;

    // The entry as it is currently used, if it is
    @Nullable
    private final BiomeTempData loaded;
    // New entries use the biome's existing temperatures until they're edited
    private boolean canAutofill;
    private boolean autofilling = false;

    public BiomeTempEditorPage(AbstractConfigListPage<BiomeTempData, Biome> parentPage, @Nullable ConfigEntry<BiomeTempData> entry, @Nullable BiomeTempData data)
    {
        super(parentPage, new TranslationTextComponent("cold_sweat.config.biome_temp.title"), entry, true);
        this.original = data != null ? data
                      : new BiomeTempData(new NegatableList<>(), Optional.empty(), Optional.empty(), ConfigSettings.UNITS.get(), Optional.empty(), Optional.empty(), false, false, new NegatableList<>());
        this.loaded = entry != null ? entry.loaded().orElse(null) : null;
        this.canAutofill = data == null;
        this.min = original.min();
        this.max = original.max();
        this.units = original.units();
        this.waterTemp = original.waterTemp();
        this.freezingPoint = original.freezingPoint();
        this.isOffset = original.isOffset();
        this.disabled = original.isDisabled();
    }

    @Override
    protected String getElementName()
    {   return "biome";
    }

    @Override
    protected boolean usesFirstMatch()
    {   return true;
    }

    // Offsets are applied separately from temperatures, and each value comes from the first config that has it
    @Override
    protected boolean canOverride(BiomeTempData other)
    {
        if (other.isOffset() != isOffset) return false;
        return other.isDisabled()
            || (disabled || min.isPresent()) && other.min().isPresent()
            || !disabled && waterTemp.isPresent() && other.waterTemp().isPresent()
            || !disabled && freezingPoint.isPresent() && other.freezingPoint().isPresent();
    }

    @Override
    protected void updatePreview()
    {
        super.updatePreview();
        if (canAutofill)
        {
            this.autofill();
            // The new temperatures may be overridden by other entries
            super.updatePreview();
        }
        this.updateHints();
    }

    private void autofill()
    {
        List<String> low = this.getDefaults(biome -> this.format(this.getDefaultTemps(biome).getFirst()));
        List<String> high = this.getDefaults(biome -> this.format(this.getDefaultTemps(biome).getSecond()));
        // Biomes with different temperatures can't be represented by one entry
        boolean hasTemps = !isOffset && low.size() == 1 && high.size() == 1;
        this.min = hasTemps ? Optional.of(parseNumber(low.get(0))) : Optional.empty();
        this.max = hasTemps ? Optional.of(parseNumber(high.get(0))) : Optional.empty();

        this.autofilling = true;
        this.setText("min_temp", min);
        this.setText("max_temp", max);
        this.autofilling = false;
    }

    private void setText(String id, Optional<Double> value)
    {
        if (this.getElement(id) == null) return;
        TextFieldWidget textBox = (TextFieldWidget) this.getWidgetBatch(id).get(0);
        textBox.setValue(value.map(AbstractConfigEditorPage::formatNumber).orElse(""));
        textBox.moveCursorToStart();
    }

    // Blank text boxes show the value that will be used instead
    private void updateHints()
    {
        this.setHint("min_temp", biome -> this.format(this.getDefaultTemps(biome).getFirst()));
        this.setHint("max_temp", biome -> this.format(this.getDefaultTemps(biome).getSecond()));
        this.setHint("water_temp", this::getDefaultWaterTemp);
        this.setHint("freezing_point", this::getDefaultFreezingPoint);
    }

    private void setHint(String id, Function<Biome, String> getter)
    {
        if (this.getElement(id) == null) return;
        List<String> values = this.getDefaults(getter);
        ITextComponent hint = values.isEmpty() ? StringTextComponent.EMPTY
                            : values.size() == 1 ? new StringTextComponent(values.get(0))
                            : new TranslationTextComponent("cold_sweat.config.biome_temp.varies");
        ((ConfigTextBox) this.getWidgetBatch(id).get(0)).setHint(hint.copy().withStyle(TextFormatting.DARK_GRAY));
    }

    /**
     * @return The different values that the selected biomes have
     */
    private List<String> getDefaults(Function<Biome, String> getter)
    {
        return previewElements.stream().map(getter).distinct().collect(Collectors.toList());
    }

    /**
     * @return The value from the biome's other configs
     */
    private <V> Optional<V> getFromOthers(Biome biome, boolean offset, Function<BiomeTempData, Optional<V>> getter)
    {
        Collection<BiomeTempData> configs = (offset ? ConfigSettings.BIOME_OFFSETS : ConfigSettings.BIOME_TEMPS).get(RegistryHelper.getDynamicRegistries()).get(biome);
        return BiomeTempData.getFirst(configs.stream().filter(config -> config != loaded).collect(Collectors.toList()), getter);
    }

    private Pair<Double, Double> getDefaultTemps(Biome biome)
    {
        return this.getFromOthers(biome, isOffset, BiomeTempData::getTemps)
                   .orElseGet(() -> isOffset ? Pair.of(0d, 0d) : WorldHelper.getDefaultTemperatureRange(biome));
    }

    // The temperatures that the water temperature and freezing point are calculated from
    private Pair<Double, Double> getCurrentTemps(Biome biome)
    {
        Pair<Double, Double> temps = min.isPresent() && max.isPresent()
                                     ? Pair.of(Temperature.convert(min.get(), units, Temperature.Units.MC, true), Temperature.convert(max.get(), units, Temperature.Units.MC, true))
                                     : this.getDefaultTemps(biome);
        return CSMath.addPairs(temps, this.getFromOthers(biome, true, BiomeTempData::getTemps).orElse(Pair.of(0d, 0d)));
    }

    private String getDefaultWaterTemp(Biome biome)
    {
        return this.format(this.getFromOthers(biome, isOffset, BiomeTempData::getWaterTemp)
                               .orElseGet(() -> isOffset ? 0d : WorldHelper.getDefaultWaterTemp(CSMath.averagePair(this.getCurrentTemps(biome)))));
    }

    private String getDefaultFreezingPoint(Biome biome)
    {
        return this.format(this.getFromOthers(biome, isOffset, BiomeTempData::getFreezingPoint)
                               .orElseGet(() -> isOffset ? 0d : WorldHelper.getDefaultFreezingPoint(CSMath.averagePair(this.getCurrentTemps(biome)))));
    }

    private String format(double temp)
    {
        double scale = units == Temperature.Units.F ? 1 : units == Temperature.Units.C ? 10 : 100;
        return formatNumber(Math.round(Temperature.convert(temp, Temperature.Units.MC, units, !isOffset) * scale) / scale);
    }

    @Override
    protected void addOptions()
    {
        this.addValidatedInput("min_temp", "cold_sweat.config.biome_temp.min_temp", min.map(AbstractConfigEditorPage::formatNumber).orElse(""), 64, true, text ->
        {
            if (autofilling) return true;
            this.canAutofill = false;
            min = text.trim().isEmpty() ? Optional.empty() : Optional.of(parseNumber(text));
            this.updatePreview();
            return true;
        });

        this.addValidatedInput("max_temp", "cold_sweat.config.biome_temp.max_temp", max.map(AbstractConfigEditorPage::formatNumber).orElse(""), 64, true, text ->
        {
            if (autofilling) return true;
            this.canAutofill = false;
            max = text.trim().isEmpty() ? Optional.empty() : Optional.of(parseNumber(text));
            this.updatePreview();
            return true;
        });

        this.addButton("units", Side.LEFT, () -> new TranslationTextComponent("cold_sweat.config.editor.units").append(": ").append(units.getFormattedName()),
                       button ->
                       {   units = this.getNextCycle(units);
                           this.updatePreview();
                       }, false, false, false, new TranslationTextComponent("cold_sweat.config.editor.units.desc"));

        this.addValidatedInput("water_temp", "cold_sweat.config.biome_temp.water_temp", waterTemp.map(AbstractConfigEditorPage::formatNumber).orElse(""), 64, true, text ->
        {
            waterTemp = text.trim().isEmpty() ? Optional.empty() : Optional.of(parseNumber(text));
            this.updatePreview();
            return true;
        });

        this.addValidatedInput("freezing_point", "cold_sweat.config.biome_temp.freezing_point", freezingPoint.map(AbstractConfigEditorPage::formatNumber).orElse(""), 64, true, text ->
        {
            freezingPoint = text.trim().isEmpty() ? Optional.empty() : Optional.of(parseNumber(text));
            this.updatePreview();
            return true;
        });

        this.addButton("offset", Side.LEFT, () -> new TranslationTextComponent("cold_sweat.config.biome_temp.offset").append(": ").append(new TranslationTextComponent(isOffset ? "cold_sweat.config.editor.yes" : "cold_sweat.config.editor.no")),
                       button ->
                       {   isOffset = !isOffset;
                           this.updatePreview();
                       }, false, false, false, new TranslationTextComponent("cold_sweat.config.biome_temp.offset.desc"));

        this.addButton("disabled", Side.LEFT, () -> new TranslationTextComponent("cold_sweat.config.biome_temp.disabled").append(": ").append(new TranslationTextComponent(disabled ? "cold_sweat.config.editor.yes" : "cold_sweat.config.editor.no")),
                       button ->
                       {   disabled = !disabled;
                           this.init(this.minecraft, this.width, this.height);
                       }, false, false, false, new TranslationTextComponent("cold_sweat.config.biome_temp.disabled.desc"));

        this.updateHints();

        // Temperatures have no effect if the biome is disabled
        if (!disabled) return;
        for (String id : Arrays.asList("min_temp", "max_temp", "units", "water_temp", "freezing_point", "offset"))
        {
            for (Widget widget : this.getWidgetBatch(id))
            {
                widget.active = false;
                if (widget instanceof TextFieldWidget) ((TextFieldWidget) widget).setEditable(false);
                if (widget instanceof ConfigLabel) widget.setMessage(widget.getMessage().copy().withStyle(TextFormatting.GRAY));
            }
        }
    }

    @Override
    protected BiomeTempData buildConfig()
    {
        NegatableList<OptionalHolder<Biome>> biomes = OptionalHolder.fromIds(this.getIds(), RegistryHelper.getRegistry(Registry.BIOME_REGISTRY));
        return new BiomeTempData(biomes, min, max, units, waterTemp, freezingPoint, isOffset, disabled, original.requiredMods());
    }
}
