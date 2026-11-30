package com.momosoftworks.coldsweat.api.event.core.registry;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ListMultimap;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.InsulationBehavior;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;

import java.util.List;

/**
 * Attach {@link InsulationBehavior}s to insulation types here.<br>
 * A type may have multiple behaviors, which run in the order they were registered.<br>
 * <br>
 * Fired when the server is about to start, and when the client joins a world. Behaviors are replaced each time.<br>
 * <br>
 * This event is NOT {@link net.neoforged.bus.api.ICancellableEvent}.<br>
 * <br>
 * This event is fired on the {@link NeoForge#EVENT_BUS}.
 */
public class RegisterInsulationBehaviorsEvent extends Event
{
    private static volatile ListMultimap<Identifier, InsulationBehavior> BEHAVIORS = ImmutableListMultimap.of();

    private final ListMultimap<Identifier, InsulationBehavior> behaviors = ArrayListMultimap.create();

    /**
     * @param insulationType The ID of the insulation type (i.e. {@code cold_sweat:adaptive})
     */
    public void register(Identifier insulationType, InsulationBehavior behavior)
    {   behaviors.put(insulationType, behavior);
    }

    /**
     * @return The behaviors attached to the given insulation type, in registration order.
     */
    public static List<InsulationBehavior> getBehaviors(Identifier insulationType)
    {   return BEHAVIORS.get(insulationType);
    }

    public static void fire()
    {
        RegisterInsulationBehaviorsEvent event = new RegisterInsulationBehaviorsEvent();
        try { NeoForge.EVENT_BUS.post(event); }
        catch (Exception e)
        {
            ColdSweat.LOGGER.error("Registering insulation behaviors failed!");
            throw e;
        }
        BEHAVIORS = ImmutableListMultimap.copyOf(event.behaviors);
    }
}
