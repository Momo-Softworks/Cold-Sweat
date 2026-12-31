package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.google.gson.JsonPrimitive;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.momosoftworks.coldsweat.client.event.TooltipHandler;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.data.codec.configuration.FoodData;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemComponentsRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

public class FoodTempEditorPage extends AbstractConfigEditorPage<FoodData, Item>
{
    private static final Codec<ValueGetter<Double>> TEMPERATURE_CODEC = ValueGetter.codec(ExtraCodecs.DOUBLE, 0.0);
    private static final Codec<ValueGetter<Integer>> DURATION_CODEC = ValueGetter.codec(Codec.INT, 0);
    private static final Codec<ValueGetter<Integer>> STACK_LIMIT_CODEC = ValueGetter.codec(Codec.INT, 1);
    private static final FoodData DEFAULT = new FoodData(new NegatableList<>(), ValueGetter.constant(10.0), ValueGetter.constant(0), ValueGetter.constant(1),
                                                         new NegatableList<>(), Map.of());

    private final FoodData original;
    private ValueGetter<Double> temperature;
    private ValueGetter<Integer> duration;
    private ValueGetter<Integer> stackLimit;
    private ItemComponentsRequirement components;

    public FoodTempEditorPage(AbstractConfigListPage<FoodData, Item> parentPage, @Nullable ConfigEntry<FoodData> entry, @Nullable FoodData data)
    {
        super(parentPage, Component.translatable("cold_sweat.config.food.title"), entry,
              data == null ? new NegatableList<>() : data.item().merge(ItemRequirement::items),
              data == null || data.item().exclusions().isEmpty() && data.item().requirements().size() <= 1);
        this.original = data == null ? DEFAULT : data;
        this.temperature = original.temperature();
        this.duration = original.duration();
        this.stackLimit = original.stackLimit();
        this.components = original.item().first().map(ItemRequirement::components).orElse(ItemComponentsRequirement.NONE);
    }

    @Override
    protected String getElementName()
    {   return "item";
    }

    @Override
    protected void addOptions()
    {
        this.addValueInput("temperature", "cold_sweat.config.food.temperature", temperature, TEMPERATURE_CODEC, 64, value ->
        {   temperature = value;
            return true;
        });

        this.addValueInput("duration", "cold_sweat.config.food.duration", duration, DURATION_CODEC, 64, value ->
        {
            if (value.constantSign() < 0) return false;
            duration = value;
            return true;
        });

        this.addValueInput("stack_limit", "cold_sweat.config.food.stack_limit", stackLimit, STACK_LIMIT_CODEC, 64, value ->
        {
            if (value.isConstant() && value.constantSign() <= 0) return false;
            stackLimit = value;
            return true;
        });

        if (this.hasSingleRequirement())
        {
            this.addValidatedInput("components", "cold_sweat.config.food.components", components.components().isEmpty() ? "" : components.components().toString(), 100, true, text ->
            {
                Optional<ItemComponentsRequirement> value = ItemComponentsRequirement.TOML_CODEC.parse(JsonOps.INSTANCE, new JsonPrimitive(text)).result();
                value.ifPresent(requirement -> components = requirement);
                return value.isPresent();
            });
        }
    }

    // Shows how the temperature will look on the item
    @Override
    protected List<ClientTooltipComponent> getPreviewTooltip()
    {
        ItemStack stack = new ItemStack(previewElements.isEmpty() ? Items.APPLE : previewElements.get(0));
        FoodData data = this.buildConfig();
        double temp = data.temperature(stack, this.minecraft.player);
        if (Math.abs(temp) < 0.1) return List.of();
        return Stream.of(Component.translatable("tooltip.cold_sweat.section.consumed").withStyle(ChatFormatting.GRAY),
                         TooltipHandler.getFoodTooltip(temp, data.duration(stack, this.minecraft.player)))
                     .map(line -> ClientTooltipComponent.create(line.getVisualOrderText())).toList();
    }

    private boolean hasSingleRequirement()
    {   return original.item().exclusions().isEmpty() && original.item().requirements().size() <= 1;
    }

    @Override
    protected FoodData buildConfig()
    {
        NegatableList<ItemRequirement> item = original.item();
        if (this.hasSingleRequirement())
        {
            ItemRequirement requirement = item.first().orElse(ItemRequirement.NONE);
            NegatableList<Either<TagKey<Item>, Item>> targets = this.getTargets();
            item = targets.isEmpty() ? new NegatableList<>()
                 : new NegatableList<>(new ItemRequirement(targets, requirement.count(), requirement.durability(), requirement.enchantments(),
                                                           requirement.potion(), components, requirement.predicate()));
        }
        return new FoodData(item, temperature, duration, stackLimit, original.entityRequirement(), original.modifiers(), original.requiredMods());
    }
}
