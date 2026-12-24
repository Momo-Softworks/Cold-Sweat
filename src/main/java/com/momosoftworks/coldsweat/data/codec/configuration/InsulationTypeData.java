package com.momosoftworks.coldsweat.data.codec.configuration;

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
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.util.*;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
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
    final CompoundTag nbt;
    final Map<Attribute, List<Modifier>> attributeModifiers;
    final Map<ResourceLocation, ValueGetter<Double>> immuneTempModifiers;
    final Map<DamageTypeKey, ValueGetter<Double>> damageMultipliers;
    @Nullable
    ResourceLocation id;

    public InsulationTypeData(int tooltipOrder, boolean render, CompoundTag nbt, Map<Attribute, List<Modifier>> attributeModifiers,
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

    public InsulationTypeData(int tooltipOrder, boolean render, CompoundTag nbt, Map<Attribute, List<Modifier>> attributeModifiers,
                              Map<ResourceLocation, ValueGetter<Double>> immuneTempModifiers, Map<DamageTypeKey, ValueGetter<Double>> damageMultipliers)
    {   this(tooltipOrder, render, nbt, attributeModifiers, immuneTempModifiers, damageMultipliers, new NegatableList<>());
    }

    private static final Codec<Map<Attribute, List<Modifier>>> ATTRIBUTE_MODIFIERS_CODEC =
            ExtraCodecs.orElseLogged(Codec.unboundedMap(AttributeCodecs.ATTRIBUTE_CODEC, Modifier.CODEC.listOf()), "attribute modifiers", Map.of());

    public static final Codec<InsulationTypeData> CODEC = createCodec(RecordCodecBuilder.create(instance -> instance.group(
        ExtraCodecs.NAMESPACED_ID.optionalFieldOf("id").forGetter(type -> Optional.ofNullable(type.id)),
        Codec.INT.optionalFieldOf("tooltip_order", 0).forGetter(InsulationTypeData::tooltipOrder),
        ExtraCodecs.strictOptionalField(Codec.BOOL.xmap(Optional::of, Optional::get), "render", Optional.<Boolean>empty()).forGetter(type -> Optional.of(type.render)),
        CompoundTag.CODEC.optionalFieldOf("nbt", new CompoundTag()).forGetter(InsulationTypeData::nbt),
        ATTRIBUTE_MODIFIERS_CODEC.optionalFieldOf("attribute_modifiers", Map.of()).forGetter(InsulationTypeData::attributeModifiers),
        ExtraCodecs.strictOptionalField(Codec.unboundedMap(ResourceLocation.CODEC, ValueGetter.codec(ExtraCodecs.DOUBLE, 0.0)), "immune_temp_modifiers", Map.of()).forGetter(InsulationTypeData::immuneTempModifiers),
        ExtraCodecs.strictOptionalField(Codec.unboundedMap(DamageTypeKey.CODEC, ValueGetter.codec(ExtraCodecs.DOUBLE, 1.0)), "damage_multipliers", Map.of()).forGetter(InsulationTypeData::damageMultipliers)
    ).apply(instance, (id, tooltipOrder, render, nbt, attributeModifiers, immuneTempModifiers, damageMultipliers) ->
    {
        InsulationTypeData type = new InsulationTypeData(tooltipOrder, render.orElse(id.isEmpty()), nbt, attributeModifiers, immuneTempModifiers, damageMultipliers);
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
            holder -> holder.isDirect() ? Either.right(holder.get().value()) : Either.left(holder.key().location()));

    public int tooltipOrder()
    {   return tooltipOrder;
    }

    public boolean render()
    {   return render;
    }

    public CompoundTag nbt()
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

    public CompoundTag createDefaultData()
    {   return nbt.copy();
    }

    public CompoundTag mergeDefaultData(CompoundTag storedData)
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
            ResourceLocation id = type.holder().map(RegistryHelper::getKey).orElse(type.id());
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
    {   return OptionalHolder.lookup(resourceKey(id), key -> get(key.location()).map(Holder::direct));
    }

    /**
     * @param type Must have an ID
     * @return A holder for a type defined inline
     */
    public static OptionalHolder<InsulationTypeData> directHolder(InsulationTypeData type)
    {   return OptionalHolder.direct(resourceKey(Objects.requireNonNull(type.id(), "Inline insulation types must have an ID")), type);
    }

    private static ResourceKey<InsulationTypeData> resourceKey(ResourceLocation id)
    {   return ResourceKey.create(ModRegistries.INSULATION_TYPE_DATA.key(), id);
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
     * Damage types don't have registry IDs or tags in this version, so the ones from later versions are mapped to the equivalent damage sources
     */
    public record DamageTypeKey(ResourceLocation id, boolean isTag)
    {
        private static final Map<String, String> RENAMED_IDS = Map.of(
                "anvil", "falling_anvil",
                "mob", "mob_attack",
                "player", "player_attack",
                "explosion.player", "player_explosion");

        private static final Map<String, Predicate<DamageSource>> TAGS = Map.ofEntries(
                Map.entry("is_fire", DamageSource::isFire),
                Map.entry("is_fall", DamageSource::isFall),
                Map.entry("is_projectile", DamageSource::isProjectile),
                Map.entry("is_explosion", DamageSource::isExplosion),
                Map.entry("is_freezing", damage -> damage == DamageSource.FREEZE),
                Map.entry("is_drowning", damage -> damage == DamageSource.DROWN),
                Map.entry("is_lightning", damage -> damage == DamageSource.LIGHTNING_BOLT),
                Map.entry("damages_helmet", DamageSource::isDamageHelmet),
                Map.entry("witch_resistant_to", DamageSource::isMagic),
                Map.entry("bypasses_armor", DamageSource::isBypassArmor),
                Map.entry("bypasses_effects", DamageSource::isBypassMagic),
                Map.entry("bypasses_enchantments", DamageSource::isBypassEnchantments),
                Map.entry("bypasses_invulnerability", DamageSource::isBypassInvul));

        public static final Codec<DamageTypeKey> CODEC = Codec.STRING.comapFlatMap(
                string -> string.startsWith("#")
                          ? ResourceLocation.read(string.substring(1)).flatMap(id -> id.getNamespace().equals("minecraft") && TAGS.containsKey(id.getPath())
                                                                                     ? DataResult.success(new DamageTypeKey(id, true))
                                                                                     : DataResult.error("Unknown damage type tag: " + id))
                          : ResourceLocation.read(string).map(id -> new DamageTypeKey(id, false)),
                DamageTypeKey::toString);

        public boolean matches(DamageSource damage)
        {
            if (isTag) return TAGS.get(id.getPath()).test(damage);
            String name = damage.getMsgId();
            // "inFire" -> "in_fire"
            String path = RENAMED_IDS.getOrDefault(name, name.replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT));
            return id.equals(ResourceLocation.tryParse(path));
        }

        public MutableComponent getDisplayName()
        {
            String descriptionId = Util.makeDescriptionId(isTag ? "tag.damage_type" : "damage_type", id);
            return Language.getInstance().has(descriptionId) ? Component.translatable(descriptionId) : Component.literal(this.toString());
        }

        @Override
        public String toString()
        {   return (isTag ? "#" : "") + id;
        }
    }

    public record Modifier(AttributeModifier.Operation operation, ValueGetter<Double> value, Optional<String> name)
    {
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
    }
}
