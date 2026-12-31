package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.gui.config.ConfigLabel;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.data.codec.configuration.BiomeTempData;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.util.serialization.OptionalHolder;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

public class BiomeTempConfigPage extends AbstractElementConfigPage<BiomeTempData, Biome>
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

    public BiomeTempConfigPage(AbstractConfigListPage<BiomeTempData, Biome> parentPage, @Nullable ConfigEntry<BiomeTempData> entry, @Nullable BiomeTempData data)
    {
        super(parentPage, Component.translatable("cold_sweat.config.biome_temp.title"), entry,
              data == null ? new NegatableList<>() : data.getExistingBiomes(), true);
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
        this.addValidatedInput("min_temp", "cold_sweat.config.biome_temp.min_temp", min.map(AbstractElementConfigPage::formatNumber).orElse(""), 64, true, text ->
        {
            min = text.isBlank() ? Optional.empty() : Optional.of(parseNumber(text));
            this.updatePreview();
            return true;
        });

        this.addValidatedInput("max_temp", "cold_sweat.config.biome_temp.max_temp", max.map(AbstractElementConfigPage::formatNumber).orElse(""), 64, true, text ->
        {
            max = text.isBlank() ? Optional.empty() : Optional.of(parseNumber(text));
            this.updatePreview();
            return true;
        });

        this.addButton("units", Side.LEFT, () -> Component.translatable("cold_sweat.config.editor.units").append(": ").append(units.getFormattedName()),
                       button -> units = this.getNextCycle(units), false, false, false, Component.translatable("cold_sweat.config.editor.units.desc"));

        this.addValidatedInput("water_temp", "cold_sweat.config.biome_temp.water_temp", waterTemp.map(AbstractElementConfigPage::formatNumber).orElse(""), 64, true, text ->
        {
            waterTemp = text.isBlank() ? Optional.empty() : Optional.of(parseNumber(text));
            this.updatePreview();
            return true;
        });

        this.addValidatedInput("freezing_point", "cold_sweat.config.biome_temp.freezing_point", freezingPoint.map(AbstractElementConfigPage::formatNumber).orElse(""), 64, true, text ->
        {
            freezingPoint = text.isBlank() ? Optional.empty() : Optional.of(parseNumber(text));
            this.updatePreview();
            return true;
        });

        this.addButton("offset", Side.LEFT, () -> Component.translatable("cold_sweat.config.biome_temp.offset").append(": ").append(Component.translatable(isOffset ? "cold_sweat.config.editor.yes" : "cold_sweat.config.editor.no")),
                       button ->
                       {   isOffset = !isOffset;
                           this.updatePreview();
                       }, false, false, false, Component.translatable("cold_sweat.config.biome_temp.offset.desc"));

        this.addButton("disabled", Side.LEFT, () -> Component.translatable("cold_sweat.config.biome_temp.disabled").append(": ").append(Component.translatable(disabled ? "cold_sweat.config.editor.yes" : "cold_sweat.config.editor.no")),
                       button ->
                       {   disabled = !disabled;
                           this.rebuildWidgets();
                       }, false, false, false, Component.translatable("cold_sweat.config.biome_temp.disabled.desc"));

        // Temperatures have no effect if the biome is disabled
        if (!disabled) return;
        for (String id : List.of("min_temp", "max_temp", "units", "water_temp", "freezing_point", "offset"))
        {
            for (AbstractWidget widget : this.getWidgetBatch(id))
            {
                widget.active = false;
                if (widget instanceof EditBox textBox) textBox.setEditable(false);
                if (widget instanceof ConfigLabel label) label.setMessage(label.getMessage().copy().withStyle(ChatFormatting.GRAY));
            }
        }
    }

    @Override
    protected BiomeTempData buildConfig()
    {
        Registry<Biome> registry = RegistryHelper.getRegistry(Registries.BIOME);
        NegatableList<Either<TagKey<Biome>, OptionalHolder<Biome>>> biomes = this.getTargets().map(either -> either.mapRight(biome -> OptionalHolder.direct(registry.getResourceKey(biome).orElseThrow(), biome)));
        // Keep biomes that can't be shown because they aren't in this world
        original.biomes().forEach(either -> either.right().filter(biome -> biome.value().isEmpty()).ifPresent(biome -> biomes.add(either, false)),
                                  either -> either.right().filter(biome -> biome.value().isEmpty()).ifPresent(biome -> biomes.add(either, true)));
        return new BiomeTempData(biomes, min, max, units, waterTemp, freezingPoint, isOffset, disabled, original.requiredMods());
    }
}
