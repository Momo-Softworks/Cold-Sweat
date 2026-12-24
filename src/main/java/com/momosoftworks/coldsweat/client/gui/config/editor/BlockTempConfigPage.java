package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.momosoftworks.coldsweat.util.math.CSMath;
import java.util.Arrays;
import net.minecraft.util.text.TranslationTextComponent;
import com.momosoftworks.coldsweat.client.gui.config.ConfigTextBox;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.gui.config.ConfigPanel;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.data.codec.configuration.BlockTempData;
import com.momosoftworks.coldsweat.data.codec.requirement.BlockRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.BlockRequirement.StateRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.WorldTempRequirement;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.client.gui.widget.button.Button;
import net.minecraft.tags.ITag;
import net.minecraft.block.Block;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public class BlockTempConfigPage extends AbstractElementConfigPage<BlockTempData, Block>
{
    private static final Codec<ValueGetter<Double>> TEMPERATURE_CODEC = ValueGetter.codec(ExtraCodecs.DOUBLE, 0.0);
    private static final BlockTempData DEFAULT = new BlockTempData(new NegatableList<>(), ValueGetter.constant(10.0), 7, Double.POSITIVE_INFINITY, true,
                                                                   WorldTempRequirement.INFINITY, WorldTempRequirement.NEGATIVE_INFINITY, Temperature.Units.F,
                                                                   new NegatableList<>(), new NegatableList<>(), false, Optional.empty());

    private final BlockTempData original;
    private ValueGetter<Double> temperature;
    private Temperature.Units units;
    private double range;
    private double maxEffect;
    private WorldTempRequirement maxTemp;
    private WorldTempRequirement minTemp;
    private boolean fade;
    private boolean logarithmic;
    private final List<StateInput> states = new ArrayList<>();

    public BlockTempConfigPage(AbstractConfigListPage<BlockTempData, Block> parentPage, @Nullable ConfigEntry<BlockTempData> entry, @Nullable BlockTempData data)
    {
        super(parentPage, new TranslationTextComponent("cold_sweat.config.block_temp.title"), entry,
              data == null ? new NegatableList<>() : data.block().merge(BlockRequirement::blocks),
              data == null || data.block().exclusions().isEmpty() && data.block().requirements().size() <= 1);
        this.original = data == null ? DEFAULT : data;
        this.temperature = original.temperature();
        this.units = original.units();
        this.range = original.range();
        this.maxEffect = original.maxEffect();
        this.maxTemp = original.maxTemp();
        this.minTemp = original.minTemp();
        this.fade = original.fade();
        this.logarithmic = original.logarithmic();
        original.block().first().map(BlockRequirement::state).ifPresent(state -> state.toPredicates().forEach((key, predicate) ->
        {   states.add(new StateInput(key + "=" + predicate, CSMath.mapOf(key, state.properties.get(key))));
        }));
    }

    public static String formatPredicates(StateRequirement state)
    {   return state.toPredicates().entrySet().stream().map(entry -> entry.getKey() + "=" + entry.getValue()).sorted().collect(Collectors.joining(","));
    }

    @Override
    protected String getElementName()
    {   return "block";
    }

    @Override
    protected boolean usesFirstMatch()
    {   return true;
    }

    @Override
    protected void addOptions()
    {
        this.addValidatedInput("temperature", "cold_sweat.config.block_temp.temperature", this.formatTemperature(), 70, text ->
        {
            JsonElement json = text.contains("{") ? new JsonPrimitive(text) : new JsonPrimitive(parseNumber(text));
            Optional<ValueGetter<Double>> value = TEMPERATURE_CODEC.parse(JsonOps.INSTANCE, json).result();
            value.ifPresent(getter -> temperature = getter);
            return value.isPresent();
        });

        this.addButton("units", Side.LEFT, () -> new TranslationTextComponent("cold_sweat.config.block_temp.units").append(": ").append(units.getFormattedName()),
                       button -> units = this.getNextCycle(units), false, false, false, new TranslationTextComponent("cold_sweat.config.block_temp.units.desc"));

        this.addValidatedInput("range", "cold_sweat.config.block_temp.range", formatNumber(range), 40, text ->
        {
            double value = text.isEmpty() ? Double.POSITIVE_INFINITY : parseNumber(text);
            if (value < 0) return false;
            range = value;
            return true;
        });

        this.addValidatedInput("max_effect", "cold_sweat.config.block_temp.max_effect", formatNumber(maxEffect), 40, text ->
        {
            double value = text.isEmpty() ? Double.POSITIVE_INFINITY : parseNumber(text);
            if (value < 0) return false;
            maxEffect = value;
            return true;
        });

        this.addValidatedInput("max_temp", "cold_sweat.config.block_temp.max_temp", formatLimit(maxTemp), 50, text ->
        {   maxTemp = parseLimit(text, WorldTempRequirement.INFINITY);
            return true;
        });

        this.addValidatedInput("min_temp", "cold_sweat.config.block_temp.min_temp", formatLimit(minTemp), 50, text ->
        {   minTemp = parseLimit(text, WorldTempRequirement.NEGATIVE_INFINITY);
            return true;
        });

        this.addButton("fade", Side.LEFT, () -> this.getToggleButtonText(new TranslationTextComponent("cold_sweat.config.block_temp.fade"), fade),
                       button -> fade = !fade, false, false, false, new TranslationTextComponent("cold_sweat.config.block_temp.fade.desc"));

        this.addButton("logarithmic", Side.LEFT, () -> this.getToggleButtonText(new TranslationTextComponent("cold_sweat.config.block_temp.logarithmic"), logarithmic),
                       button -> logarithmic = !logarithmic, false, false, false, new TranslationTextComponent("cold_sweat.config.block_temp.logarithmic.desc"));

        if (original.block().requirements().size() <= 1)
        {   this.addStates();
        }
    }

    private void addStates()
    {
        this.addDivider(Side.LEFT);
        this.addLabel("states", Side.LEFT, new TranslationTextComponent("cold_sweat.config.block_temp.states"));
        for (int i = 0; i < states.size(); i++)
        {   this.addState(states.get(i), "state_" + i);
        }
        this.addButton("add_state", Side.LEFT, () -> new TranslationTextComponent("cold_sweat.config.block_temp.add_state"), button ->
        {
            states.add(new StateInput());
            this.init(this.minecraft, this.width, this.height);
            // Start typing in the new text box
            this.setInitialFocus(this.getWidgetBatch("state_" + (states.size() - 1)).get(1));
        }, false, false, false);
    }

    private void addState(StateInput state, String id)
    {
        ConfigPanel panel = new ConfigPanel();
        Button removeButton = this.createRemoveButton(() -> states.remove(state));
        Predicate<String> onEdited = this.trackValidity(id, text ->
        {   state.text = text;
            return this.isValid(state);
        });
        ConfigTextBox textBox = this.createTextBox(new TranslationTextComponent("cold_sweat.config.block_temp.state"), state.text, 80, onEdited);
        textBox.setHint(new TranslationTextComponent("cold_sweat.config.block_temp.state").withStyle(TextFormatting.DARK_GRAY));
        textBox.x = 3;
        textBox.y = 3;
        state.validator = () -> textBox.setTextColor(onEdited.test(state.text) ? ConfigTextBox.DEFAULT_TEXT_COLOR : 0xFF5555);
        state.validator.run();

        this.addElement(id, Side.LEFT, ConfigPanel.HEIGHT + 2, true, Arrays.asList(panel, textBox, removeButton), new TranslationTextComponent("cold_sweat.config.block_temp.state.desc")).onResize(width ->
        {   panel.setWidth(width);
            textBox.setWidth(width - 27);
            removeButton.x = width - 22;
        });
    }

    // States can become valid or invalid when the blocks or other states change
    @Override
    public void tick()
    {   states.forEach(state -> state.validator.run());
        super.tick();
    }

    /**
     * @return Empty if the text is unfinished, or if the block doesn't have this state
     */
    private Map<String, Object> parseState(StateInput state)
    {
        if (state.text.equals(state.originalText)) return state.original;
        String[] pair = state.text.split("=", 2);
        if (pair.length < 2 || pair[0].trim().isEmpty() || pair[1].trim().isEmpty()) return CSMath.mapOf();
        return StateRequirement.parse(CSMath.mapOf(pair[0].trim(), pair[1].trim()), this.getFirstBlock()).properties;
    }

    // Each property can only have one requirement
    private boolean isValid(StateInput state)
    {
        Map<String, Object> properties = this.parseState(state);
        return !properties.isEmpty()
            && states.stream().allMatch(other -> other == state || Collections.disjoint(this.parseState(other).keySet(), properties.keySet()));
    }

    @Nullable
    private Block getFirstBlock()
    {   return RegistryHelper.mapTaggableList(this.getTargets()).stream().findFirst().orElse(null);
    }

    private String formatTemperature()
    {
        if (temperature.isConstant()) return formatNumber(temperature.get(CSMath.mapOf()));
        return TEMPERATURE_CODEC.encodeStart(JsonOps.INSTANCE, temperature).result().map(JsonElement::getAsString).orElse("");
    }

    private static double parseNumber(String text)
    {
        double number = Double.parseDouble(text);
        if (!Double.isFinite(number)) throw new NumberFormatException(text);
        return number;
    }

    private static String formatLimit(WorldTempRequirement limit)
    {   return limit.temperature().map(AbstractElementConfigPage::formatNumber, variable -> variable);
    }

    private static WorldTempRequirement parseLimit(String text, WorldTempRequirement noLimit)
    {
        if (text.isEmpty()) return noLimit;
        return WorldTempRequirement.VARIABLES.containsKey(text) ? new WorldTempRequirement(text) : new WorldTempRequirement(parseNumber(text));
    }

    @Override
    protected BlockTempData buildConfig()
    {
        NegatableList<BlockRequirement> block = original.block();
        if (block.exclusions().isEmpty() && block.requirements().size() <= 1)
        {
            BlockRequirement requirement = block.first().orElse(BlockRequirement.NONE);
            Map<String, Object> properties = new HashMap<>();
            states.forEach(input -> properties.putAll(this.parseState(input)));
            StateRequirement state = new StateRequirement(properties);
            NegatableList<Either<ITag<Block>, Block>> targets = this.getTargets();
            block = targets.isEmpty() ? new NegatableList<>()
                  : new NegatableList<>(new BlockRequirement(targets, state, requirement.nbt(), requirement.sturdyFaces(), requirement.replaceable()));
        }
        return new BlockTempData(block, temperature, range, maxEffect, fade, maxTemp, minTemp, units, original.location(), original.entity(),
                                 logarithmic, original.effectGroup(), original.requiredMods());
    }

    // A property that the block must have, stored as text so it can be edited
    private static class StateInput
    {
        // Unchanged states keep their original value
        private final Map<String, Object> original;
        @Nullable
        private final String originalText;
        private String text;
        private Runnable validator = () -> {};

        StateInput(String text, Map<String, Object> original)
        {   this.original = original;
            this.originalText = text;
            this.text = text;
        }

        // Creates a blank state
        StateInput()
        {   this.original = CSMath.mapOf();
            this.originalText = null;
            this.text = "";
        }
    }
}
