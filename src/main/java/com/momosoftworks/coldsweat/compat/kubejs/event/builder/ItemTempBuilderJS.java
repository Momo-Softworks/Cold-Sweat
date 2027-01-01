package com.momosoftworks.coldsweat.compat.kubejs.event.builder;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.registry.TempModifierRegistry;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.compat.kubejs.util.KubeHelper;
import com.momosoftworks.coldsweat.compat.kubejs.util.ValueFunctionJS;
import com.momosoftworks.coldsweat.data.codec.configuration.ItemTempData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.requirement.EntityRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemComponentsRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.util.AttributeModifierMap;
import com.momosoftworks.coldsweat.data.codec.util.IntegerBounds;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.*;
import java.util.function.Predicate;

public class ItemTempBuilderJS
{
    public final Set<Either<IntegerBounds, ItemTempData.SlotType>> slots = new HashSet<>();
    public ValueGetter<Double> temperature = new ValueGetter<>(ValueGetter.Type.CONSTANT, null, sources -> 0.0);
    public ValueGetter<Double> maxEffect = ValueGetter.constant(Double.POSITIVE_INFINITY);
    public ValueGetter<Double> maxTemp = ValueGetter.constant(Double.POSITIVE_INFINITY);
    public ValueGetter<Double> minTemp = ValueGetter.constant(Double.NEGATIVE_INFINITY);
    public Temperature.Trait trait = Temperature.Trait.WORLD;
    public NegatableList<ItemRequirement> itemPredicate = new NegatableList<>();
    public NegatableList<EntityRequirement> entityPredicate = new NegatableList<>();
    public AttributeModifierMap attributes = new AttributeModifierMap();
    public Map<ResourceLocation, ValueGetter<Double>> immuneTempModifiers = new HashMap<>();
    public ValueGetter<Boolean> hideIfUnmet = ValueGetter.constant(false);

    private final int index;

    /**
     * @param index Uniquely identifies the item temperature, for stable attribute modifier IDs
     */
    public ItemTempBuilderJS(int index)
    {   this.index = index;
    }

    public ItemTempBuilderJS items(String... items)
    {
        NegatableList<Either<TagKey<Item>, Item>> itemList = ConfigHelper.getItems(items);
        if (itemList.isEmpty() && items.length != 0)
        {   this.itemPredicate.add(ItemRequirement.NONE, true);
        }
        else
        {   this.itemPredicate.add(new ItemRequirement(itemList, ItemComponentsRequirement.NONE), false);
        }
        return this;
    }

    public ItemTempBuilderJS temperature(ValueFunctionJS.ToDouble getter)
    {   this.temperature = ValueFunctionJS.ToDouble.getter(getter);
        return this;
    }
    public ItemTempBuilderJS temperature(Double temperature)
    {   this.temperature = ValueGetter.constant(temperature);
        return this;
    }

    public ItemTempBuilderJS maxEffect(ValueFunctionJS.ToDouble getter)
    {   this.maxEffect = ValueFunctionJS.ToDouble.getter(getter);
        return this;
    }
    public ItemTempBuilderJS maxEffect(Double maxEffect)
    {   this.maxEffect = ValueGetter.constant(maxEffect);
        return this;
    }

    public ItemTempBuilderJS maxTemp(ValueFunctionJS.ToDouble getter)
    {   this.maxTemp = ValueFunctionJS.ToDouble.getter(getter);
        return this;
    }
    public ItemTempBuilderJS maxTemp(Double maxTemp)
    {   this.maxTemp = ValueGetter.constant(maxTemp);
        return this;
    }

    public ItemTempBuilderJS minTemp(ValueFunctionJS.ToDouble getter)
    {   this.minTemp = ValueFunctionJS.ToDouble.getter(getter);
        return this;
    }
    public ItemTempBuilderJS minTemp(Double minTemp)
    {   this.minTemp = ValueGetter.constant(minTemp);
        return this;
    }

    public ItemTempBuilderJS trait(String trait)
    {   this.trait = Temperature.Trait.fromID(trait);
        return this;
    }

    public ItemTempBuilderJS slots(int... slots)
    {
        for (int slot : slots)
        {   this.slots.add(Either.left(new IntegerBounds(slot, slot)));
        }
        return this;
    }

    public ItemTempBuilderJS slotsInRange(int min, int max)
    {   this.slots.add(Either.left(new IntegerBounds(min, max)));
        return this;
    }

    public ItemTempBuilderJS equipmentSlots(String... slots)
    {
        for (String slot : slots)
        {   this.slots.add(Either.right(ItemTempData.SlotType.byName(slot)));
        }
        return this;
    }

    public ItemTempBuilderJS itemPredicate(Predicate<ItemStack> itemPredicate)
    {   this.itemPredicate.add(new ItemRequirement(itemPredicate), false);
        return this;
    }

    public ItemTempBuilderJS entityPredicate(Predicate<Entity> entityPredicate)
    {   this.entityPredicate.add(new EntityRequirement(entityPredicate), false);
        return this;
    }

    public ItemTempBuilderJS attribute(String attributeId, double amount, String operation)
    {
        Holder<Attribute> attribute = BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.parse(attributeId)).orElse(null);
        if (!KubeHelper.expect(attributeId, attribute, Holder.class))
        {   return this;
        }
        String name = "kubejs/item_temp_" + index + "/" + attributes.getMap().size();
        attributes.put(attribute, new AttributeModifier(ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, name), amount,
                                                        AttributeModifier.Operation.valueOf(operation.toUpperCase(Locale.ROOT))));
        return this;
    }

    protected ItemTempBuilderJS immuneToModifier(String modifierId, ValueGetter<Double> immunity)
    {
        ResourceLocation location = ResourceLocation.parse(modifierId);
        if (!TempModifierRegistry.getEntries().containsKey(location))
        {   ColdSweat.LOGGER.warn("Tried to add immunity to non-existent temperature modifier: {}", location);
            return this;
        }
        immuneTempModifiers.put(ResourceLocation.parse(modifierId), immunity);
        return this;
    }
    public ItemTempBuilderJS immuneToModifier(String modifierId, ValueFunctionJS.ToDouble immunity)
    {   return immuneToModifier(modifierId, ValueFunctionJS.ToDouble.getter(immunity));
    }
    public ItemTempBuilderJS immuneToModifier(String modifierId, Double immunity)
    {   return immuneToModifier(modifierId, ValueGetter.constant(immunity));
    }

    public ItemTempBuilderJS hideIfUnmet(ValueFunctionJS.ToBoolean hideIfUnmet)
    {   this.hideIfUnmet = ValueFunctionJS.ToBoolean.getter(hideIfUnmet);
        return this;
    }
    public ItemTempBuilderJS hideIfUnmet(boolean hideIfUnmet)
    {   this.hideIfUnmet = ValueGetter.constant(hideIfUnmet);
        return this;
    }

    public ItemTempData build()
    {
        ItemTempData data = new ItemTempData(this.itemPredicate, ImmutableList.copyOf(this.slots),
                                             this.temperature, this.trait, this.maxEffect,
                                             this.maxTemp, this.minTemp, this.entityPredicate,
                                             this.attributes, this.immuneTempModifiers, this.hideIfUnmet);
        data.setConfigType(ConfigData.Type.KUBEJS);
        return data;
    }
}
