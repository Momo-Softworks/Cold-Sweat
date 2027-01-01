package com.momosoftworks.coldsweat.compat.kubejs.util;

import com.momosoftworks.coldsweat.api.util.Temperature;

import java.util.Arrays;

/**
 * The name of a temperature unit. Like {@link ConfigIdJS}, this can't be made from a number<br>
 * This can't be a record, as KubeJS tries to convert anything to those
 */
public final class UnitsJS
{
    private final Temperature.Units units;

    private UnitsJS(Temperature.Units units)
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
