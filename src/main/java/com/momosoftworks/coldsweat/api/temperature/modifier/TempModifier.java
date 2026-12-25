package com.momosoftworks.coldsweat.api.temperature.modifier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.api.event.common.temperautre.TempModifierEvent;
import com.momosoftworks.coldsweat.api.event.core.registry.TempModifierRegisterEvent;
import com.momosoftworks.coldsweat.api.registry.TempModifierRegistry;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.core.init.TempModifierInit;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.entity.LivingEntity;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;

import static com.momosoftworks.coldsweat.api.util.Temperature.Trait;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * TempModifiers are applied to entities to dynamically change their temperature.<br>
 * For example, biome temperature, time of day, depth, and waterskins are all TempModifiers<br>
 *<br>
 * It is up to you to apply and remove these modifiers manually.<br>
 *<br>
 * TempModifiers must be REGISTERED using {@link TempModifierRegisterEvent}<br>
 * (see {@link TempModifierInit} for an example)<br>
 */
public abstract class TempModifier
{
    private CompoundNBT nbt = new CompoundNBT();
    private int expireTicks = -1;
    private int ticksExisted = 0;
    private int tickRate = 1;
    private final Double[] lastInput = new Double[Trait.values().length];
    private final Double[] lastOutput = new Double[Trait.values().length];
    private final Function<Double, Double>[] function = new Function[Trait.values().length];
    private boolean changed = false;

    /**
     * Codec for use in complete serialization/deserialization for entities
     */
    public static final Codec<TempModifier> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        ResourceLocation.CODEC.fieldOf("type").forGetter(TempModifierRegistry::getKey),
        CompoundNBT.CODEC.optionalFieldOf("nbt", new CompoundNBT()).forGetter(TempModifier::getNBT),
        Codec.INT.optionalFieldOf("expire_time", -1).forGetter(TempModifier::getExpireTime),
        Codec.INT.optionalFieldOf("tick_rate", 1).forGetter(TempModifier::getTickRate),
        Codec.INT.optionalFieldOf("ticks_existed", 0).forGetter(TempModifier::getTicksExisted),
        Codec.INT.optionalFieldOf("hash", 0).forGetter(TempModifier::hashCode)
    ).apply(instance, (type, nbt, expire, tickRate, ticksExisted, hash) ->
    {
        TempModifier mod = TempModifierRegistry.getValue(type).orElse(null);
        if (mod == null) return null;
        mod.nbt = nbt;
        mod.expireTicks = expire;
        mod.tickRate = tickRate;
        mod.ticksExisted = ticksExisted;
        return mod;
    }));

    /**
     * Default constructor (REQUIRED for proper registration).<br>
     */
    public TempModifier() {}

    /**
     * TempModifiers can be configured to run {@link TempModifier#calculate(LivingEntity, Temperature.Trait)} at a specified interval.<br>
     * This is useful if the TempModifier is expensive to calculate, and you want to avoid it being called each tick.<br>
     * <br>
     * Every X ticks, the TempModifier's {@code calculate()} function will be called, then stored internally.<br>
     * Every other time {@code update()} is called, the stored value will be returned until X ticks have passed.<br>
     * (new TempModifiers always run {@code calculate()} when they are called for the first time).<br>
     * @param interval the number of ticks between each call to {@code getResult()}.
     * @return this TempModifier instance (allows for in-line building).
     */
    public final <T extends TempModifier> T tickRate(int interval)
    {   tickRate = Math.max(1, interval);
        return (T) this;
    }

    /**
     * Sets the number of ticks this TempModifier will exist before it is automatically removed.
     * @param ticks the number of ticks this modifier will last.
     * @return this TempModifier instance (allows for in-line building).
     */
    public final <T extends TempModifier> T expires(int ticks)
    {
        expireTicks = ticks;
        return (T) this;
    }

    /**
     * Returns a function that changes the input temperature based on the entity and trait this TempModifier is being applied to.<br>
     * Called per trait, since one TempModifier instance can be applied to multiple traits simultaneously.<br><br>
     * <b>ONLY CALLED ON THE SERVER SIDE.</b>
     * @return the new temperature.
     */
    protected abstract Function<Double, Double> calculate(LivingEntity entity, Trait trait);

    /**
     * Called every tick on the temperature modifier.<br>
     * Use this to handle calculations that aren't trait-specific.
     */
    public void tick(LivingEntity entity) {}

    /**
     * Posts this TempModifier's {@link #calculate(LivingEntity, Trait)} to the Forge event bus.<br>
     * Returns the stored value if this TempModifier has a tickRate set, and it is not the right tick.<br>
     * <br>
     * @param temp the Temperature being fed into the {@link #calculate(LivingEntity, Trait)} method.
     * @param entity the entity that is being affected by the modifier.
     */
    public final double update(double temp, LivingEntity entity, Trait trait)
    {
        TempModifierEvent.Calculate.Pre pre = new TempModifierEvent.Calculate.Pre(this, entity, temp, trait);
        MinecraftForge.EVENT_BUS.post(pre);
        if (pre.isCanceled())
        {
            this.setFunction(trait, pre.getFunction());
            return this.apply(trait, pre.getTemperature());
        }

        TempModifierEvent.Calculate.Post post = new TempModifierEvent.Calculate.Post(this, entity, pre.getTemperature(), this.calculate(entity, trait), trait);
        MinecraftForge.EVENT_BUS.post(post);

        this.setFunction(trait, post.getFunction());

        return this.apply(trait, post.getTemperature());
    }

    /**
     * @param temp the Temperature to calculate with
     * @return The result of this TempModifier's unique stored function. Stores the input and output.
     */
    public double apply(Trait trait, double temp)
    {
        this.setLastInput(trait, temp);
        double output = this.getFunction(trait).apply(temp);
        this.setLastOutput(trait, output);
        return output;
    }

    /**
     * Called when this TempModifier is added to the entity.<br>
     */
    public void onAdded(LivingEntity entity, Trait trait) {}

    /**
     * Called when this TempModifier is removed from the entity.<br>
     */
    public void onRemoved(LivingEntity entity, Trait trait) {}

    /**
     * Called when a TempModifier is added to the same trait as this one.<br>
     */
    public void onSiblingAdded(LivingEntity entity, Trait trait, TempModifier sibling) {}

    /**
     * Called when a TempModifier is removed from the same trait as this one.<br>
     */
    public void onSiblingRemoved(LivingEntity entity, Trait trait, TempModifier sibling) {}

    public final int getExpireTime()
    {   return expireTicks;
    }

    public final int getTicksExisted()
    {   return ticksExisted;
    }

    public final int setTicksExisted(int ticks)
    {   return ticksExisted = ticks;
    }

    public final int getTickRate()
    {   return tickRate;
    }

    /**
     * @return The current function that has been calculated for the given trait via {@link #calculate(LivingEntity, Trait)}.<br>
     * Returns a default (no-op) function if one hasn't been calculated for the given trait.
     */
    public final Function<Double, Double> getFunction(Trait trait)
    {
        Function<Double, Double> func = function[trait.ordinal()];
        if (func == null)
        {   this.setFunction(trait, func = temp -> temp);
        }
        return func;
    }

    protected final void setFunction(Trait trait, Function<Double, Double> func)
    {   function[trait.ordinal()] = func;
    }

    /**
     * @return The Temperature this TempModifier was last given
     */
    public final double getLastInput(Trait trait)
    {   return CSMath.orElse(lastInput[trait.ordinal()], 0.0);
    }

    protected final void setLastInput(Trait trait, double temp)
    {   lastInput[trait.ordinal()] = temp;
    }

    /**
     * @return The Temperature this TempModifier's function last returned
     */
    public final double getLastOutput(Trait trait)
    {   return CSMath.orElse(lastOutput[trait.ordinal()], 0.0);
    }

    protected final void setLastOutput(Trait trait, double temp)
    {   lastOutput[trait.ordinal()] = temp;
    }

    public final CompoundNBT getNBT()
    {   return nbt;
    }

    public void setNBT(CompoundNBT data)
    {   this.nbt = data;
    }

    public void markDirty()
    {   this.changed = true;
    }

    public boolean isDirty()
    {   return this.changed;
    }

    public void markClean()
    {   this.changed = false;
    }

    /**
     * @return true if these TempModifiers are registered under the same ID.<br>
     * Override this if multiple TempModifiers are registered with the same class.
     */
    public boolean isSameType(TempModifier other)
    {   return this.getClass() == other.getClass();
    }

    public ResourceLocation getID()
    {   return TempModifierRegistry.getKey(this);
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj instanceof TempModifier)
        {
            TempModifier mod = ((TempModifier) obj);
            return this.isSameType(mod)
                && mod.getNBT().equals(this.getNBT());
        }
        return false;
    }

    @Override
    public String toString()
    {   return this.getID().toString();
    }

    public static final class Factory implements Supplier<TempModifier>
    {
        public static final Codec<Factory> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("type").forGetter(Factory::type),
                CompoundNBT.CODEC.optionalFieldOf("nbt", new CompoundNBT()).forGetter(Factory::nbt),
                Codec.INT.optionalFieldOf("expire_time", -1).forGetter(Factory::expireTime),
                Codec.INT.optionalFieldOf("tick_rate", 1).forGetter(Factory::tickRate)
        ).apply(instance, Factory::new));

        private final ResourceLocation type;
        private final CompoundNBT nbt;
        private final int expireTime;
        private final int tickRate;

        public Factory(ResourceLocation type, CompoundNBT nbt, int expireTime, int tickRate)
        {
            this.type = type;
            this.nbt = nbt;
            this.expireTime = expireTime;
            this.tickRate = tickRate;
        }

        public ResourceLocation type()
        {   return type;
        }
        public CompoundNBT nbt()
        {   return nbt;
        }
        public int expireTime()
        {   return expireTime;
        }
        public int tickRate()
        {   return tickRate;
        }

        @Override
        public boolean equals(Object obj)
        {
            if (obj == this) return true;
            if (obj == null || obj.getClass() != this.getClass()) return false;
            Factory that = (Factory) obj;
            return Objects.equals(this.type, that.type)
                && Objects.equals(this.nbt, that.nbt)
                && this.expireTime == that.expireTime
                && this.tickRate == that.tickRate;
        }

        @Override
        public int hashCode()
        {   return Objects.hash(type, nbt, expireTime, tickRate);
        }

        @Override
        public String toString()
        {
            return "Factory[" +
                    "type=" + type + ", " +
                    "nbt=" + nbt + ", " +
                    "expireTime=" + expireTime + ", " +
                    "tickRate=" + tickRate + ']';
        }

        @Override
        public TempModifier get()
        {
            TempModifier mod = TempModifierRegistry.getValue(type).orElse(null);
            if (mod == null) return null;
            mod.nbt = nbt.copy();
            mod.expireTicks = expireTime;
            mod.tickRate = tickRate;
            return mod;
        }
    }
}
