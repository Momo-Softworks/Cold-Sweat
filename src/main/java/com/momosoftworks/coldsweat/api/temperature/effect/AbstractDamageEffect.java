package com.momosoftworks.coldsweat.api.temperature.effect;

import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.common.capability.handler.EntityTempManager;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.codec.util.IntegerBounds;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.util.registries.ModDamageSources;
import com.momosoftworks.coldsweat.util.registries.ModEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/**
 * Periodically hurts the entity while its body temperature is within this effect's range.<br>
 * {@code isHot} determines the damage type, resistance trait, and protective potion effect.
 */
public abstract class AbstractDamageEffect extends TempEffect
{
    private final boolean isHot;

    public AbstractDamageEffect(TempEffectType<?> type, IntegerBounds bounds, boolean isHot)
    {   super(type, bounds);
        this.isHot = isHot;
    }

    /**
     * @return The base number of ticks between damage instances, or a value below 1 to disable damage
     */
    protected abstract int getHurtInterval(LivingEntity entity);

    public boolean isHot()
    {   return isHot;
    }

    @Override
    public void tick(LivingEntity entity)
    {
        if (!this.test(entity) || EntityTempManager.isPeacefulMode(entity)) return;
        if (entity.hasEffect(ModEffects.GRACE)) return;

        int hurtInterval = this.getHurtInterval(entity);
        if (hurtInterval < 1) return;

        double bodyTemp = Temperature.get(entity, Temperature.Trait.BODY);
        double rate = Temperature.get(entity, Temperature.Trait.RATE);

        // Don't damage faster if body temp is equalizing
        double rateFactor = CSMath.sign(bodyTemp) == CSMath.sign(rate) ? Math.abs(rate) : 0;
        // Get damage interval based on rate of temp change
        int rateInterval = (int) CSMath.blend(1, 4, rateFactor, 0, 0.7);
        if (entity.tickCount % Math.max(1, hurtInterval / rateInterval) != 0) return;

        boolean isProtected = isHot
                              ? entity.hasEffect(MobEffects.FIRE_RESISTANCE) && ConfigSettings.FIRE_RESISTANCE_ENABLED.get()
                              : entity.hasEffect(ModEffects.ICE_RESISTANCE) && ConfigSettings.ICE_RESISTANCE_ENABLED.get();
        if (isProtected) return;

        double resistance = Temperature.get(entity, isHot ? Temperature.Trait.HEAT_RESISTANCE : Temperature.Trait.COLD_RESISTANCE);
        DamageSource source = new DamageSource(entity.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                                                     .getHolderOrThrow(isHot ? ModDamageSources.HOT : ModDamageSources.COLD));
        entity.hurt(source, (float) CSMath.blend(ConfigSettings.TEMP_DAMAGE.get(), 0, resistance, 0, 1));
    }

    @Override
    public Side getSide()
    {   return Side.SERVER;
    }
}
