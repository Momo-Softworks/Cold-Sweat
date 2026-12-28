package com.momosoftworks.coldsweat.api.temperature.effect.player;

import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.event.vanilla.RenderHungerShankEvent;
import com.momosoftworks.coldsweat.api.temperature.effect.TempEffect;
import com.momosoftworks.coldsweat.api.temperature.effect.TempEffectType;
import com.momosoftworks.coldsweat.common.capability.handler.EntityTempManager;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.codec.util.IntegerBounds;
import com.mojang.blaze3d.matrix.MatrixStack;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.AbstractGui;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Drains hunger while the entity is overheating, and draws over its hunger bar
 */
public class HeatHungerEffect extends TempEffect
{
    // Exhaustion per tick at full effect and 100% speed; 4 exhaustion uses up a hunger point
    private static final double BASE_EXHAUSTION = 0.04;

    private static final ResourceLocation EMPTY_TEXTURE = new ResourceLocation(ColdSweat.MOD_ID, "textures/gui/overlay/heat_hunger_empty.png");
    private static final ResourceLocation HALF_TEXTURE = new ResourceLocation(ColdSweat.MOD_ID, "textures/gui/overlay/heat_hunger_half.png");
    private static final ResourceLocation FULL_TEXTURE = new ResourceLocation(ColdSweat.MOD_ID, "textures/gui/overlay/heat_hunger_full.png");

    // Where this frame's vanilla shanks were drawn, from right to left
    private final List<int[]> shanks = new ArrayList<>(10);

    public HeatHungerEffect(TempEffectType<?> type, IntegerBounds bounds)
    {   super(type, bounds);
    }

    private float getExhaustion(LivingEntity entity)
    {
        if (!this.test(entity)) return 0;
        return (float) (BASE_EXHAUSTION * ConfigSettings.HEAT_HUNGER_DRAIN.get() * this.getEffectFactor(entity));
    }

    @Override
    public void tick(LivingEntity entity)
    {
        if (entity.level.isClientSide || !(entity instanceof PlayerEntity)) return;
        PlayerEntity player = (PlayerEntity) entity;
        float exhaustion = this.getExhaustion(player);
        if (exhaustion > 0)
        {   player.causeFoodExhaustion(exhaustion);
        }
    }

    @OnlyIn(Dist.CLIENT)
    @SubscribeEvent
    public void onRenderShank(RenderHungerShankEvent event)
    {   shanks.add(new int[] {event.getX(), event.getY()});
    }

    @OnlyIn(Dist.CLIENT)
    @SubscribeEvent
    public void resetShanks(RenderGameOverlayEvent.Pre event)
    {
        if (event.getType() == RenderGameOverlayEvent.ElementType.FOOD)
        {   shanks.clear();
        }
    }

    @OnlyIn(Dist.CLIENT)
    @SubscribeEvent
    public void onRenderHunger(RenderGameOverlayEvent.Post event)
    {
        if (event.getType() != RenderGameOverlayEvent.ElementType.FOOD) return;

        PlayerEntity player = Minecraft.getInstance().player;
        // The integrated server's copy of this effect is also listening
        if (EntityTempManager.getTemperatureCap(player).map(cap -> cap.getTempEffects().get(this.type()) != this).orElse(true)) return;
        if (this.getExhaustion(player) <= 0) return;

        MatrixStack matrixStack = event.getMatrixStack();
        TextureManager textures = Minecraft.getInstance().textureManager;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        int food = player.getFoodData().getFoodLevel();
        for (int i = 0; i < shanks.size(); i++)
        {
            int x = shanks.get(i)[0];
            int y = shanks.get(i)[1];
            textures.bind(EMPTY_TEXTURE);
            AbstractGui.blit(matrixStack, x, y, 0, 0, 9, 9, 9, 9);
            if (food > i * 2)
            {   textures.bind(food > i * 2 + 1 ? FULL_TEXTURE : HALF_TEXTURE);
                AbstractGui.blit(matrixStack, x, y, 0, 0, 9, 9, 9, 9);
            }
        }
        RenderSystem.disableBlend();
        textures.bind(AbstractGui.GUI_ICONS_LOCATION);
    }

    @Override
    public Side getSide()
    {   return Side.COMMON;
    }
}
