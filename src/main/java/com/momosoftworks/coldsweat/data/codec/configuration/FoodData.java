package com.momosoftworks.coldsweat.data.codec.configuration;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.api.temperature.modifier.TempModifier;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.RequirementHolder;
import com.momosoftworks.coldsweat.data.codec.requirement.EntityRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.NbtRequirement;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.RegistryList;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.IForgeRegistryEntry;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

public class FoodData extends ConfigData implements RequirementHolder, IForgeRegistryEntry<FoodData>
{
    final NegatableList<ItemRequirement> item;
    final ValueGetter<Double> temperature;
    final ValueGetter<Integer> duration;
    final ValueGetter<Integer> stackLimit;
    final NegatableList<EntityRequirement> entityRequirement;
    final Map<Temperature.Trait, List<TempModifier.Factory>> modifiers;

    public FoodData(NegatableList<ItemRequirement> item, ValueGetter<Double> temperature, ValueGetter<Integer> duration, ValueGetter<Integer> stackLimit,
                    NegatableList<EntityRequirement> entityRequirement, Map<Temperature.Trait, List<TempModifier.Factory>> modifiers, NegatableList<String> requiredMods)
    {
        super(requiredMods);
        this.temperature = temperature;
        this.item = item;
        this.duration = duration;
        this.stackLimit = stackLimit;
        this.entityRequirement = entityRequirement;
        this.modifiers = modifiers;
    }

    public FoodData(NegatableList<ItemRequirement> item, ValueGetter<Double> temperature, ValueGetter<Integer> duration, ValueGetter<Integer> stackLimit,
                    NegatableList<EntityRequirement> entityRequirement, Map<Temperature.Trait, List<TempModifier.Factory>> modifiers)
    {
        this(item, temperature, duration, stackLimit, entityRequirement, modifiers, new NegatableList<>());
    }

    public static final Codec<FoodData> CODEC = createCodec(RecordCodecBuilder.create(instance -> instance.group(
            NegatableList.codec(ItemRequirement.CODEC).optionalFieldOf("item", new NegatableList<>()).forGetter(FoodData::item),
            ValueGetter.optionalFieldCodec("temperature", ExtraCodecs.DOUBLE, 0.0).forGetter(FoodData::temperature),
            ValueGetter.optionalFieldCodec("duration", Codec.INT, 0).forGetter(FoodData::duration),
            ValueGetter.optionalFieldCodec("stack_limit", Codec.INT, 1).forGetter(FoodData::stackLimit),
            NegatableList.codec(EntityRequirement.getCodec()).optionalFieldOf("entity", new NegatableList<>()).forGetter(FoodData::entityRequirement),
            Codec.unboundedMap(Temperature.Trait.CODEC, TempModifier.Factory.CODEC.listOf()).optionalFieldOf("temp_modifiers", Map.of()).forGetter(FoodData::modifiers)
    ).apply(instance, FoodData::new)));

    /**
     * Format: {@code ["item_id", temperature, *"{nbt}", *duration, *stackLimit]}
     */
    public static final Codec<FoodData> TOML_CODEC = TomlCodec.create(instance -> instance.group(
            TomlCodec.element(ConfigHelper.ITEM_LIST_CODEC, "item_id").forGetter(data -> RegistryList.merge(data.item(), ItemRequirement::ids)),
            TomlCodec.element(ValueGetter.codec(ExtraCodecs.DOUBLE, 0.0), "temperature").forGetter(FoodData::temperature),
            TomlCodec.optionalElement(NbtRequirement.TOML_CODEC, "nbt", NbtRequirement.NONE).forGetter(data -> data.item().first().map(ItemRequirement::nbt).orElse(NbtRequirement.NONE)),
            TomlCodec.optionalElement(ValueGetter.codec(Codec.INT, 0), "duration", ValueGetter.constant(0)).forGetter(FoodData::duration),
            TomlCodec.optionalElement(ValueGetter.codec(Codec.INT, 1), "stack_limit", ValueGetter.constant(1)).forGetter(FoodData::stackLimit)
    ).apply(instance, (items, temperature, nbt, duration, stackLimit) ->
            new FoodData(new NegatableList<>(new ItemRequirement(items, nbt)), temperature, duration, stackLimit, new NegatableList<>(), Map.of())));

    public NegatableList<ItemRequirement> item()
    {   return item;
    }
    public ValueGetter<Double> temperature()
    {   return temperature;
    }
    public double temperature(ItemStack item, Entity entity)
    {   return temperature.get(Map.of("entity", entity, "item", item));
    }
    public ValueGetter<Integer> duration()
    {   return duration;
    }
    public int duration(ItemStack item, Entity entity)
    {   return duration.get(Map.of("entity", entity, "item", item));
    }
    public ValueGetter<Integer> stackLimit()
    {   return stackLimit;
    }
    public int stackLimit(ItemStack item, Entity entity)
    {   return stackLimit.get(Map.of("entity", entity, "item", item));
    }
    public NegatableList<EntityRequirement> entityRequirement()
    {   return entityRequirement;
    }
    public Map<Temperature.Trait, List<TempModifier.Factory>> modifiers()
    {   return modifiers;
    }

    @Override
    public boolean test(ItemStack stack)
    {   return item.test(req -> req.test(stack, true));
    }

    @Override
    public boolean test(Entity entity)
    {   return entityRequirement.test(req -> req.test(entity));
    }

    @Override
    public Codec<FoodData> getCodec()
    {   return CODEC;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        FoodData that = (FoodData) obj;
        return super.equals(obj)
            && item.equals(that.item)
            && temperature.equals(that.temperature)
            && duration.equals(that.duration)
            && stackLimit.equals(that.stackLimit)
            && entityRequirement.equals(that.entityRequirement)
            && modifiers.equals(that.modifiers);
    }

    @Override
    public FoodData setRegistryName(ResourceLocation name)
    {
        return null;
    }

    @Nullable
    @Override
    public ResourceLocation getRegistryName()
    {
        return null;
    }

    @Override
    public Class<FoodData> getRegistryType()
    {
        return null;
    }
}
