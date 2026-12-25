package com.momosoftworks.coldsweat.data.codec.configuration;

import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.util.serialization.MapBuilder;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.util.text.StringTextComponent;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.util.serialization.OptionalHolder;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.util.*;
import net.minecraft.util.text.LanguageMap;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.text.IFormattableTextComponent;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.DamageSource;
import net.minecraft.entity.ai.attributes.Attribute;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Predicate;

public class InsulationTypeData extends ConfigData
{
    public static final String SOURCE_ENTITY = "entity";
    public static final String SOURCE_ARMOR = "armor";
    public static final String SOURCE_ITEM = "item";
    public static final String SOURCE_DATA = "data";

    final int tooltipOrder;
    final boolean render;
    final CompoundNBT nbt;
    final Map<Attribute, List<Modifier>> attributeModifiers;
    final Map<ResourceLocation, ValueGetter<Double>> immuneTempModifiers;
    final Map<DamageTypeKey, ValueGetter<Double>> damageMultipliers;
    @Nullable
    ResourceLocation id;

    public InsulationTypeData(int tooltipOrder, boolean render, CompoundNBT nbt, Map<Attribute, List<Modifier>> attributeModifiers,
                              Map<ResourceLocation, ValueGetter<Double>> immuneTempModifiers, Map<DamageTypeKey, ValueGetter<Double>> damageMultipliers,
                              NegatableList<String> requiredMods)
    {
        super(requiredMods);
        this.tooltipOrder = tooltipOrder;
        this.render = render;
        this.nbt = nbt;
        this.attributeModifiers = attributeModifiers;
        this.immuneTempModifiers = immuneTempModifiers;
        this.damageMultipliers = damageMultipliers;
    }

    public InsulationTypeData(int tooltipOrder, boolean render, CompoundNBT nbt, Map<Attribute, List<Modifier>> attributeModifiers,
                              Map<ResourceLocation, ValueGetter<Double>> immuneTempModifiers, Map<DamageTypeKey, ValueGetter<Double>> damageMultipliers)
    {   this(tooltipOrder, render, nbt, attributeModifiers, immuneTempModifiers, damageMultipliers, new NegatableList<>());
    }

    private static final Codec<Map<Attribute, List<Modifier>>> ATTRIBUTE_MODIFIERS_CODEC =
            ExtraCodecs.orElseLogged(Codec.unboundedMap(AttributeCodecs.ATTRIBUTE_CODEC, Modifier.CODEC.listOf()), "attribute modifiers", CSMath.mapOf());

    public static final Codec<InsulationTypeData> CODEC = createCodec(RecordCodecBuilder.create(instance -> instance.group(
        ExtraCodecs.NAMESPACED_ID.optionalFieldOf("id").forGetter(type -> Optional.ofNullable(type.id)),
        Codec.INT.optionalFieldOf("tooltip_order", 0).forGetter(InsulationTypeData::tooltipOrder),
        ExtraCodecs.strictOptionalField(Codec.BOOL.xmap(Optional::of, Optional::get), "render", Optional.<Boolean>empty()).forGetter(type -> Optional.of(type.render)),
        CompoundNBT.CODEC.optionalFieldOf("nbt", new CompoundNBT()).forGetter(InsulationTypeData::nbt),
        ATTRIBUTE_MODIFIERS_CODEC.optionalFieldOf("attribute_modifiers", CSMath.mapOf()).forGetter(InsulationTypeData::attributeModifiers),
        ExtraCodecs.strictOptionalField(Codec.unboundedMap(ResourceLocation.CODEC, ValueGetter.codec(ExtraCodecs.DOUBLE, 0.0)), "immune_temp_modifiers", CSMath.mapOf()).forGetter(InsulationTypeData::immuneTempModifiers),
        ExtraCodecs.strictOptionalField(Codec.unboundedMap(DamageTypeKey.CODEC, ValueGetter.codec(ExtraCodecs.DOUBLE, 1.0)), "damage_multipliers", CSMath.mapOf()).forGetter(InsulationTypeData::damageMultipliers)
    ).apply(instance, (id, tooltipOrder, render, nbt, attributeModifiers, immuneTempModifiers, damageMultipliers) ->
    {
        InsulationTypeData type = new InsulationTypeData(tooltipOrder, render.orElse(!id.isPresent()), nbt, attributeModifiers, immuneTempModifiers, damageMultipliers);
        id.ifPresent(type::setId);
        return type;
    })));

    /**
     * A type referenced by ID, or defined inline
     */
    public static final Codec<OptionalHolder<InsulationTypeData>> HOLDER_CODEC = Codec.either(ResourceLocation.CODEC, CODEC).comapFlatMap(
            either -> either.map(id -> DataResult.success(holder(id)),
                                 type -> type.id() != null ? DataResult.success(directHolder(type))
                                                           : DataResult.error("Inline insulation types must have an \"id\" that includes a namespace")),
            holder -> holder.isDirect() ? Either.right(holder.get()) : Either.left(holder.key().location()));

    public int tooltipOrder()
    {   return tooltipOrder;
    }

    public boolean render()
    {   return render;
    }

    public CompoundNBT nbt()
    {   return nbt;
    }

    public Map<Attribute, List<Modifier>> attributeModifiers()
    {   return attributeModifiers;
    }

    public Map<ResourceLocation, ValueGetter<Double>> immuneTempModifiers()
    {   return immuneTempModifiers;
    }

    public Map<DamageTypeKey, ValueGetter<Double>> damageMultipliers()
    {   return damageMultipliers;
    }

    @Nullable
    public ResourceLocation id()
    {   return id;
    }

    public void setId(ResourceLocation id)
    {   this.id = id;
    }

    public CompoundNBT createDefaultData()
    {   return nbt.copy();
    }

    public CompoundNBT mergeDefaultData(CompoundNBT storedData)
    {
        for (String key : nbt.getAllKeys())
        {
            if (!storedData.contains(key))
            {   storedData.put(key, nbt.get(key).copy());
            }
        }
        return storedData;
    }

    public boolean hasDynamicModifiers()
    {
        return attributeModifiers.values().stream()
               .flatMap(Collection::stream)
               .anyMatch(modifier -> modifier.value().type() != ValueGetter.Type.CONSTANT)
            || immuneTempModifiers.values().stream().anyMatch(immunity -> immunity.type() != ValueGetter.Type.CONSTANT)
            || damageMultipliers.values().stream().anyMatch(multiplier -> multiplier.type() != ValueGetter.Type.CONSTANT);
    }

    /**
     * @param instanceKey Uniquely identifies the instance on its wearer, for stable modifier UUIDs
     */
    public AttributeModifierMap getAttributeModifiers(Map<String, Object> sources, double amount, String instanceKey)
    {
        AttributeModifierMap modifiers = new AttributeModifierMap();
        for (Map.Entry<Attribute, List<Modifier>> entry : attributeModifiers.entrySet())
        {
            Attribute attribute = entry.getKey();
            List<Modifier> list = entry.getValue();
            for (int i = 0; i < list.size(); i++)
            {
                Modifier modifier = list.get(i);
                UUID uuid = createModifierUUID(attribute, i, instanceKey);
                String name = modifier.name().orElseGet(() -> "cold_sweat:insulation/" + id);
                double value = modifier.value().get(sources) * amount;
                modifiers.put(attribute, new AttributeModifier(uuid, name, value, modifier.operation()));
            }
        }
        return modifiers;
    }

    public Map<ResourceLocation, Double> getModifierImmunities(Map<String, Object> sources, double amount)
    {
        Map<ResourceLocation, Double> immunities = new HashMap<>();
        immuneTempModifiers.forEach((modifier, immunity) -> immunities.put(modifier, immunity.get(sources) * amount));
        return immunities;
    }

    public Map<DamageTypeKey, Double> getDamageMultiplierOffsets(Map<String, Object> sources, double amount)
    {
        Map<DamageTypeKey, Double> offsets = new HashMap<>();
        damageMultipliers.forEach((key, multiplier) -> offsets.put(key, (multiplier.get(sources) - 1) * amount));
        return offsets;
    }

    public double getDamageMultiplierOffset(DamageSource damage, Map<String, Object> sources, double amount)
    {
        double offset = 0;
        for (Map.Entry<DamageTypeKey, ValueGetter<Double>> entry : damageMultipliers.entrySet())
        {
            if (entry.getKey().matches(damage))
            {   offset += (entry.getValue().get(sources) - 1) * amount;
            }
        }
        return offset;
    }

    private UUID createModifierUUID(Attribute attribute, int index, String instanceKey)
    {
        String key = id + "|" + ForgeRegistries.ATTRIBUTES.getKey(attribute) + "|" + index + "|" + instanceKey;
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Makes the registry's insulation types available by ID
     */
    public static void registerTypes(List<ConfigEntry<InsulationTypeData>> entries)
    {
        for (ConfigEntry<InsulationTypeData> entry : entries)
        {
            InsulationTypeData type = entry.loaded().orElse(null);
            if (type == null) continue;
            ResourceLocation id = type.registryId() != null ? type.registryId() : type.id();
            if (id == null)
            {   ColdSweat.LOGGER.error("Skipping insulation type with no ID: {}", type);
                continue;
            }
            type.setId(id);
            ConfigSettings.INSULATION_TYPES.get().putIfAbsent(id, type);
        }
    }

    public static Optional<InsulationTypeData> get(ResourceLocation id)
    {   return Optional.ofNullable(ConfigSettings.INSULATION_TYPES.get().get(id));
    }

    /**
     * @return A holder that looks the type up by ID on every access
     */
    public static OptionalHolder<InsulationTypeData> holder(ResourceLocation id)
    {   return OptionalHolder.lookup(resourceKey(id), key -> get(key.location()));
    }

    /**
     * @param type Must have an ID
     * @return A holder for a type defined inline
     */
    public static OptionalHolder<InsulationTypeData> directHolder(InsulationTypeData type)
    {   return OptionalHolder.direct(resourceKey(Objects.requireNonNull(type.id(), "Inline insulation types must have an ID")), type);
    }

    private static RegistryKey<InsulationTypeData> resourceKey(ResourceLocation id)
    {   return RegistryKey.create(ModRegistries.INSULATION_TYPE_DATA.key(), id);
    }

    @Override
    public Codec<InsulationTypeData> getCodec()
    {   return CODEC;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        InsulationTypeData that = (InsulationTypeData) obj;
        return super.equals(obj)
            && tooltipOrder == that.tooltipOrder
            && render == that.render
            && Objects.equals(id, that.id)
            && nbt.equals(that.nbt)
            && attributeModifiers.equals(that.attributeModifiers)
            && immuneTempModifiers.equals(that.immuneTempModifiers)
            && damageMultipliers.equals(that.damageMultipliers);
    }

    @Override
    public String toString()
    {   return "InsulationTypeData{id=" + id + ", tooltipOrder=" + tooltipOrder + ", render=" + render + ", nbt=" + nbt + ", attributeModifiers=" + attributeModifiers + ", immuneTempModifiers=" + immuneTempModifiers + ", damageMultipliers=" + damageMultipliers + "}";
    }

    /**
     * A damage source, or a flag that damage sources can have (prefixed with "#").<br>
     * Damage types aren't in a registry in this version, so this is the damage source's message ID (i.e. "inFire")
     */
    public static class DamageTypeKey
    {
        private final String name;
        private final boolean isFlag;

        public DamageTypeKey(String name, boolean isFlag)
        {   this.name = name;
            this.isFlag = isFlag;
        }

        public String name()
        {   return name;
        }
        public boolean isFlag()
        {   return isFlag;
        }

        private static final Map<String, Predicate<DamageSource>> FLAGS = MapBuilder.<String, Predicate<DamageSource>>start()
                .put("fire", DamageSource::isFire)
                .put("projectile", DamageSource::isProjectile)
                .put("explosion", DamageSource::isExplosion)
                .put("magic", DamageSource::isMagic)
                .put("bypass_armor", DamageSource::isBypassArmor)
                .put("bypass_magic", DamageSource::isBypassMagic)
                .put("bypass_invul", DamageSource::isBypassInvul)
                .build();

        public static final Codec<DamageTypeKey> CODEC = Codec.STRING.comapFlatMap(
                string ->
                {
                    if (!string.startsWith("#")) return DataResult.success(new DamageTypeKey(string, false));
                    String flag = string.substring(1);
                    return FLAGS.containsKey(flag)
                           ? DataResult.success(new DamageTypeKey(flag, true))
                           : DataResult.error("Unknown damage flag: " + flag);
                },
                DamageTypeKey::toString);

        public boolean matches(DamageSource damage)
        {   return isFlag ? FLAGS.get(name).test(damage) : damage.getMsgId().equals(name);
        }

        public IFormattableTextComponent getDisplayName()
        {
            String descriptionId = (isFlag ? "damage_flag." : "damage_type.") + name;
            return LanguageMap.getInstance().has(descriptionId) ? new TranslationTextComponent(descriptionId) : new StringTextComponent(this.toString());
        }

        @Override
        public String toString()
        {   return (isFlag ? "#" : "") + name;
        }

        @Override
        public boolean equals(Object other)
        {
            if (this == other) return true;
            if (!(other instanceof DamageTypeKey)) return false;
            DamageTypeKey that = (DamageTypeKey) other;
            return name.equals(that.name) && isFlag == that.isFlag;
        }

        @Override
        public int hashCode()
        {   return Objects.hash(name, isFlag);
        }
    }

    public static class Modifier
    {
        private final AttributeModifier.Operation operation;
        private final ValueGetter<Double> value;
        private final Optional<String> name;

        public Modifier(AttributeModifier.Operation operation, ValueGetter<Double> value, Optional<String> name)
        {   this.operation = operation;
            this.value = value;
            this.name = name;
        }

        public AttributeModifier.Operation operation()
        {   return operation;
        }
        public ValueGetter<Double> value()
        {   return value;
        }
        public Optional<String> name()
        {   return name;
        }

        // "amount" is accepted for consistency with insulator attribute modifiers
        private static final MapCodec<ValueGetter<Double>> VALUE_CODEC = Codec.mapEither(
                ValueGetter.fieldCodec("value", ExtraCodecs.DOUBLE, 0d),
                ValueGetter.fieldCodec("amount", ExtraCodecs.DOUBLE, 0d)
        ).xmap(either -> either.map(left -> left, right -> right), Either::left);

        public static final Codec<Modifier> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                AttributeCodecs.OPERATION_CODEC.fieldOf("operation").forGetter(Modifier::operation),
                VALUE_CODEC.forGetter(Modifier::value),
                Codec.STRING.optionalFieldOf("name").forGetter(Modifier::name)
        ).apply(instance, Modifier::new));

        @Override
        public boolean equals(Object other)
        {
            if (this == other) return true;
            if (!(other instanceof Modifier)) return false;
            Modifier that = (Modifier) other;
            return Objects.equals(operation, that.operation) && Objects.equals(value, that.value) && Objects.equals(name, that.name);
        }

        @Override
        public int hashCode()
        {   return Objects.hash(operation, value, name);
        }
    }
}
