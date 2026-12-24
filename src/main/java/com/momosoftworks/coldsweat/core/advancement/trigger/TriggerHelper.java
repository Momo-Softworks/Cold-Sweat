package com.momosoftworks.coldsweat.core.advancement.trigger;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.config.ConfigSettings;

import java.util.Optional;

public class TriggerHelper
{
    /**
     * Bounds are either a number, or "min_habitable"/"max_habitable" to use the configured value
     */
    record TempRange(Either<Double, String> below, Either<Double, String> above)
    {
        private static final Codec<Either<Double, String>> BOUND_CODEC = Codec.either(Codec.DOUBLE, Codec.STRING.validate(
                name -> name.equals("min_habitable") || name.equals("max_habitable")
                        ? DataResult.success(name)
                        : DataResult.error(() -> "Unknown temperature bound: " + name)));

        public static final MapCodec<TempRange> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                BOUND_CODEC.optionalFieldOf("below", Either.left(Double.MAX_VALUE)).forGetter(TempRange::below),
                BOUND_CODEC.optionalFieldOf("above", Either.left(-Double.MAX_VALUE)).forGetter(TempRange::above)
        ).apply(instance, TempRange::new));

        public static double getBound(Either<Double, String> bound)
        {   return bound.map(value -> value, name -> name.equals("min_habitable") ? ConfigSettings.MIN_TEMP.get() : ConfigSettings.MAX_TEMP.get());
        }
    }

    record TempCondition(Temperature.Trait trait, TempRange range)
    {
        // Accepts an exact "value", a "range" object, or "below" & "above" directly
        public static final Codec<TempCondition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Temperature.Trait.CODEC.fieldOf("trait").forGetter(TempCondition::trait),
                Codec.DOUBLE.optionalFieldOf("value").forGetter(condition -> Optional.empty()),
                TempRange.CODEC.codec().optionalFieldOf("range").forGetter(condition -> Optional.empty()),
                TempRange.CODEC.forGetter(TempCondition::range)
        ).apply(instance, (trait, value, range, flatRange) ->
                new TempCondition(trait, value.map(val -> new TempRange(Either.left(val), Either.left(val))).orElse(range.orElse(flatRange)))));

        public boolean matches(double value)
        {
            double below = TempRange.getBound(this.range.below());
            double above = TempRange.getBound(this.range.above());
            return below >= above
                 ? value >= above && value <= below
                 : value >= above || value <= below;
        }
    }
}
