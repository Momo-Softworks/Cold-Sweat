package com.momosoftworks.coldsweat.api.event.vanilla;

import net.minecraftforge.eventbus.api.Event;

/**
 * Fired on the client as each shank of the vanilla hunger bar is about to be drawn
 */
public class RenderHungerShankEvent extends Event
{
    private final int x;
    private final int y;

    public RenderHungerShankEvent(int x, int y)
    {   this.x = x;
        this.y = y;
    }

    public int getX()
    {   return x;
    }
    public int getY()
    {   return y;
    }
}
