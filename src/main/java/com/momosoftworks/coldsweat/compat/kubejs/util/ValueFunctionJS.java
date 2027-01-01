package com.momosoftworks.coldsweat.compat.kubejs.util;

import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;

import java.util.Map;

/**
 * Functions that scripts can use in place of a value. KubeJS only converts the result to the right type if it isn't generic.<br>
 * <br>
 * Methods that accept either a function or a number must use {@link Double} or {@link Integer} for the number.
 * Otherwise, KubeJS tries to use arrow functions as numbers
 */
public final class ValueFunctionJS
{
    private ValueFunctionJS() {}

    @FunctionalInterface
    public interface ToDouble
    {
        double get(Map<String, Object> sources);

        static ValueGetter<Double> getter(ToDouble function)
        {   return ValueGetter.of(function::get);
        }
    }

    @FunctionalInterface
    public interface ToInt
    {
        int get(Map<String, Object> sources);

        static ValueGetter<Integer> getter(ToInt function)
        {   return ValueGetter.of(function::get);
        }
    }

    @FunctionalInterface
    public interface ToBoolean
    {
        boolean get(Map<String, Object> sources);

        static ValueGetter<Boolean> getter(ToBoolean function)
        {   return ValueGetter.of(function::get);
        }
    }
}
