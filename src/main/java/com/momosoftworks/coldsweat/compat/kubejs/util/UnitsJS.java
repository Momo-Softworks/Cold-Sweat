package com.momosoftworks.coldsweat.compat.kubejs.util;

import com.momosoftworks.coldsweat.api.util.Temperature;

import java.util.Arrays;

/**
 * The name of a temperature unit. Like {@link ConfigIdJS}, this can't be made from a number
 */
public class UnitsJS
{
    private final Temperature.Units units;

    public UnitsJS(Temperature.Units units)
    {   this.units = units;
    }

    public Temperature.Units units()
    {   return units;
    }

    public static UnitsJS of(Object name)
    {   return new UnitsJS(Temperature.Units.fromID(name.toString()));
    }

    public static boolean isUnits(Object name)
    {   return Arrays.stream(Temperature.Units.values()).anyMatch(units -> units.getSerializedName().equalsIgnoreCase(name.toString()));
    }
}
