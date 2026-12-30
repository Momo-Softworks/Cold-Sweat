package com.momosoftworks.coldsweat.client;

import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.client.event.RegisterBERs;
import com.momosoftworks.coldsweat.client.event.RegisterItemOverrides;
import com.momosoftworks.coldsweat.client.event.RegisterModels;
import com.momosoftworks.coldsweat.client.particle.ParticleUtil;
import com.momosoftworks.coldsweat.core.init.ModScreens;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/**
 * Registers objects to the client-only registries. This class is never loaded on dedicated servers
 */
@Mod(value = ColdSweat.MOD_ID, dist = Dist.CLIENT)
public class ColdSweatClient
{
    public ColdSweatClient(IEventBus bus)
    {
        ModScreens.SCREENS.register(bus);
        ParticleUtil.PARTICLE_PROVIDERS.register(bus);
        RegisterBERs.BLOCK_ENTITY_RENDERERS.register(bus);
        RegisterModels.ENTITY_RENDERERS.register(bus);
        RegisterItemOverrides.RANGE_PROPERTIES.register(bus);
        RegisterItemOverrides.CONDITIONAL_PROPERTIES.register(bus);
        RegisterItemOverrides.SPECIAL_RENDERERS.register(bus);
    }
}
