package com.momosoftworks.coldsweat.client.renderer;

import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.common.capability.handler.ShearableFurManager;
import com.momosoftworks.coldsweat.common.capability.shearing.IShearableCap;
import com.mojang.datafixers.util.Pair;
import com.momosoftworks.coldsweat.api.insulation.InsulationBehavior;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.client.renderer.layer.InsulatedArmorLayer;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.renderer.entity.GoatRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;
import net.minecraft.client.renderer.entity.state.GoatRenderState;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.animal.goat.Goat;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;

import java.util.List;

/**
 * Entity data needed by renderers, which only have access to render states
 */
@EventBusSubscriber(value = Dist.CLIENT)
public class RenderStateData
{
    public static final ContextKey<Boolean> GOAT_SHEARED = new ContextKey<>(ColdSweat.createKey("goat_sheared"));
    public static final ContextKey<List<Pair<InsulationContext, InsulationBehavior>>> ARMOR_INSULATION = new ContextKey<>(ColdSweat.createKey("armor_insulation"));

    @SubscribeEvent
    public static void registerModifiers(RegisterRenderStateModifiersEvent event)
    {
        event.registerEntityModifier(GoatRenderer.class, (Goat goat, GoatRenderState state) ->
        {   state.setRenderData(GOAT_SHEARED, ShearableFurManager.getFurCap(goat).map(IShearableCap::isSheared).orElse(false));
        });
        event.registerAvatarEntityModifier(new AvatarRenderStateModifier()
        {
            @Override
            public <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state)
            {   state.setRenderData(ARMOR_INSULATION, InsulatedArmorLayer.getArmorRenderers(avatar));
            }
        });
    }
}
