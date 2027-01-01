package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.gui.config.ConfigLabel;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.data.codec.configuration.BiomeTempData;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.util.serialization.OptionalHolder;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.widget.Widget;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.world.biome.Biome;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Optional;

public class BiomeTempEditorPage extends AbstractConfigEditorPage<BiomeTempData, Biome>
{
    private static final BiomeTempData DEFAULT = new BiomeTempData(new NegatableList<>(), 1, 1, Temperature.Units.MC, Optional.empty(), Optional.empty(), false, false);

    private final BiomeTempData original;
    private Optional<Double> min;
    private Optional<Double> max;
    private Temperature.Units units;
    private Optional<Double> waterTemp;
    private Optional<Double> freezingPoint;
    private boolean isOffset;
    private boolean disabled;

    public BiomeTempEditorPage(AbstractConfigListPage<BiomeTempData, Biome> parentPage, @Nullable ConfigEntry<BiomeTempData> entry, @Nullable BiomeTempData data)
    {
        super(parentPage, new TranslationTextComponent("cold_sweat.config.biome_temp.title"), entry,
              data == null ? new NegatableList<>() : RegistryHelper.getValues(data.biomes()).map(Either::right), true);
        this.original = data == null ? DEFAULT : data;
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
    protected void addOptions()
    {
        this.addValidatedInput("min_temp", "cold_sweat.config.biome_temp.min_temp", min.map(AbstractConfigEditorPage::formatNumber).orElse(""), 64, true, text ->
        {
            min = text.trim().isEmpty() ? Optional.empty() : Optional.of(parseNumber(text));
            this.updatePreview();
            return true;
        });

        this.addValidatedInput("max_temp", "cold_sweat.config.biome_temp.max_temp", max.map(AbstractConfigEditorPage::formatNumber).orElse(""), 64, true, text ->
        {
            max = text.trim().isEmpty() ? Optional.empty() : Optional.of(parseNumber(text));
            this.updatePreview();
            return true;
        });

        this.addButton("units", Side.LEFT, () -> new TranslationTextComponent("cold_sweat.config.editor.units").append(": ").append(units.getFormattedName()),
                       button -> units = this.getNextCycle(units), false, false, false, new TranslationTextComponent("cold_sweat.config.editor.units.desc"));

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
        NegatableList<OptionalHolder<Biome>> biomes = RegistryHelper.getHolders(Registry.BIOME_REGISTRY, this.getTargets().map(either -> either.right().get()));
        // Keep biomes that can't be shown because they aren't in this world
        original.biomes().forEach(biome -> {   if (!biome.value().isPresent()) biomes.add(biome, false); },
                                  biome -> {   if (!biome.value().isPresent()) biomes.add(biome, true); });
        return new BiomeTempData(biomes, min, max, units, waterTemp, freezingPoint, isOffset, disabled, original.requiredMods());
    }
}
