package com.momosoftworks.coldsweat.client.gui.config.pages;

import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractConfigEditorPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractConfigListPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigElementRenderer;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigSummary;
import com.momosoftworks.coldsweat.client.gui.config.editor.FoodTempEditorPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.SummaryBuilder;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.codec.configuration.FoodData;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.NbtRequirement;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.Item;
import net.minecraft.util.StringUtils;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.TranslationTextComponent;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

public class ConfigPageFoodTemps extends AbstractConfigListPage<FoodData, Item>
{
    public ConfigPageFoodTemps(Screen parentScreen)
    {   super(parentScreen, new TranslationTextComponent("cold_sweat.config.page.foods"), ModRegistries.FOOD_DATA, ConfigElementRenderer.ITEM);
    }

    @Override
    protected ConfigSummary getSummary(FoodData data)
    {
        ValueGetter<Double> temperature = data.temperature();
        ValueGetter<Integer> duration = data.duration();
        ValueGetter<Integer> stackLimit = data.stackLimit();
        return SummaryBuilder.start()
            .property("cold_sweat.config.food.temp.summary",
                      () -> (temperature.constantSign() > 0 ? "+" : "") + AbstractConfigEditorPage.formatNumber(temperature.get()), temperature::isConstant)
                .orElse(() -> temperature)
            .property("cold_sweat.config.food.duration.summary", () -> StringUtils.formatTickDuration(duration.get()), () -> duration.constantSign() > 0)
                .orElse(() -> duration, () -> !duration.isConstant())
            .property("cold_sweat.config.food.stack_limit.summary", () -> stackLimit, () -> !stackLimit.isConstant() || stackLimit.get() != 1)
            .property("cold_sweat.config.entries.nbt", data.item().first().map(ItemRequirement::nbt).filter(nbt -> !nbt.isEmpty()).map(NbtRequirement::tag))
            .build();
    }

    @Override
    protected List<ITextComponent> getTooltip(FoodData data)
    {
        return data.modifiers().values().stream().flatMap(Collection::stream).map(modifier -> modifier.type().toString()).distinct()
                   .<ITextComponent>map(id -> new StringTextComponent(id).withStyle(TextFormatting.BLUE)).collect(Collectors.toList());
    }

    @Override
    protected Screen createEditor(@Nullable ConfigEntry<FoodData> entry)
    {   return new FoodTempEditorPage(this, entry, entry != null ? entry.data() : null);
    }
}
