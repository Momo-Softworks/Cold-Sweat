package com.momosoftworks.coldsweat.compat.kubejs.util;

import com.momosoftworks.coldsweat.api.temperature.modifier.TempModifier;
import com.momosoftworks.coldsweat.api.util.Temperature;
import net.minecraft.util.ResourceLocation;
import net.minecraft.entity.LivingEntity;

import java.util.function.Function;

/**
 * A TempModifier whose calculation is defined by a KubeJS script.
 */
public class TempModifierJS extends TempModifier
{
    private final ResourceLocation id;
    private final Function<TempModifierDataJS, Function<Double, Double>> constructor;

    public TempModifierJS(ResourceLocation id, Function<TempModifierDataJS, Function<Double, Double>> constructor)
    {
        this.id = id;
        this.constructor = constructor;
    }

    // Every KubeJS modifier uses this class
    @Override
    public boolean isSameType(TempModifier other)
    {   return other instanceof TempModifierJS && ((TempModifierJS) other).id.equals(this.id);
    }

    @Override
    protected Function<Double, Double> calculate(LivingEntity entity, Temperature.Trait trait)
    {   return constructor.apply(new TempModifierDataJS(entity, trait));
    }
}
