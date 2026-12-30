package com.momosoftworks.coldsweat.api.insulation;

import net.minecraft.nbt.NbtAccounter;
import com.mojang.serialization.Codec;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulationTypeData;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.util.serialization.EnumHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;
import io.netty.buffer.ByteBuf;

import java.util.Objects;
import java.util.Optional;

/**
 * An instance of a {@link ConfiguredInsulation} on an item, with its own NBT
 */
public class Insulation
{
    private ConfiguredInsulation configuration;
    private final CompoundTag nbt;

    Insulation(ConfiguredInsulation configuration, CompoundTag nbt)
    {
        this.configuration = configuration;
        this.nbt = nbt;
    }

    public CompoundTag save()
    {
        CompoundTag tag = new CompoundTag();
        tag.putString("type", this.getTypeId().toString());
        if (!nbt.isEmpty())
        {   tag.put("data", nbt.copy());
        }
        return tag;
    }

    public void setConfiguration(ConfiguredInsulation configuration)
    {   this.configuration = configuration;
    }

    /**
     * @return A copy of this instance with a different amount, sharing the same NBT
     */
    public Insulation withAmount(double amount)
    {   return new Insulation(configuration.withAmount(amount), nbt);
    }

    public Identifier getTypeId()
    {   return configuration.getTypeId();
    }

    public Optional<InsulationTypeData> getType()
    {   return configuration.getType();
    }

    /**
     * @return True if this insulation's icon is shown in tooltips
     */
    public boolean isRendered()
    {   return configuration.isRendered();
    }

    public double getAmount()
    {   return configuration.getAmount();
    }

    /**
     * @return The configured insulation this is an instance of
     */
    public ConfiguredInsulation getConfiguration()
    {   return configuration;
    }

    /**
     * @return The insulator providing this insulation
     */
    public InsulatorData getInsulatorParent()
    {   return configuration.getInsulatorParent();
    }

    public CompoundTag getNBT()
    {   return nbt;
    }

    /**
     * @return The NBT value for the given key, falling through from this instance, to its configuration, to its type's defaults
     */
    public Tag get(String key)
    {   return nbt.contains(key) ? nbt.get(key) : configuration.get(key);
    }

    public boolean contains(String key)
    {   return get(key) != null;
    }

    public double getDouble(String key)
    {   return get(key) instanceof NumericTag num ? num.doubleValue() : 0;
    }

    public int getInt(String key)
    {   return get(key) instanceof NumericTag num ? num.intValue() : 0;
    }

    public boolean getBoolean(String key)
    {   return get(key) instanceof NumericTag num && num.byteValue() != 0;
    }

    public String getString(String key)
    {   Tag tag = get(key);
        return tag != null ? tag.asString().orElseGet(tag::toString) : "";
    }

    /**
     * @return A copy of this instance's NBT merged with all fallback values from its configuration and type, with this instance's values taking priority
     */
    public CompoundTag getMergedNBT()
    {
        CompoundTag merged = configuration.getMergedNBT();
        merged.merge(nbt);
        return merged;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        return obj instanceof Insulation other
            && this.getTypeId().equals(other.getTypeId())
            && this.getAmount() == other.getAmount()
            && nbt.equals(other.nbt);
    }

    @Override
    public int hashCode()
    {   return Objects.hash(this.getTypeId(), this.getAmount(), nbt);
    }

    @Override
    public String toString()
    {   return "Insulation{type=" + this.getTypeId() + ", amount=" + this.getAmount() + ", nbt=" + nbt + "}";
    }

    public enum Slot implements StringRepresentable
    {
        ITEM("item"),
        CURIO("curio"),
        ARMOR("armor");

        final String name;

        Slot(String name)
        {   this.name = name;
        }

        public static final Codec<Slot> CODEC = ExtraCodecs.enumIgnoreCase(values());
        public static final StreamCodec<ByteBuf, Slot> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC, NbtAccounter::defaultQuota);

        @Override
        public String getSerializedName()
        {   return name;
        }

        public static Slot byName(String name)
        {   return EnumHelper.byName(values(), name);
        }
    }
}
