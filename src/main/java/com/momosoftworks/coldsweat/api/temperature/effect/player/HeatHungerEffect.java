package com.momosoftworks.coldsweat.api.temperature.effect.player;

import com.momosoftworks.coldsweat.api.temperature.effect.TempEffect;
import com.momosoftworks.coldsweat.api.temperature.effect.TempEffectType;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.codec.util.IntegerBounds;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Drains hunger while the entity is overheating
 */
public class HeatHungerEffect extends TempEffect
{
    // Exhaustion per tick at full effect and 100% speed; 4 exhaustion uses up a hunger point
    private static final double BASE_EXHAUSTION = 0.04;

    public HeatHungerEffect(TempEffectType<?> type, IntegerBounds bounds)
    {   super(type, bounds);
    }

    public float getExhaustion(LivingEntity entity)
    {
        if (!this.test(entity)) return 0;
        return (float) (BASE_EXHAUSTION * ConfigSettings.HEAT_HUNGER_DRAIN.get() * this.getEffectFactor(entity));
    }

    @Override
    public void tick(LivingEntity entity)
    {
        if (entity.level().isClientSide() || !(entity instanceof Player player)) return;
        float exhaustion = this.getExhaustion(player);
        if (exhaustion > 0)
        {   player.causeFoodExhaustion(exhaustion);
        }
    }

    @Override
    public Side getSide()
    {   return Side.COMMON;
    }
}
