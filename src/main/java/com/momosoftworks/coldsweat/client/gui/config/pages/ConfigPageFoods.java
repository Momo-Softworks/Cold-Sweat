package com.momosoftworks.coldsweat.client.gui.config.pages;

import com.momosoftworks.coldsweat.util.math.CSMath;
import java.util.stream.Collectors;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.util.text.StringTextComponent;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractConfigListPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.AbstractElementConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.editor.ConfigElementRenderer;
import com.momosoftworks.coldsweat.client.gui.config.editor.FoodConfigPage;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.codec.configuration.FoodData;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import net.minecraft.util.text.TextFormatting;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.IFormattableTextComponent;
import net.minecraft.util.StringUtils;
import net.minecraft.item.Item;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;

public class ConfigPageFoods extends AbstractConfigListPage<FoodData, Item>
{
    private static final ITextComponent VARIES = new TranslationTextComponent("cold_sweat.config.entries.varies");

    public ConfigPageFoods(Screen parentScreen)
    {   super(parentScreen, new TranslationTextComponent("cold_sweat.config.page.foods"), ModRegistries.FOOD_DATA, ConfigElementRenderer.ITEM);
    }

    @Override
    protected void renderSummary(GuiGraphics graphics, FoodData data, int x, int y, int maxWidth, int color)
    {
        IFormattableTextComponent summary = new StringTextComponent("");
        if (data.temperature().isConstant())
        {   double temperature = data.temperature().get(CSMath.mapOf());
            summary.append((temperature > 0 ? "+" : "") + AbstractElementConfigPage.formatNumber(temperature) + " " + Temperature.Trait.CORE.getFormattedName());
        }
        else summary.append(VARIES);

        ValueGetter<Integer> duration = data.duration();
        if (!duration.isConstant() || duration.constantSign() > 0)
        {   summary.append(" \u2022 ").append(new TranslationTextComponent("cold_sweat.config.food.duration.summary",
                                                                     duration.isConstant() ? StringUtils.formatTickDuration(duration.get(CSMath.mapOf())) : VARIES));
        }
        ValueGetter<Integer> stackLimit = data.stackLimit();
        if (!stackLimit.isConstant() || stackLimit.get(CSMath.mapOf()) != 1)
        {   summary.append(" \u2022 ").append(new TranslationTextComponent("cold_sweat.config.food.stack_limit.summary",
                                                                     stackLimit.isConstant() ? stackLimit.get(CSMath.mapOf()) : VARIES));
        }
        data.item().first().map(ItemRequirement::nbt).filter(nbt -> !nbt.isEmpty()).ifPresent(nbt -> summary.append(" \u2022 " + nbt.tag()));
        this.drawText(graphics, summary, x, y, maxWidth, color);
    }

    @Override
    protected List<ITextComponent> getTooltip(FoodData data)
    {
        return data.modifiers().values().stream().flatMap(Collection::stream).map(modifier -> modifier.type().toString()).distinct()
                   .<ITextComponent>map(id -> new StringTextComponent(id).withStyle(TextFormatting.BLUE)).collect(Collectors.toList());
    }

    @Override
    protected Screen createEditor(@Nullable ConfigEntry<FoodData> entry)
    {   return new FoodConfigPage(this, entry, entry != null ? entry.data() : null);
    }
}
