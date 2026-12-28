package com.momosoftworks.coldsweat.client.event;

import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.event.vanilla.RenderHungerShankEvent;
import com.momosoftworks.coldsweat.api.temperature.effect.TempEffect;
import com.momosoftworks.coldsweat.api.temperature.effect.player.HeatHungerEffect;
import com.momosoftworks.coldsweat.common.capability.handler.EntityTempManager;
import com.momosoftworks.coldsweat.core.init.ModTempEffects;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(value = Dist.CLIENT)
public class HeatHungerOverlay
{
    private static final ResourceLocation EMPTY_TEXTURE = ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "textures/gui/overlay/heat_hunger_empty.png");
    private static final ResourceLocation HALF_TEXTURE = ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "textures/gui/overlay/heat_hunger_half.png");
    private static final ResourceLocation FULL_TEXTURE = ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "textures/gui/overlay/heat_hunger_full.png");

    // Where this frame's vanilla shanks were drawn, from right to left
    private static final List<int[]> SHANKS = new ArrayList<>(10);

    @SubscribeEvent
    public static void onRenderShank(RenderHungerShankEvent event)
    {   SHANKS.add(new int[] {event.getX(), event.getY()});
    }

    @SubscribeEvent
    public static void resetShanks(RenderGuiLayerEvent.Pre event)
    {
        if (event.getName().equals(VanillaGuiLayers.FOOD_LEVEL))
        {   SHANKS.clear();
        }
    }

    @SubscribeEvent
    public static void onRenderHunger(RenderGuiLayerEvent.Post event)
    {
        if (!event.getName().equals(VanillaGuiLayers.FOOD_LEVEL)) return;

        Player player = Minecraft.getInstance().player;
        TempEffect effect = EntityTempManager.getTemperatureCap(player).map(cap -> cap.getTempEffects().get(ModTempEffects.HEAT_HUNGER.get())).orElse(null);
        if (!(effect instanceof HeatHungerEffect hunger) || hunger.getExhaustion(player) <= 0) return;

        GuiGraphics graphics = event.getGuiGraphics();
        int food = player.getFoodData().getFoodLevel();
        RenderSystem.enableBlend();
        for (int i = 0; i < SHANKS.size(); i++)
        {
            int x = SHANKS.get(i)[0];
            int y = SHANKS.get(i)[1];
            graphics.blit(EMPTY_TEXTURE, x, y, 0, 0, 9, 9, 9, 9);
            if (food > i * 2)
            {   graphics.blit(food > i * 2 + 1 ? FULL_TEXTURE : HALF_TEXTURE, x, y, 0, 0, 9, 9, 9, 9);
            }
        }
        RenderSystem.disableBlend();
    }
}
