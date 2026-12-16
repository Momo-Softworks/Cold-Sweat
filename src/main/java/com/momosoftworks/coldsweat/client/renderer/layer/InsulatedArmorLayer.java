package com.momosoftworks.coldsweat.client.renderer.layer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.datafixers.util.Pair;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.event.core.registry.RegisterInsulationBehaviorsEvent;
import com.momosoftworks.coldsweat.api.insulation.InsulationBehavior;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.client.renderer.RenderStateData;
import com.momosoftworks.coldsweat.common.capability.handler.ItemInsulationManager;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Calls {@link InsulationBehavior#renderArmor} for insulation on worn armor
 */
public class InsulatedArmorLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>, A extends HumanoidModel<S>> extends RenderLayer<S, M>
{
    // Draws after the armor's own layers, glint, and trim
    public static final int RENDER_ORDER = 10;

    private static final Set<InsulationBehavior> FAILED_BEHAVIORS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<Class<?>, Boolean> OVERRIDES_RENDER_ARMOR = new ConcurrentHashMap<>();

    private final ArmorModelSet<A> models;

    public InsulatedArmorLayer(RenderLayerParent<S, M> renderer, ArmorModelSet<A> models)
    {
        super(renderer);
        this.models = models;
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, S state, float yRot, float xRot)
    {
        this.submitArmorPiece(poseStack, collector, state, state.chestEquipment, EquipmentSlot.CHEST, light);
        this.submitArmorPiece(poseStack, collector, state, state.legsEquipment, EquipmentSlot.LEGS, light);
        this.submitArmorPiece(poseStack, collector, state, state.feetEquipment, EquipmentSlot.FEET, light);
        this.submitArmorPiece(poseStack, collector, state, state.headEquipment, EquipmentSlot.HEAD, light);
    }

    @SuppressWarnings("unchecked")
    protected void submitArmorPiece(PoseStack poseStack, SubmitNodeCollector collector, S state, ItemStack stack, EquipmentSlot slot, int light)
    {
        if (!HumanoidArmorLayer.shouldRender(stack, slot)) return;
        List<Pair<InsulationContext, InsulationBehavior>> renderers = state.getRenderDataOrDefault(RenderStateData.ARMOR_INSULATION, List.of());
        if (renderers.isEmpty()) return;

        // Same model as the vanilla armor layer
        EquipmentClientInfo.LayerType layerType = slot == EquipmentSlot.LEGS ? EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS : EquipmentClientInfo.LayerType.HUMANOID;
        Model<? super HumanoidRenderState> model = IClientItemExtensions.of(stack).getGenericArmorModel(stack, layerType, models.get(slot));

        for (Pair<InsulationContext, InsulationBehavior> renderer : renderers)
        {
            InsulationBehavior behavior = renderer.getSecond();
            if (renderer.getFirst().slot() != slot || FAILED_BEHAVIORS.contains(behavior)) continue;
            try
            {   behavior.renderArmor(poseStack, collector, light, model, state, renderer.getFirst());
            }
            catch (Exception e)
            {   FAILED_BEHAVIORS.add(behavior);
                ColdSweat.LOGGER.error("Error rendering armor for insulation type {}", renderer.getFirst().insulation().getTypeId(), e);
            }
        }
    }

    public static List<Pair<InsulationContext, InsulationBehavior>> getArmorRenderers(LivingEntity entity)
    {
        List<Pair<InsulationContext, InsulationBehavior>> renderers = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            if (!slot.isArmor()) continue;
            for (InsulationContext context : ItemInsulationManager.getInsulationContexts(entity, slot))
            {
                for (InsulationBehavior behavior : RegisterInsulationBehaviorsEvent.getBehaviors(context.insulation().getTypeId()))
                {
                    if (!FAILED_BEHAVIORS.contains(behavior) && OVERRIDES_RENDER_ARMOR.computeIfAbsent(behavior.getClass(), InsulatedArmorLayer::overridesRenderArmor))
                    {   renderers.add(Pair.of(context, behavior));
                    }
                }
            }
        }
        return renderers;
    }

    private static boolean overridesRenderArmor(Class<?> clazz)
    {
        try
        {   return clazz.getMethod("renderArmor", PoseStack.class, SubmitNodeCollector.class, int.class, Model.class, HumanoidRenderState.class, InsulationContext.class)
                        .getDeclaringClass() != InsulationBehavior.class;
        }
        catch (NoSuchMethodException e)
        {   return false;
        }
    }

    /**
     * Renders the armor model with the given texture, i.e. {@code <namespace>:textures/models/armor/<name>_layer_1.png}
     */
    public static void renderArmorTexture(PoseStack poseStack, SubmitNodeCollector collector, int light, Model<? super HumanoidRenderState> model, HumanoidRenderState state,
                                          Identifier armorResource, float red, float green, float blue, float alpha)
    {
        collector.order(RENDER_ORDER)
                 .submitModel(model, state, poseStack, RenderTypes.armorTranslucent(armorResource), light, OverlayTexture.NO_OVERLAY,
                              ARGB.colorFromFloat(alpha, red, green, blue), null, state.outlineColor, null);
    }
}
