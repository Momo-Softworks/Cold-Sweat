package com.momosoftworks.coldsweat.common.effect;

import com.mojang.blaze3d.vertex.PoseStack;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.client.EffectRenderer;

import javax.annotation.Nonnull;
import java.util.function.Consumer;

public class GraceEffect extends MobEffect
{
    public GraceEffect() {
        super(MobEffectCategory.BENEFICIAL, 7355178);
    }

    @Nonnull
    public String getName() {
        return "effect.grace";
    }

    public boolean isInstant() {
        return false;
    }

    @Override
    public void initializeClient(Consumer<EffectRenderer> consumer)
    {
        consumer.accept(new EffectRenderer()
        {
            @Override
            public boolean shouldRender(MobEffectInstance effect)
            {   return ConfigSettings.SHOW_GRACE.get();
            }

            @Override
            public boolean shouldRenderHUD(MobEffectInstance effect)
            {   return ConfigSettings.SHOW_GRACE.get();
            }

            @Override
            public void renderInventoryEffect(MobEffectInstance effect, EffectRenderingInventoryScreen<?> gui, PoseStack poseStack, int x, int y, float z) {}

            @Override
            public void renderHUDEffect(MobEffectInstance effect, GuiComponent gui, PoseStack poseStack, int x, int y, float z, float alpha) {}
        });
    }
}
