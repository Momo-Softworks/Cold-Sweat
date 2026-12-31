package com.momosoftworks.coldsweat.client.gui.config.pages;

import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.network.chat.TextComponent;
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
import net.minecraft.ChatFormatting;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.StringUtil;
import net.minecraft.world.item.Item;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public class ConfigPageFoods extends AbstractConfigListPage<FoodData, Item>
{
    private static final Component VARIES = new TranslatableComponent("cold_sweat.config.entries.varies");

    public ConfigPageFoods(Screen parentScreen)
    {   super(parentScreen, new TranslatableComponent("cold_sweat.config.page.foods"), ModRegistries.FOOD_DATA, ConfigElementRenderer.ITEM);
    }

    @Override
    protected void renderSummary(GuiGraphics graphics, FoodData data, int x, int y, int maxWidth, int color)
    {
        MutableComponent summary = new TextComponent("");
        if (data.temperature().isConstant())
        {   double temperature = data.temperature().get(Map.of());
            summary.append((temperature > 0 ? "+" : "") + AbstractElementConfigPage.formatNumber(temperature) + " " + Temperature.Trait.CORE.getFormattedName());
        }
        else summary.append(VARIES);

        ValueGetter<Integer> duration = data.duration();
        if (!duration.isConstant() || duration.constantSign() > 0)
        {   summary.append(" \u2022 ").append(new TranslatableComponent("cold_sweat.config.food.duration.summary",
                                                                     duration.isConstant() ? StringUtil.formatTickDuration(duration.get(Map.of())) : VARIES));
        }
        ValueGetter<Integer> stackLimit = data.stackLimit();
        if (!stackLimit.isConstant() || stackLimit.get(Map.of()) != 1)
        {   summary.append(" \u2022 ").append(new TranslatableComponent("cold_sweat.config.food.stack_limit.summary",
                                                                     stackLimit.isConstant() ? stackLimit.get(Map.of()) : VARIES));
        }
        data.item().first().map(ItemRequirement::nbt).filter(nbt -> !nbt.isEmpty()).ifPresent(nbt -> summary.append(" \u2022 " + nbt.tag()));
        this.drawText(graphics, summary, x, y, maxWidth, color);
    }

    @Override
    protected List<Component> getTooltip(FoodData data)
    {
        return data.modifiers().values().stream().flatMap(Collection::stream).map(modifier -> modifier.type().toString()).distinct()
                   .<Component>map(id -> new TextComponent(id).withStyle(ChatFormatting.BLUE)).toList();
    }

    @Override
    protected Screen createEditor(@Nullable ConfigEntry<FoodData> entry)
    {   return new FoodConfigPage(this, entry, entry != null ? entry.data() : null);
    }
}
