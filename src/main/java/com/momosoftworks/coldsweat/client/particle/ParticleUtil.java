package com.momosoftworks.coldsweat.client.particle;

import com.momosoftworks.coldsweat.ColdSweat;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import com.momosoftworks.coldsweat.core.init.ModParticleTypes;

public class ParticleUtil
{
    public static final DependentDeferredRegister.ParticleProviders PARTICLE_PROVIDERS = DependentDeferredRegister.createParticleProviders(ColdSweat.MOD_ID);

    static
    {
        PARTICLE_PROVIDERS.registerSpriteRegistration(ModParticleTypes.WARM_AIR, HearthParticle.AirParticleFactory::new);
        PARTICLE_PROVIDERS.registerSpriteRegistration(ModParticleTypes.COLD_AIR, VaporParticle.MistFactory::new);
        PARTICLE_PROVIDERS.registerSpriteRegistration(ModParticleTypes.SMOKESTACK_WARM, HearthParticle.SmokestackFactory::new);
        PARTICLE_PROVIDERS.registerSpriteRegistration(ModParticleTypes.SMOKESTACK_COLD, VaporParticle.SmokestackFactory::new);
        PARTICLE_PROVIDERS.registerSpriteRegistration(ModParticleTypes.GROUND_MIST, VaporParticle.GroundMistFactory::new);
        PARTICLE_PROVIDERS.registerSpriteRegistration(ModParticleTypes.MOB_COLD, EntityTempParticle.Factory::new);
        PARTICLE_PROVIDERS.registerSpriteRegistration(ModParticleTypes.MOB_HOT, EntityTempParticle.Factory::new);
    }
}
