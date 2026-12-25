package com.momosoftworks.coldsweat.common.effect;

import com.momosoftworks.coldsweat.config.ConfigSettings;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.client.extensions.common.IClientMobEffectExtensions;

import java.util.function.Consumer;

public class GraceEffect extends MobEffect
{
    public GraceEffect() {
        super(MobEffectCategory.BENEFICIAL, 7355178);
    }

    @Override
    public void initializeClient(Consumer<IClientMobEffectExtensions> consumer)
    {
        consumer.accept(new IClientMobEffectExtensions()
        {
            @Override
            public boolean isVisibleInInventory(MobEffectInstance effect)
            {   return ConfigSettings.SHOW_GRACE.get();
            }

            @Override
            public boolean isVisibleInGui(MobEffectInstance effect)
            {   return ConfigSettings.SHOW_GRACE.get();
            }
        });
    }
}
