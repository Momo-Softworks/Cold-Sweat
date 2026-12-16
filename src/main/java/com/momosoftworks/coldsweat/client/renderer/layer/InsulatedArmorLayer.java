package com.momosoftworks.coldsweat.client.renderer.layer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.datafixers.util.Pair;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.event.core.registry.RegisterInsulationBehaviorsEvent;
import com.momosoftworks.coldsweat.api.insulation.InsulationBehavior;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.common.capability.handler.ItemInsulationManager;
import net.minecraft.Util;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Calls {@link InsulationBehavior#renderArmor} for insulation on worn armor
 */
public class InsulatedArmorLayer<T extends LivingEntity, M extends HumanoidModel<T>, A extends HumanoidModel<T>> extends RenderLayer<T, M>
{
    private static final Set<InsulationBehavior> FAILED_BEHAVIORS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<Class<?>, Boolean> OVERRIDES_RENDER_ARMOR = new ConcurrentHashMap<>();

    private final A innerModel;
    private final A outerModel;

    public InsulatedArmorLayer(RenderLayerParent<T, M> renderer, A innerModel, A outerModel)
    {
        super(renderer);
        this.innerModel = innerModel;
        this.outerModel = outerModel;
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int light, T entity,
                       float pLimbSwing, float pLimbSwingAmount, float pPartialTicks, float pAgeInTicks,
                       float pNetHeadYaw, float pHeadPitch)
    {
        this.renderArmorPiece(poseStack, buffer, entity, EquipmentSlot.CHEST, light);
        this.renderArmorPiece(poseStack, buffer, entity, EquipmentSlot.LEGS, light);
        this.renderArmorPiece(poseStack, buffer, entity, EquipmentSlot.FEET, light);
        this.renderArmorPiece(poseStack, buffer, entity, EquipmentSlot.HEAD, light);
    }

    protected void renderArmorPiece(PoseStack poseStack, MultiBufferSource buffer, T livingEntity, EquipmentSlot slot, int light)
    {
        ItemStack itemstack = livingEntity.getItemBySlot(slot);
        if (!(itemstack.getItem() instanceof ArmorItem armorItem) || armorItem.getEquipmentSlot() != slot)
        {   return;
        }
        List<Pair<InsulationContext, InsulationBehavior>> renderers = getArmorRenderers(livingEntity, slot);
        if (renderers.isEmpty()) return;

        // Same model as the vanilla armor layer
        A defaultModel = this.usesInnerModel(slot) ? innerModel : outerModel;
        this.getParentModel().copyPropertiesTo(defaultModel);
        this.setPartVisibilities(defaultModel, slot);
        Model model = ClientHooks.getArmorModel(livingEntity, itemstack, slot, defaultModel);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (Pair<InsulationContext, InsulationBehavior> renderer : renderers)
        {
            InsulationBehavior behavior = renderer.getSecond();
            try
            {   behavior.renderArmor(poseStack, buffer, light, model, renderer.getFirst());
            }
            catch (Exception e)
            {   FAILED_BEHAVIORS.add(behavior);
                ColdSweat.LOGGER.error("Error rendering armor for insulation type {}", renderer.getFirst().insulation().getTypeId(), e);
            }
        }
        RenderSystem.disableBlend();
    }

    protected static List<Pair<InsulationContext, InsulationBehavior>> getArmorRenderers(LivingEntity entity, EquipmentSlot slot)
    {
        List<Pair<InsulationContext, InsulationBehavior>> renderers = new ArrayList<>();
        for (InsulationContext context : ItemInsulationManager.getInsulationContexts(entity, slot))
        {
            for (InsulationBehavior behavior : RegisterInsulationBehaviorsEvent.getBehaviors(context.insulation().getTypeId()))
            {
                if (!FAILED_BEHAVIORS.contains(behavior) && OVERRIDES_RENDER_ARMOR.computeIfAbsent(behavior.getClass(), InsulatedArmorLayer::overridesRenderArmor))
                {   renderers.add(Pair.of(context, behavior));
                }
            }
        }
        return renderers;
    }

    private static boolean overridesRenderArmor(Class<?> clazz)
    {
        try
        {   return clazz.getMethod("renderArmor", PoseStack.class, MultiBufferSource.class, int.class, Model.class, InsulationContext.class).getDeclaringClass() != InsulationBehavior.class;
        }
        catch (NoSuchMethodException e)
        {   return false;
        }
    }

    /**
     * Renders the armor model with the given texture, i.e. {@code <namespace>:textures/models/armor/<name>_layer_1.png}
     */
    public static void renderArmorTexture(PoseStack poseStack, MultiBufferSource buffer, int light, Model model, ResourceLocation armorResource,
                                          float red, float green, float blue, float alpha)
    {
        VertexConsumer vertexconsumer = buffer.getBuffer(ArmorRenderType.ARMOR_TRANSLUCENT.apply(armorResource));
        model.renderToBuffer(poseStack, vertexconsumer, light, OverlayTexture.NO_OVERLAY, FastColor.ARGB32.colorFromFloat(alpha, red, green, blue));
    }

    protected boolean usesInnerModel(EquipmentSlot slot)
    {   return slot == EquipmentSlot.LEGS;
    }

    protected void setPartVisibilities(HumanoidModel<T> pModel, EquipmentSlot pSlot)
    {
        pModel.setAllVisible(false);
        switch (pSlot)
        {
            case HEAD ->
            {   pModel.head.visible = true;
                pModel.hat.visible = true;
            }
            case CHEST ->
            {   pModel.body.visible = true;
                pModel.rightArm.visible = true;
                pModel.leftArm.visible = true;
            }
            case LEGS ->
            {   pModel.body.visible = true;
                pModel.rightLeg.visible = true;
                pModel.leftLeg.visible = true;
            }
            case FEET ->
            {   pModel.rightLeg.visible = true;
                pModel.leftLeg.visible = true;
            }
        }
    }

    private static final class ArmorRenderType extends RenderType
    {
        // Same view offset as vanilla armor, so it lines up with the armor's base layer
        static final Function<ResourceLocation, RenderType> ARMOR_TRANSLUCENT = Util.memoize(texture ->
                create("cold_sweat_armor_translucent", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, true,
                       CompositeState.builder()
                                     .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                                     .setTextureState(new TextureStateShard(texture, false, false))
                                     .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                                     .setCullState(NO_CULL)
                                     .setLightmapState(LIGHTMAP)
                                     .setOverlayState(OVERLAY)
                                     .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                                     .createCompositeState(true)));

        private ArmorRenderType(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize,
                                boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState, Runnable clearState)
        {   super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }
    }
}
