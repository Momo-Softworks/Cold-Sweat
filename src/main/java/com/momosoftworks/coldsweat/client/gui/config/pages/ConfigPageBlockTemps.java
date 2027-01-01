package com.momosoftworks.coldsweat.client.gui.config.pages;

import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractConfigEditorPage;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.network.chat.TextComponent;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractConfigListPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.BlockTempEditorPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigElementRenderer;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigSummary;
import com.momosoftworks.coldsweat.client.gui.config.editor.SummaryBuilder;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.codec.configuration.BlockTempData;
import com.momosoftworks.coldsweat.data.codec.requirement.BlockRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.LocationRequirement;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public class ConfigPageBlockTemps extends AbstractConfigListPage<BlockTempData, Block>
{
    public ConfigPageBlockTemps(Screen parentScreen)
    {   super(parentScreen, new TranslatableComponent("cold_sweat.config.page.block_temps"), ModRegistries.BLOCK_TEMP_DATA, ConfigElementRenderer.BLOCK);
    }

    @Override
    protected ConfigSummary getSummary(BlockTempData data)
    {
        String predicates = data.block().first().map(BlockRequirement::state).map(BlockTempEditorPage::formatPredicates).orElse("");
        return SummaryBuilder.start()
            // Static block temperature
            .property("cold_sweat.config.block_temp.temp.summary",
                      () -> new TextComponent(AbstractConfigEditorPage.formatNumber(data.temperature().get()) + " ").append(data.units().getFormattedName()),
                      () -> data.temperature().constantSign() != 0)
                // Block temp defined with code or expressions
                .orElse(() -> new TranslatableComponent("cold_sweat.config.entries.varies"))
            .property("cold_sweat.config.block_temp.range.summary", data::range, () -> !Double.isInfinite(data.range()))
            .property("cold_sweat.config.block_temp.state.summary", () -> new TextComponent("[" + predicates + "]"), () -> !predicates.isEmpty())
            .build();
    }

    // Shows the temperature in the player's preferred units
    @Override
    protected List<Component> getTooltip(BlockTempData data)
    {
        Temperature.Units units = ConfigSettings.UNITS.get();
        if (data.units() == units || data.temperature().constantSign() == 0) return List.of();
        return List.of(new TextComponent(formatTemp(data.temperature().get(), data.units(), units, false) + " ").append(units.getFormattedName()).withStyle(ChatFormatting.GRAY));
    }

    // Blocks use the first entry that matches them and has a temperature
    @Override
    protected List<EntryOverride<BlockTempData, Block>> getOverrides(BlockTempData loaded)
    {
        List<EntryOverride<BlockTempData, Block>> overrides = new ArrayList<>();
        Map<Block, List<BlockState>> states = new LinkedHashMap<>();
        for (Block block : RegistryHelper.getBlocks(loaded.block()))
        {   states.computeIfAbsent(block, b -> b.getStateDefinition().getPossibleStates().stream().filter(state -> matchesState(loaded, state)).toList());
        }
        for (BlockTempData other : this.getRegistry().getLoaded(null))
        {
            if (other == loaded) break;
            ValueGetter<Double> temperature = other.temperature();
            // This also skips Java BlockTemps, whose temperatures aren't known
            if (temperature.isConstant() && temperature.get() == 0 || !this.canShareDimension(other, loaded)) continue;
            boolean sameConditions = other.location().equals(loaded.location()) && other.entity().equals(loaded.entity()) && other.block().equals(loaded.block());
            // Conditions from code are empty on the client
            boolean hasUnknownCondition = other.location().requirements().contains(LocationRequirement.NONE);
            boolean alwaysMatches = temperature.isConstant() && !hasUnknownCondition && (sameConditions || onlyDependsOnState(other));
            states.forEach((block, blockStates) ->
            {
                long matching = blockStates.stream().filter(state -> matchesState(other, state)).count();
                if (matching > 0)
                {   overrides.add(new EntryOverride<>(block, other, alwaysMatches && matching == blockStates.size() ? OverrideType.FULL : OverrideType.CONDITIONAL));
                }
            });
        }
        return overrides;
    }

    private static boolean matchesState(BlockTempData data, BlockState state)
    {   return data.block().test(block -> block.ids().test(either -> either.map(state::is, state::is)) && block.state().test(state));
    }

    private static boolean onlyDependsOnState(BlockTempData data)
    {
        return data.location().isEmpty() && data.entity().isEmpty()
            && Stream.concat(data.block().requirements().stream(), data.block().exclusions().stream())
                     .allMatch(block -> block.nbt().isEmpty() && block.sturdyFaces().isEmpty() && block.replaceable().isEmpty());
    }

    // Entries for different dimensions don't affect each other
    private boolean canShareDimension(BlockTempData data, BlockTempData other)
    {   return this.minecraft.getConnection().levels().stream().anyMatch(level -> canBeInDimension(data, level) && canBeInDimension(other, level));
    }

    private static boolean canBeInDimension(BlockTempData data, ResourceKey<Level> level)
    {
        return data.location().requirements().isEmpty()
            || data.location().requirements().stream().map(LocationRequirement::dimension).anyMatch(dimension ->
               // Dimension tags can't be checked here
               Stream.concat(dimension.requirements().stream(), dimension.exclusions().stream()).anyMatch(either -> either.left().isPresent())
            || dimension.test(either -> either.right().get().equals(level)));
    }

    @Override
    protected Screen createEditor(@Nullable ConfigEntry<BlockTempData> entry)
    {   return new BlockTempEditorPage(this, entry, entry != null ? entry.data() : null);
    }
}
