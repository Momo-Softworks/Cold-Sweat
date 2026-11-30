package com.momosoftworks.coldsweat.api.event.core.registry;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ListMultimap;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.InsulationBehavior;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.Event;

import java.util.List;

/**
 * Attach {@link InsulationBehavior}s to insulation types here.<br>
 * A type may have multiple behaviors, which run in the order they were registered.<br>
 * <br>
 * Fired when the server is about to start, and when the client joins a world. Behaviors are replaced each time.<br>
 * <br>
 * This event is NOT {@link net.minecraftforge.eventbus.api.Cancelable Cancelable}.<br>
 * <br>
 * This event is fired on the {@link MinecraftForge#EVENT_BUS}.
 */
public class RegisterInsulationBehaviorsEvent extends Event
{
    private static volatile ListMultimap<ResourceLocation, InsulationBehavior> BEHAVIORS = ImmutableListMultimap.of();

    private final ListMultimap<ResourceLocation, InsulationBehavior> behaviors = ArrayListMultimap.create();

    /**
     * @param insulationType The ID of the insulation type (i.e. {@code cold_sweat:adaptive})
     */
    public void register(ResourceLocation insulationType, InsulationBehavior behavior)
    {   behaviors.put(insulationType, behavior);
    }

    /**
     * @return The behaviors attached to the given insulation type, in registration order.
     */
    public static List<InsulationBehavior> getBehaviors(ResourceLocation insulationType)
    {   return BEHAVIORS.get(insulationType);
    }

    public static void fire()
    {
        RegisterInsulationBehaviorsEvent event = new RegisterInsulationBehaviorsEvent();
        try { MinecraftForge.EVENT_BUS.post(event); }
        catch (Exception e)
        {
            ColdSweat.LOGGER.error("Registering insulation behaviors failed!");
            throw e;
        }
        BEHAVIORS = ImmutableListMultimap.copyOf(event.behaviors);
    }
}
