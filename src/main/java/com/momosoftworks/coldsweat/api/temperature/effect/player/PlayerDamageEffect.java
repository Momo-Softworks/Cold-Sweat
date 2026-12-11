package com.momosoftworks.coldsweat.api.temperature.effect.player;

import com.momosoftworks.coldsweat.api.temperature.effect.AbstractDamageEffect;
import com.momosoftworks.coldsweat.api.temperature.effect.TempEffectType;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.codec.util.IntegerBounds;
import net.minecraft.world.entity.LivingEntity;

public class PlayerDamageEffect extends AbstractDamageEffect
{
    public PlayerDamageEffect(TempEffectType<?> type, IntegerBounds bounds, boolean isHot)
    {   super(type, bounds, isHot);
    }

    @Override
    protected int getHurtInterval(LivingEntity entity)
    {   return ConfigSettings.TEMPERATURE_HURT_INTERVAL.get();
    }
}
