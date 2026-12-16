package com.momosoftworks.coldsweat.client.renderer.layer;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import com.mojang.blaze3d.matrix.MatrixStack;
import com.mojang.blaze3d.vertex.IVertexBuilder;
import net.minecraft.client.renderer.vertex.VertexFormat;
import com.mojang.datafixers.util.Pair;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.event.core.registry.RegisterInsulationBehaviorsEvent;
import com.momosoftworks.coldsweat.api.insulation.InsulationBehavior;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.common.capability.handler.ItemInsulationManager;
import net.minecraft.client.renderer.entity.model.BipedModel;
import net.minecraft.client.renderer.model.Model;
import net.minecraft.client.renderer.IRenderTypeBuffer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.IEntityRenderer;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.ResourceLocation;
import net.minecraft.inventory.EquipmentSlotType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.ForgeHooksClient;
import org.lwjgl.opengl.GL11;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Calls {@link InsulationBehavior#renderArmor} for insulation on worn armor
 */
public class InsulatedArmorLayer<T extends LivingEntity, M extends BipedModel<T>, A extends BipedModel<T>> extends LayerRenderer<T, M>
{
    private static final Set<InsulationBehavior> FAILED_BEHAVIORS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<Class<?>, Boolean> OVERRIDES_RENDER_ARMOR = new ConcurrentHashMap<>();

    private final A innerModel;
    private final A outerModel;

    public InsulatedArmorLayer(IEntityRenderer<T, M> renderer, A innerModel, A outerModel)
    {
        super(renderer);
        this.innerModel = innerModel;
        this.outerModel = outerModel;
    }

    @Override
    public void render(MatrixStack poseStack, IRenderTypeBuffer buffer, int light, T entity,
                       float pLimbSwing, float pLimbSwingAmount, float pPartialTicks, float pAgeInTicks,
                       float pNetHeadYaw, float pHeadPitch)
    {
        this.renderArmorPiece(poseStack, buffer, entity, EquipmentSlotType.CHEST, light);
        this.renderArmorPiece(poseStack, buffer, entity, EquipmentSlotType.LEGS, light);
        this.renderArmorPiece(poseStack, buffer, entity, EquipmentSlotType.FEET, light);
        this.renderArmorPiece(poseStack, buffer, entity, EquipmentSlotType.HEAD, light);
    }

    protected void renderArmorPiece(MatrixStack poseStack, IRenderTypeBuffer buffer, T livingEntity, EquipmentSlotType slot, int light)
    {
        ItemStack itemstack = livingEntity.getItemBySlot(slot);
        if (!(itemstack.getItem() instanceof ArmorItem) || ((ArmorItem) itemstack.getItem()).getSlot() != slot)
        {   return;
        }
        List<Pair<InsulationContext, InsulationBehavior>> renderers = getArmorRenderers(livingEntity, slot);
        if (renderers.isEmpty()) return;

        // Same model as the vanilla armor layer
        A defaultModel = this.usesInnerModel(slot) ? innerModel : outerModel;
        A model = ForgeHooksClient.getArmorModel(livingEntity, itemstack, slot, defaultModel);
        this.getParentModel().copyPropertiesTo(model);
        this.setPartVisibilities(model, slot);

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

    protected static List<Pair<InsulationContext, InsulationBehavior>> getArmorRenderers(LivingEntity entity, EquipmentSlotType slot)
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
        {   return clazz.getMethod("renderArmor", MatrixStack.class, IRenderTypeBuffer.class, int.class, Model.class, InsulationContext.class).getDeclaringClass() != InsulationBehavior.class;
        }
        catch (NoSuchMethodException e)
        {   return false;
        }
    }

    /**
     * Renders the armor model with the given texture, i.e. {@code <namespace>:textures/models/armor/<name>_layer_1.png}
     */
    public static void renderArmorTexture(MatrixStack poseStack, IRenderTypeBuffer buffer, int light, Model model, ResourceLocation armorResource,
                                          float red, float green, float blue, float alpha)
    {
        IVertexBuilder vertexconsumer = buffer.getBuffer(ArmorRenderType.armorTranslucent(armorResource));
        model.renderToBuffer(poseStack, vertexconsumer, light, OverlayTexture.NO_OVERLAY, red, green, blue, alpha);
    }

    protected boolean usesInnerModel(EquipmentSlotType slot)
    {   return slot == EquipmentSlotType.LEGS;
    }

    protected void setPartVisibilities(BipedModel<T> pModel, EquipmentSlotType pSlot)
    {
        pModel.setAllVisible(false);
        switch (pSlot)
        {
            case HEAD :
            {   pModel.head.visible = true;
                pModel.hat.visible = true;
                break;
            }
            case CHEST :
            {   pModel.body.visible = true;
                pModel.rightArm.visible = true;
                pModel.leftArm.visible = true;
                break;
            }
            case LEGS :
            {   pModel.body.visible = true;
                pModel.rightLeg.visible = true;
                pModel.leftLeg.visible = true;
                break;
            }
            case FEET :
            {   pModel.rightLeg.visible = true;
                pModel.leftLeg.visible = true;
                break;
            }
        }
    }

    private static final class ArmorRenderType extends RenderType
    {
        // Same view offset as vanilla armor, so it lines up with the armor's base layer
        private static final Map<ResourceLocation, RenderType> ARMOR_TRANSLUCENT = new HashMap<>();

        static RenderType armorTranslucent(ResourceLocation armorTexture)
        {
            return ARMOR_TRANSLUCENT.computeIfAbsent(armorTexture, texture ->
                create("cold_sweat_armor_translucent", DefaultVertexFormats.NEW_ENTITY, GL11.GL_QUADS, 256, true, true,
                       State.builder()
                            .setTextureState(new TextureState(texture, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setDiffuseLightingState(DIFFUSE_LIGHTING)
                            .setAlphaState(DEFAULT_ALPHA)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                            .createCompositeState(true)));
        }

        private ArmorRenderType(String name, VertexFormat format, int mode, int bufferSize,
                                boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState, Runnable clearState)
        {   super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }
    }
}
