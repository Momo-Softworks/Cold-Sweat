package com.momosoftworks.coldsweat.api.insulation;

import com.mojang.serialization.Codec;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulationTypeData;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.util.serialization.EnumHelper;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.NumberNBT;
import net.minecraft.nbt.INBT;
import net.minecraft.util.ResourceLocation;
import com.momosoftworks.coldsweat.util.serialization.StringRepresentable;

import java.util.Objects;
import java.util.Optional;

/**
 * An instance of a {@link ConfiguredInsulation} on an item, with its own NBT
 */
public class Insulation
{
    private ConfiguredInsulation configuration;
    private final CompoundNBT nbt;

    Insulation(ConfiguredInsulation configuration, CompoundNBT nbt)
    {
        this.configuration = configuration;
        this.nbt = nbt;
    }

    public CompoundNBT save()
    {
        CompoundNBT tag = new CompoundNBT();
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

    public ResourceLocation getTypeId()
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

    public CompoundNBT getNBT()
    {   return nbt;
    }

    /**
     * @return The NBT value for the given key, falling through from this instance, to its configuration, to its type's defaults
     */
    public INBT get(String key)
    {   return nbt.contains(key) ? nbt.get(key) : configuration.get(key);
    }

    public boolean contains(String key)
    {   return get(key) != null;
    }

    public double getDouble(String key)
    {   return get(key) instanceof NumberNBT ? ((NumberNBT) get(key)).getAsDouble() : 0;
    }

    public int getInt(String key)
    {   return get(key) instanceof NumberNBT ? ((NumberNBT) get(key)).getAsInt() : 0;
    }

    public boolean getBoolean(String key)
    {   return get(key) instanceof NumberNBT && ((NumberNBT) get(key)).getAsByte() != 0;
    }

    public String getString(String key)
    {   INBT tag = get(key);
        return tag != null ? tag.getAsString() : "";
    }

    /**
     * @return A copy of this instance's NBT merged with all fallback values from its configuration and type, with this instance's values taking priority
     */
    public CompoundNBT getMergedNBT()
    {
        CompoundNBT merged = configuration.getMergedNBT();
        merged.merge(nbt);
        return merged;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        return obj instanceof Insulation
            && this.getTypeId().equals(((Insulation) obj).getTypeId())
            && this.getAmount() == ((Insulation) obj).getAmount()
            && nbt.equals(((Insulation) obj).nbt);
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

        @Override
        public String getSerializedName()
        {   return name;
        }

        public static Slot byName(String name)
        {   return EnumHelper.byName(values(), name);
        }
    }
}
