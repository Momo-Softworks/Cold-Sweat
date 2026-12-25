package com.momosoftworks.coldsweat.api.util.placement;

import com.momosoftworks.coldsweat.api.temperature.modifier.TempModifier;

import java.util.function.Predicate;

public class Placement
{
    private final Mode mode;
    private final Order order;
    private final Predicate<TempModifier> predicate;
    private final Matcher matcher;
    private final int maxDuplicates;
    private final Placement fallback;

    public static final Placement FIRST = Placement.of(Mode.ADD_BEFORE, Order.FIRST, mod -> true);
    public static final Placement LAST = Placement.of(Mode.ADD_AFTER, Order.LAST, mod -> true);

    Placement(Mode mode, Order order, Predicate<TempModifier> predicate)
    {   this(mode, order, predicate, Matcher.IGNORE, Integer.MAX_VALUE, null);
    }

    private Placement(Mode mode, Order order, Predicate<TempModifier> predicate, Matcher matcher, int maxDuplicates, Placement fallback)
    {
        this.mode = mode;
        this.order = order;
        this.predicate = predicate;
        this.matcher = matcher;
        this.maxDuplicates = maxDuplicates;
        this.fallback = fallback;
    }

    public static Placement of(Mode mode, Order order, Predicate<TempModifier> predicate)
    {   return new Placement(mode, order, predicate);
    }

    /**
     * @return A copy of this placement that fails if there are at least this many matching modifiers
     */
    public Placement limitDuplicates(Matcher duplicateMatcher, int maxDuplicates)
    {   return new Placement(mode, order, predicate, duplicateMatcher, maxDuplicates, fallback);
    }

    /**
     * @return A copy of this placement that fails if there is already a matching modifier
     */
    public Placement noDuplicates(Matcher duplicateMatcher)
    {   return this.limitDuplicates(duplicateMatcher, 1);
    }

    public Mode mode()
    {   return mode;
    }
    public Order order()
    {   return order;
    }
    public Predicate<TempModifier> predicate()
    {   return predicate;
    }
    public Placement fallback()
    {   return fallback;
    }
    public Matcher duplicates()
    {   return matcher;
    }
    public int maxDuplicates()
    {   return maxDuplicates;
    }

    /**
     * @return A copy of this placement that uses the given one if it fails
     */
    public Placement orElse(Placement fallback)
    {   return new Placement(mode, order, predicate, matcher, maxDuplicates, fallback);
    }
}
