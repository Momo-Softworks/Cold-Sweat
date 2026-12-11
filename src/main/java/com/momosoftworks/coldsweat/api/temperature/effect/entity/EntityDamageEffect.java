package com.momosoftworks.coldsweat.api.temperature.effect.entity;

import com.momosoftworks.coldsweat.api.temperature.effect.AbstractDamageEffect;
import com.momosoftworks.coldsweat.api.temperature.effect.TempEffectType;
import com.momosoftworks.coldsweat.common.capability.handler.EntityTempManager;
import com.momosoftworks.coldsweat.data.codec.util.IntegerBounds;
import net.minecraft.world.entity.LivingEntity;

public class EntityDamageEffect extends AbstractDamageEffect
{
    public EntityDamageEffect(TempEffectType<?> type, IntegerBounds bounds, boolean isHot)
    {   super(type, bounds, isHot);
    }

    // Only entities with a defined climate can suffer from temperature
    @Override
    protected int getHurtInterval(LivingEntity entity)
    {   return EntityTempManager.hasClimateData(entity) ? 200 : -1;
    }
}
