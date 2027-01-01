package com.momosoftworks.coldsweat.data.codec.configuration;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.RequirementHolder;
import com.momosoftworks.coldsweat.data.codec.requirement.EntityRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.NbtRequirement;
import com.momosoftworks.coldsweat.data.codec.util.AttributeModifierMap;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.IntegerBounds;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.RegistryList;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import java.util.Map;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import com.momosoftworks.coldsweat.util.serialization.EnumHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.IForgeRegistryEntry;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class ItemTempData extends ConfigData implements RequirementHolder, IForgeRegistryEntry<ItemTempData>
{
    final NegatableList<ItemRequirement> item;
    final List<Either<IntegerBounds, SlotType>> slots;
    final ValueGetter<Double> temperature;
    final Temperature.Trait trait;
    final ValueGetter<Double> maxEffect;
    final ValueGetter<Double> maxTemp;
    final ValueGetter<Double> minTemp;
    final NegatableList<EntityRequirement> entityRequirement;
    final AttributeModifierMap attributeModifiers;
    final Map<ResourceLocation, ValueGetter<Double>> immuneTempModifiers;
    final ValueGetter<Boolean> hideIfUnmet;

    public ItemTempData(NegatableList<ItemRequirement> item, List<Either<IntegerBounds, SlotType>> slots, ValueGetter<Double> temperature,
                        Temperature.Trait trait, ValueGetter<Double> maxEffect, ValueGetter<Double> maxTemp, ValueGetter<Double> minTemp,
                        NegatableList<EntityRequirement> entityRequirement, AttributeModifierMap attributeModifiers,
                        Map<ResourceLocation, ValueGetter<Double>> immuneTempModifiers, ValueGetter<Boolean> hideIfUnmet, NegatableList<String> requiredMods)
    {
        super(requiredMods);
        this.item = item;
        this.slots = slots;
        this.temperature = temperature;
        this.trait = trait;
        this.maxEffect = maxEffect;
        this.maxTemp = maxTemp;
        this.minTemp = minTemp;
        this.entityRequirement = entityRequirement;
        this.attributeModifiers = attributeModifiers;
        this.immuneTempModifiers = immuneTempModifiers;
        this.hideIfUnmet = hideIfUnmet;
    }

    public ItemTempData(NegatableList<ItemRequirement> item, List<Either<IntegerBounds, SlotType>> slots, ValueGetter<Double> temperature,
                        Temperature.Trait trait, ValueGetter<Double> maxEffect, ValueGetter<Double> maxTemp, ValueGetter<Double> minTemp,
                        NegatableList<EntityRequirement> entityRequirement, AttributeModifierMap attributeModifiers,
                        Map<ResourceLocation, ValueGetter<Double>> immuneTempModifiers, ValueGetter<Boolean> hideIfUnmet)
    {
        this(item, slots, temperature, trait, maxEffect, maxTemp, minTemp, entityRequirement, attributeModifiers, immuneTempModifiers, hideIfUnmet, new NegatableList<>());
    }

    public static final Codec<ItemTempData> CODEC = createCodec(RecordCodecBuilder.create(instance -> instance.group(
            NegatableList.codec(ItemRequirement.CODEC).optionalFieldOf("item", new NegatableList<>()).forGetter(ItemTempData::item),
            Codec.either(IntegerBounds.CODEC, SlotType.CODEC).listOf().fieldOf("slots").forGetter(ItemTempData::slots),
            ValueGetter.fieldCodec("temperature", ExtraCodecs.DOUBLE, 0.0).forGetter(ItemTempData::temperature),
            Temperature.Trait.CODEC.optionalFieldOf("trait", Temperature.Trait.WORLD).forGetter(ItemTempData::trait),
            ValueGetter.optionalFieldCodec("max_effect", ExtraCodecs.DOUBLE, Double.POSITIVE_INFINITY).forGetter(ItemTempData::maxEffect),
            ValueGetter.optionalFieldCodec("max_temp", ExtraCodecs.DOUBLE, Double.POSITIVE_INFINITY).forGetter(ItemTempData::maxTemp),
            ValueGetter.optionalFieldCodec("min_temp", ExtraCodecs.DOUBLE, Double.NEGATIVE_INFINITY).forGetter(ItemTempData::minTemp),
            NegatableList.codec(EntityRequirement.getCodec()).optionalFieldOf("entity", new NegatableList<>()).forGetter(ItemTempData::entityRequirement),
            AttributeModifierMap.CODEC.optionalFieldOf("attributes", new AttributeModifierMap()).forGetter(ItemTempData::attributeModifiers),
            Codec.unboundedMap(ResourceLocation.CODEC, ValueGetter.codec(ExtraCodecs.DOUBLE, 0.0)).optionalFieldOf("immune_temp_modifiers", new HashMap<>()).forGetter(ItemTempData::immuneTempModifiers),
            ValueGetter.optionalFieldCodec("hide_if_unmet", Codec.BOOL, false).forGetter(ItemTempData::hideIfUnmet)
    ).apply(instance, ItemTempData::new)));

    /**
     * Format: {@code ["item_id", temperature, "slots", "trait", *"{nbt}", *maxEffect, *hideIfUnmet]}
     */
    public static final Codec<ItemTempData> TOML_CODEC = TomlCodec.create(instance -> instance.group(
            TomlCodec.element(ConfigHelper.ITEM_LIST_CODEC, "item_id").forGetter(data -> RegistryList.merge(data.item(), ItemRequirement::ids)),
            TomlCodec.element(ValueGetter.codec(ExtraCodecs.DOUBLE, 0.0), "temperature").forGetter(ItemTempData::temperature),
            TomlCodec.element(TomlCodec.commaSeparated(SlotType.CODEC), "slots").forGetter(data -> data.slots().stream().flatMap(slot -> slot.right().stream()).toList()),
            TomlCodec.element(Temperature.Trait.CODEC, "trait").forGetter(ItemTempData::trait),
            TomlCodec.optionalElement(NbtRequirement.TOML_CODEC, "nbt", NbtRequirement.NONE).forGetter(data -> data.item().first().map(ItemRequirement::nbt).orElse(NbtRequirement.NONE)),
            TomlCodec.optionalElement(ValueGetter.codec(ExtraCodecs.DOUBLE, Double.POSITIVE_INFINITY), "max_effect", ValueGetter.constant(Double.POSITIVE_INFINITY)).forGetter(ItemTempData::maxEffect),
            TomlCodec.optionalElement(ValueGetter.codec(Codec.BOOL, false), "hide_if_unmet", ValueGetter.constant(false)).forGetter(ItemTempData::hideIfUnmet)
    ).apply(instance, (items, temperature, slots, trait, nbt, maxEffect, hideIfUnmet) ->
            new ItemTempData(new NegatableList<>(new ItemRequirement(items, nbt)), slots.stream().map(Either::<IntegerBounds, SlotType>right).toList(),
                             temperature, trait, maxEffect, ValueGetter.constant(Double.POSITIVE_INFINITY), ValueGetter.constant(Double.NEGATIVE_INFINITY),
                             new NegatableList<>(), new AttributeModifierMap(), new HashMap<>(), hideIfUnmet)));

    public NegatableList<ItemRequirement> item()
    {   return item;
    }
    public List<Either<IntegerBounds, SlotType>> slots()
    {   return slots;
    }
    public ValueGetter<Double> temperature()
    {   return temperature;
    }
    public double getTemperature(Entity entity, ItemStack item)
    {   return temperature.get(Map.of("entity", entity, "item", item));
    }
    public Temperature.Trait trait()
    {   return trait;
    }
    public ValueGetter<Double> maxEffect()
    {   return maxEffect;
    }
    public double maxEffect(ItemStack stack, Entity entity)
    {   return maxEffect.get(Map.of("item", stack, "entity", entity));
    }
    public ValueGetter<Double> maxTemp()
    {   return maxTemp;
    }
    public double maxTemp(ItemStack stack, Entity entity)
    {   return maxTemp.get(Map.of("item", stack, "entity", entity));
    }
    public ValueGetter<Double> minTemp()
    {   return minTemp;
    }
    public double minTemp(ItemStack stack, Entity entity)
    {   return minTemp.get(Map.of("item", stack, "entity", entity));
    }
    public NegatableList<EntityRequirement> entityRequirement()
    {   return entityRequirement;
    }
    public AttributeModifierMap attributeModifiers()
    {   return attributeModifiers;
    }
    public Map<ResourceLocation, ValueGetter<Double>> immuneTempModifiers()
    {   return immuneTempModifiers;
    }
    public Map<ResourceLocation, Double> immuneTempModifiers(ItemStack stack, Entity entity)
    {
        Map<ResourceLocation, Double> result = new HashMap<>();
        for (Map.Entry<ResourceLocation, ValueGetter<Double>> entry : immuneTempModifiers.entrySet())
        {   result.put(entry.getKey(), entry.getValue().get(Map.of("item", stack, "entity", entity)));
        }
        return result;
    }
    public ValueGetter<Boolean> hideIfUnmet()
    {   return hideIfUnmet;
    }
    public boolean hideIfUnmet(ItemStack stack, Entity entity)
    {   return hideIfUnmet.get(Map.of("item", stack, "entity", entity));
    }

    @Override
    public boolean test(Entity entity)
    {   return entityRequirement.test(rq -> rq.test(entity));
    }

    @Override
    public boolean test(ItemStack stack)
    {   return item.test(rq -> rq.test(stack, true));
    }

    public boolean test(Entity entity, ItemStack stack, int slot, @Nullable EquipmentSlot equipmentSlot)
    {   return test(entity) && test(stack) && test(slot, equipmentSlot);
    }

    public boolean test(Entity entity, ItemStack stack, SlotType slot)
    {
        if (!this.test(entity) || !this.item().test(rq -> rq.test(stack, true)))
        {   return false;
        }
        for (int i = 0; i < this.slots().size(); i++)
        {
            Optional<SlotType> slotType = this.slots().get(i).right();
            if (slotType.isPresent() && slotType.get().equals(slot))
            {   return true;
            }
        }
        return false;
    }

    public boolean test(int slot, @Nullable EquipmentSlot equipmentSlot)
    {
        if (slot == -1 && equipmentSlot == null)
        {   return true;
        }
        for (Either<IntegerBounds, SlotType> either : slots)
        {
            if (either.left().isPresent())
            {
                if (slot != -1 && either.left().get().test(slot))
                {   return true;
                }
            }
            else if (either.right().isPresent())
            {
                if (equipmentSlot != null && either.right().get().matches(equipmentSlot)
                || slot != -1 && either.right().get().matches(slot))
                {   return true;
                }
            }
        }
        return false;
    }

    public String getSlotRangeName()
    {
        if (slots.size() != 1 || slots.get(0).left().isPresent())
        {   return "";
        }
        return slots.get(0).right().get().getSerializedName();
    }

    @Override
    public Codec<ItemTempData> getCodec()
    {   return CODEC;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        ItemTempData that = (ItemTempData) obj;
        return super.equals(obj)
            && temperature == that.temperature
            && item.equals(that.item)
            && slots.equals(that.slots)
            && trait.equals(that.trait)
            && maxEffect.equals(that.maxEffect)
            && entityRequirement.equals(that.entityRequirement)
            && attributeModifiers.equals(that.attributeModifiers)
            && immuneTempModifiers.equals(that.immuneTempModifiers)
            && hideIfUnmet == that.hideIfUnmet;
    }

    public enum SlotType implements StringRepresentable
    {
        HEAD("head", List.of(Either.right(EquipmentSlot.HEAD))),
        CHEST("chest", List.of(Either.right(EquipmentSlot.CHEST))),
        LEGS("legs", List.of(Either.right(EquipmentSlot.LEGS))),
        FEET("feet", List.of(Either.right(EquipmentSlot.FEET))),
        INVENTORY("inventory", List.of(Either.left(IntegerBounds.NONE))),
        HOTBAR("hotbar", List.of(Either.left(new IntegerBounds(0, 8)))),
        CURIO("curio", List.of()),
        HAND("hand", List.of(Either.right(EquipmentSlot.MAINHAND), Either.right(EquipmentSlot.OFFHAND)));

        public static final Codec<SlotType> CODEC = ExtraCodecs.enumIgnoreCase(values());

        private final String name;
        private final List<Either<IntegerBounds, EquipmentSlot>> slots;

        SlotType(String name, List<Either<IntegerBounds, EquipmentSlot>> slots)
        {   this.name = name;
            this.slots = slots;
        }

        public List<Either<IntegerBounds, EquipmentSlot>> getSlots()
        {   return slots;
        }

        public boolean matches(int slotId)
        {
            for (int i = 0; i < slots.size(); i++)
            {
                Either<IntegerBounds, EquipmentSlot> either = slots.get(i);
                if (either.left().isPresent() && either.left().get().test(slotId))
                {   return true;
                }
            }
            return false;
        }

        public boolean matches(EquipmentSlot slot)
        {
            for (int i = 0; i < slots.size(); i++)
            {
                Either<IntegerBounds, EquipmentSlot> either = slots.get(i);
                if (either.right().isPresent() && either.right().get().equals(slot))
                {   return true;
                }
            }
            return false;
        }

        @Override
        public String getSerializedName()
        {   return name;
        }

        public String getFormattedName()
        {   return new TranslatableComponent(String.format("tooltip.cold_sweat.slot_type.%s", this.getSerializedName())).getString();
        }

        public static SlotType byName(String name)
        {   return EnumHelper.byName(values(), name);
        }


        public static SlotType fromEquipment(EquipmentSlot slot)
        {
            return switch (slot)
            {
                case HEAD -> HEAD;
                case CHEST -> CHEST;
                case LEGS -> LEGS;
                case FEET -> FEET;
                default -> HAND;
            };
        }
    }

    @Override
    public ItemTempData setRegistryName(ResourceLocation name)
    {   return this;
    }

    @Nullable
    @Override
    public ResourceLocation getRegistryName()
    {   return null;
    }

    @Override
    public Class<ItemTempData> getRegistryType()
    {   return ItemTempData.class;
    }
}
