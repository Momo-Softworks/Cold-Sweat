package com.momosoftworks.coldsweat.api.temperature.effect.player;

import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.event.vanilla.RenderHungerShankEvent;
import com.momosoftworks.coldsweat.api.temperature.effect.TempEffect;
import com.momosoftworks.coldsweat.api.temperature.effect.TempEffectType;
import com.momosoftworks.coldsweat.common.capability.handler.EntityTempManager;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.codec.util.IntegerBounds;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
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
        if (entity.level.isClientSide || !(entity instanceof Player player)) return;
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
    public void resetShanks(RenderGuiOverlayEvent.Pre event)
    {
        if (event.getOverlay() == VanillaGuiOverlay.FOOD_LEVEL.type())
        {   shanks.clear();
        }
    }

    @OnlyIn(Dist.CLIENT)
    @SubscribeEvent
    public void onRenderHunger(RenderGuiOverlayEvent.Post event)
    {
        if (event.getOverlay() != VanillaGuiOverlay.FOOD_LEVEL.type()) return;

        Player player = Minecraft.getInstance().player;
        // The integrated server's copy of this effect is also listening
        if (EntityTempManager.getTemperatureCap(player).map(cap -> cap.getTempEffects().get(this.type()) != this).orElse(true)) return;
        if (this.getExhaustion(player) <= 0) return;

        int oldTexture = RenderSystem.getShaderTexture(0);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        PoseStack poseStack = event.getPoseStack();
        int food = player.getFoodData().getFoodLevel();
        for (int i = 0; i < shanks.size(); i++)
        {
            int x = shanks.get(i)[0];
            int y = shanks.get(i)[1];
            RenderSystem.setShaderTexture(0, EMPTY_TEXTURE);
            GuiComponent.blit(poseStack, x, y, 0, 0, 9, 9, 9, 9);
            if (food > i * 2)
            {   RenderSystem.setShaderTexture(0, food > i * 2 + 1 ? FULL_TEXTURE : HALF_TEXTURE);
                GuiComponent.blit(poseStack, x, y, 0, 0, 9, 9, 9, 9);
            }
        }
        RenderSystem.disableBlend();
        RenderSystem.setShaderTexture(0, oldTexture);
    }

    @Override
    public Side getSide()
    {   return Side.COMMON;
    }
}
