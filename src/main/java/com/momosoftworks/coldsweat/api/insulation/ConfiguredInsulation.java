package com.momosoftworks.coldsweat.api.insulation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulationTypeData;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.util.serialization.OptionalHolder;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.INBT;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Objects;
import java.util.Optional;

/**
 * An amount of an {@link InsulationTypeData insulation type} with NBT overrides, as defined by an {@link InsulatorData insulator}.<br>
 * Items hold {@link Insulation} instances of it. Immutable.
 */
public class ConfiguredInsulation
{
    public static final Codec<ConfiguredInsulation> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            InsulationTypeData.HOLDER_CODEC.fieldOf("type").forGetter(ConfiguredInsulation::getTypeHolder),
            ExtraCodecs.DOUBLE.fieldOf("amount").forGetter(ConfiguredInsulation::getAmount),
            CompoundNBT.CODEC.optionalFieldOf("nbt").forGetter(insul -> insul.nbt.isEmpty() ? Optional.empty() : Optional.of(insul.nbt))
    ).apply(instance, (type, amount, nbt) -> new ConfiguredInsulation(type, amount, nbt.orElseGet(CompoundNBT::new))));

    private final OptionalHolder<InsulationTypeData> type;
    private final double amount;
    private final CompoundNBT nbt;
    @Nullable
    private InsulatorData insulatorParent;

    /**
     * @param nbt Overrides for the type's default NBT
     */
    public ConfiguredInsulation(OptionalHolder<InsulationTypeData> type, double amount, CompoundNBT nbt)
    {
        this.type = type;
        this.amount = amount;
        this.nbt = nbt;
    }

    public ConfiguredInsulation(ResourceLocation type, double amount, CompoundNBT nbt)
    {   this(InsulationTypeData.holder(type), amount, nbt);
    }

    public ConfiguredInsulation(ResourceLocation type, double amount)
    {   this(type, amount, new CompoundNBT());
    }

    /**
     * @param inlineType An insulation type defined in the insulator. Must have an ID.
     */
    public ConfiguredInsulation(InsulationTypeData inlineType, double amount, CompoundNBT nbt)
    {   this(InsulationTypeData.directHolder(inlineType), amount, nbt);
    }

    public Insulation createInstance()
    {   return this.createInstance(new CompoundNBT());
    }

    /**
     * @param data The instance's own NBT data, which is copied
     */
    public Insulation createInstance(CompoundNBT data)
    {   return new Insulation(this, data.copy());
    }

    /**
     * @return A copy with a different amount, belonging to the same insulator
     */
    public ConfiguredInsulation withAmount(double amount)
    {
        ConfiguredInsulation copy = new ConfiguredInsulation(type, amount, nbt);
        copy.insulatorParent = this.insulatorParent;
        return copy;
    }

    public void setInsulatorParent(InsulatorData insulatorData)
    {   this.insulatorParent = insulatorData;
    }

    /**
     * @return The type, which is {@link OptionalHolder#isDirect() direct} if it is defined inline
     */
    public OptionalHolder<InsulationTypeData> getTypeHolder()
    {   return type;
    }

    public ResourceLocation getTypeId()
    {   return type.key().location();
    }

    public Optional<InsulationTypeData> getType()
    {   return type.value();
    }

    /**
     * @return True if this insulation is shown in the insulation bar, or its type isn't loaded
     */
    public boolean isRendered()
    {   return this.getType().map(InsulationTypeData::render).orElse(true);
    }

    /**
     * @return The amount of insulation, where 1.0 is a full cell
     */
    public double getAmount()
    {   return amount;
    }

    /**
     * @return The insulator that defines this configured insulation, or null if it isn't defined by one
     */
    @Nullable
    public InsulatorData getInsulatorParent()
    {   return insulatorParent;
    }

    /**
     * @return The insulator's NBT overrides. Do not modify.
     */
    public CompoundNBT getNBT()
    {   return nbt;
    }

    /**
     * @return The value for the given key, falling through from this configuration's overrides to its type's defaults
     */
    @Nullable
    public INBT get(String key)
    {
        if (nbt.contains(key)) return nbt.get(key);
        return this.getType().map(type -> type.nbt().get(key)).orElse(null);
    }

    /**
     * @return A copy of the type's NBT, merged with this configuration's
     */
    public CompoundNBT getMergedNBT()
    {
        CompoundNBT merged = this.getType().map(type -> type.nbt().copy()).orElseGet(CompoundNBT::new);
        merged.merge(nbt);
        return merged;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        return obj instanceof ConfiguredInsulation
            && type.equals(((ConfiguredInsulation) obj).type)
            && amount == ((ConfiguredInsulation) obj).amount
            && nbt.equals(((ConfiguredInsulation) obj).nbt);
    }

    @Override
    public int hashCode()
    {   return Objects.hash(type, amount, nbt);
    }

    @Override
    public String toString()
    {   return "ConfiguredInsulation{type=" + getTypeId() + ", amount=" + amount + ", nbt=" + nbt + "}";
    }
}
