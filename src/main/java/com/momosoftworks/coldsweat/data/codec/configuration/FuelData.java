package com.momosoftworks.coldsweat.data.codec.configuration;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.RequirementHolder;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.NbtRequirement;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.RegistryList;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import com.momosoftworks.coldsweat.util.serialization.EnumHelper;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraftforge.registries.IForgeRegistryEntry;
import net.minecraft.world.item.ItemStack;

import java.util.*;

public class FuelData extends ConfigData implements RequirementHolder, IForgeRegistryEntry<FuelData>
{
    final NegatableList<ItemRequirement> item;
    final FuelType type;
    final ValueGetter<Integer> fuel;

    public FuelData(NegatableList<ItemRequirement> item, FuelType type, ValueGetter<Integer> fuel, NegatableList<String> requiredMods)
    {
        super(requiredMods);
        this.type = type;
        this.fuel = fuel;
        this.item = item;
    }

    public FuelData(NegatableList<ItemRequirement> item, FuelType type, ValueGetter<Integer> fuel)
    {   this(item, type, fuel, new NegatableList<>());
    }

    public static final Codec<FuelData> CODEC = createCodec(RecordCodecBuilder.create(instance -> instance.group(
            NegatableList.codec(ItemRequirement.CODEC).optionalFieldOf("item", new NegatableList<>()).forGetter(FuelData::item),
            FuelType.CODEC.fieldOf("type").forGetter(FuelData::fuelType),
            ValueGetter.fieldCodec("fuel", Codec.INT, 0).forGetter(FuelData::fuel)
    ).apply(instance, FuelData::new)));

    /**
     * Format: {@code ["item_id", amount, *"{nbt}"]}
     */
    public static Codec<FuelData> tomlCodec(FuelType fuelType)
    {
        return TomlCodec.create(instance -> instance.group(
                TomlCodec.element(ConfigHelper.ITEM_LIST_CODEC, "item_id").forGetter(data -> RegistryList.merge(data.item(), ItemRequirement::ids)),
                TomlCodec.element(ValueGetter.codec(Codec.INT, 0), "amount").forGetter(FuelData::fuel),
                TomlCodec.optionalElement(NbtRequirement.TOML_CODEC, "nbt", NbtRequirement.NONE).forGetter(data -> data.item().first().map(ItemRequirement::nbt).orElse(NbtRequirement.NONE))
        ).apply(instance, (items, fuel, nbt) -> new FuelData(new NegatableList<>(new ItemRequirement(items, nbt)), fuelType, fuel)));
    }

    public NegatableList<ItemRequirement> item()
    {   return item;
    }
    public FuelType fuelType()
    {   return type;
    }
    public ValueGetter<Integer> fuel()
    {   return fuel;
    }
    public int fuel(ItemStack stack)
    {   return fuel.get(Map.of("item", stack));
    }

    @Override
    public boolean test(ItemStack stack)
    {   return item.test(req -> req.test(stack, true));
    }

    @Override
    public Codec<FuelData> getCodec()
    {   return CODEC;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        FuelData that = (FuelData) obj;
        return super.equals(obj)
            && fuel.equals(that.fuel)
            && item.equals(that.item);
    }

    public enum FuelType implements StringRepresentable
    {
        BOILER("boiler"),
        ICEBOX("icebox"),
        HEARTH("hearth"),
        SOUL_LAMP("soulspring_lamp");

        public static Codec<FuelType> CODEC = ExtraCodecs.enumIgnoreCase(values());

        private final String name;

        FuelType(String name)
        {   this.name = name;
        }

        @Override
        public String getSerializedName()
        {   return name;
        }

        public MutableComponent getStylizedName()
        {   return new TranslatableComponent("cold_sweat.config.fuel.type." + name);
        }

        // Negative values are cold fuel in the hearth
        public boolean isCold(int fuel)
        {   return this == ICEBOX || this == HEARTH && fuel < 0;
        }

        public static FuelType byName(String name)
        {   return EnumHelper.byName(values(), name);
        }
    }

    @Override
    public FuelData setRegistryName(ResourceLocation name)
    {
        return null;
    }

    @Override
    public ResourceLocation getRegistryName()
    {
        return null;
    }

    @Override
    public Class<FuelData> getRegistryType()
    {
        return FuelData.class;
    }
}
