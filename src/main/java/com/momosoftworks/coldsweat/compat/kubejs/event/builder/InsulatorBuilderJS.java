package com.momosoftworks.coldsweat.compat.kubejs.event.builder;

import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.ConfiguredInsulation;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.api.registry.TempModifierRegistry;
import com.momosoftworks.coldsweat.compat.kubejs.util.KubeHelper;
import com.momosoftworks.coldsweat.compat.kubejs.util.ValueFunctionJS;
import com.momosoftworks.coldsweat.config.legacy.LegacyInsulation;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.requirement.EntityRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemComponentsRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.util.AttributeModifierMap;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.*;
import java.util.function.Predicate;

public class InsulatorBuilderJS
{
    public List<ConfiguredInsulation> insulation = new ArrayList<>();
    public List<ConfiguredInsulation> legacyInsulation = new ArrayList<>();
    public Integer slots = null;
    public Insulation.Slot slot = null;
    public NegatableList<ItemRequirement> itemPredicate = new NegatableList<>();
    public NegatableList<EntityRequirement> entityPredicate = new NegatableList<>();
    public AttributeModifierMap attributes = new AttributeModifierMap();
    public Map<ResourceLocation, Double> immuneTempModifiers = new HashMap<>();
    public boolean fillSlots = true;
    public ValueGetter<Boolean> hideIfUnmet = ValueGetter.constant(false);
    public String hintKey = null;
    public String hintText = null;

    public InsulatorBuilderJS()
    {}

    public InsulatorBuilderJS items(String... items)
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

    public InsulatorBuilderJS insulation(String type, double amount)
    {
        // Rhino may resolve the deprecated insulation(cold, heat) to this overload, passing the cold value as a string
        Double legacyCold = parseLegacyNumber(type);
        if (legacyCold != null)
        {   return this.insulation(legacyCold.doubleValue(), amount);
        }
        this.insulation.add(new ConfiguredInsulation(ResourceLocation.parse(type), amount));
        return this;
    }

    private static Double parseLegacyNumber(String type)
    {
        try
        {   return Double.parseDouble(type);
        }
        catch (NumberFormatException | NullPointerException e)
        {   return null;
        }
    }

    public InsulatorBuilderJS insulation(String type, double amount, CompoundTag nbt)
    {
        this.insulation.add(new ConfiguredInsulation(ResourceLocation.parse(type), amount, nbt == null ? new CompoundTag() : nbt));
        return this;
    }

    public InsulatorBuilderJS slots(int slots)
    {
        this.slots = slots;
        return this;
    }

    /**
     * @deprecated Use {@link #insulation(String, double)} with an insulation type instead.
     */
    @Deprecated
    public InsulatorBuilderJS insulation(double cold, double heat)
    {
        this.legacyInsulation.addAll(new LegacyInsulation.Static(cold, heat).toInsulation());
        return this;
    }

    /**
     * @deprecated Use {@link #insulation(String, double, CompoundTag)} with the {@code cold_sweat:adaptive} type instead.
     */
    @Deprecated
    public InsulatorBuilderJS adaptiveInsulation(double insulation, double speed)
    {
        this.legacyInsulation.addAll(new LegacyInsulation.Adaptive(insulation, speed).toInsulation());
        return this;
    }

    public InsulatorBuilderJS slot(String slot)
    {
        this.slot = Insulation.Slot.byName(slot);
        return this;
    }

    public InsulatorBuilderJS itemPredicate(Predicate<ItemStack> itemPredicate)
    {
        this.itemPredicate.add(new ItemRequirement(itemPredicate), false);
        return this;
    }

    public InsulatorBuilderJS entityPredicate(Predicate<Entity> entityPredicate)
    {
        this.entityPredicate.add(new EntityRequirement(entityPredicate), false);
        return this;
    }

    public InsulatorBuilderJS attribute(String attributeId, double amount, String operation)
    {
        Holder<Attribute> attribute = BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.parse(attributeId)).orElse(null);
        if (!KubeHelper.expect(attributeId, attribute, Holder.class))
        {   return this;
        }
        attributes.put(attribute, new AttributeModifier(ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "kubejs"), amount, AttributeModifier.Operation.valueOf(operation.toUpperCase(Locale.ROOT))));
        return this;
    }

    public InsulatorBuilderJS immuneToModifier(String modifierId, double immunity)
    {
        ResourceLocation location = ResourceLocation.parse(modifierId);
        if (!TempModifierRegistry.getEntries().containsKey(location))
        {
            ColdSweat.LOGGER.warn("Tried to add immunity to non-existent temperature modifier: {}", location);
            return this;
        }
        immuneTempModifiers.put(ResourceLocation.parse(modifierId), immunity);
        return this;
    }

    /**
     * @deprecated Use {@link #slots(int)} instead.
     */
    @Deprecated
    public InsulatorBuilderJS fillSlots(boolean multiSlot)
    {   this.fillSlots = multiSlot;
        return this;
    }

    public InsulatorBuilderJS hideIfUnmet(ValueFunctionJS.ToBoolean function)
    {
        this.hideIfUnmet = ValueFunctionJS.ToBoolean.getter(function);
        return this;
    }
    public InsulatorBuilderJS hideIfUnmet(boolean hideIfUnmet)
    {   this.hideIfUnmet = ValueGetter.constant(hideIfUnmet);
        return this;
    }

    public InsulatorBuilderJS hintKey(String key)
    {
        this.hintKey = key;
        return this;
    }

    public InsulatorBuilderJS hintText(String text)
    {
        this.hintText = text;
        return this;
    }

    public InsulatorData build()
    {
        Optional<InsulatorData.HintText> hint = hintKey != null || hintText != null
                                                ? Optional.of(new InsulatorData.HintText(Optional.ofNullable(hintKey), Optional.ofNullable(hintText)))
                                                : Optional.empty();
        List<ConfiguredInsulation> entries = new ArrayList<>(this.insulation);
        List<ConfiguredInsulation> effects = LegacyInsulation.fromEffects(this.attributes, this.immuneTempModifiers);
        Optional<Integer> slotCount = Optional.ofNullable(this.slots);
        if (this.slots == null)
        {
            if (!this.legacyInsulation.isEmpty() || !this.fillSlots)
            {   slotCount = Optional.of(LegacyInsulation.getSlots(this.legacyInsulation, this.fillSlots, this.slot));
            }
            // Attributes and immunities don't occupy slots
            else if (!effects.isEmpty())
            {   slotCount = Optional.of(InsulatorData.getDefaultSlots(entries, this.slot));
            }
        }
        entries.addAll(this.legacyInsulation);
        entries.addAll(effects);
        InsulatorData data = new InsulatorData(this.itemPredicate, this.slot, slotCount, entries,
                                               this.entityPredicate, this.hideIfUnmet, hint);
        data.setConfigType(ConfigData.Type.KUBEJS);
        return data;
    }
}
