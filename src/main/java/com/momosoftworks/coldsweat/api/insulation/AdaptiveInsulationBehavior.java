package com.momosoftworks.coldsweat.api.insulation;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.gui.tooltip.ClientInsulationTooltip;
import com.momosoftworks.coldsweat.client.renderer.layer.InsulatedArmorLayer;
import com.momosoftworks.coldsweat.common.item.ChameleonArmorItem;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.renderer.model.Model;
import net.minecraft.client.renderer.IRenderTypeBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.inventory.EquipmentSlotType;
import net.minecraft.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

public class AdaptiveInsulationBehavior implements InsulationBehavior
{
    public static final ResourceLocation TYPE = new ResourceLocation(ColdSweat.MOD_ID, "adaptive");
    public static final String FACTOR = "factor";
    public static final String ADAPTATION_SPEED = "adaptation_speed";

    public static final ResourceLocation COLD_OVERLAY = new ResourceLocation(TYPE.getNamespace(), TYPE.getPath() + "_cold");
    public static final ResourceLocation HEAT_OVERLAY = new ResourceLocation(TYPE.getNamespace(), TYPE.getPath() + "_heat");

    public static final ResourceLocation COLD_ARMOR_LAYER_1 = new ResourceLocation(ColdSweat.MOD_ID, "textures/models/armor/chameleon_layer_1_blue.png");
    public static final ResourceLocation COLD_ARMOR_LAYER_2 = new ResourceLocation(ColdSweat.MOD_ID, "textures/models/armor/chameleon_layer_2_blue.png");
    public static final ResourceLocation HEAT_ARMOR_LAYER_1 = new ResourceLocation(ColdSweat.MOD_ID, "textures/models/armor/chameleon_layer_1_red.png");
    public static final ResourceLocation HEAT_ARMOR_LAYER_2 = new ResourceLocation(ColdSweat.MOD_ID, "textures/models/armor/chameleon_layer_2_red.png");

    @Override
    public void tick(InsulationContext context)
    {
        if (context.isClientSide()) return;

        LivingEntity entity = context.entity();
        Insulation insulation = context.insulation();
        double worldTemp = Temperature.get(entity, Temperature.Trait.WORLD);
        double minTemp = Temperature.get(entity, Temperature.Trait.FREEZING_POINT);
        double maxTemp = Temperature.get(entity, Temperature.Trait.BURNING_POINT);

        double factor = insulation.getDouble(FACTOR);
        double tempFactor = CSMath.blend(-1, 1, worldTemp, minTemp, maxTemp);
        double adaptSpeed = insulation.getDouble(ADAPTATION_SPEED);
        // Adapt towards neutral when habitable
        if (CSMath.betweenInclusive(tempFactor, -0.5, 0.5))
        {   insulation.getNBT().putDouble(FACTOR, CSMath.shrink(factor, adaptSpeed));
            return;
        }
        // Double speed when adapting to opposite temperature
        if (CSMath.sign(factor) != CSMath.sign(tempFactor))
        {   adaptSpeed *= 2;
        }
        insulation.getNBT().putDouble(FACTOR, CSMath.clamp(factor + adaptSpeed * CSMath.sign(tempFactor), -1, 1));
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void renderArmor(MatrixStack poseStack, IRenderTypeBuffer buffer, int light, Model model, InsulationContext context)
    {
        // Only tints chameleon armor's own insulation
        if (context.slot() == null || context.insulator() != null || !(context.armor().getItem() instanceof ChameleonArmorItem))
        {   return;
        }
        double factor = CSMath.clamp(context.insulation().getDouble(FACTOR), -1, 1);
        if (factor == 0) return;
        boolean legs = context.slot() == EquipmentSlotType.LEGS;
        ResourceLocation texture = factor < 0
                                   ? (legs ? COLD_ARMOR_LAYER_2 : COLD_ARMOR_LAYER_1)
                                   : (legs ? HEAT_ARMOR_LAYER_2 : HEAT_ARMOR_LAYER_1);
        InsulatedArmorLayer.renderArmorTexture(poseStack, buffer, light, model, texture, 1f, 1f, 1f, (float) Math.abs(factor));
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void renderTooltip(GuiGraphics graphics, InsulationContext context)
    {
        // Render base cell
        InsulationBehavior.super.renderTooltip(graphics, context);
        // Render cell tint overlay
        Insulation insulation = context.insulation();
        double factor = CSMath.clamp(insulation.getDouble(FACTOR), -1, 1);
        if (factor != 0)
        {   ClientInsulationTooltip.renderCellTexture(graphics, factor < 0 ? COLD_OVERLAY : HEAT_OVERLAY, Math.abs(insulation.getAmount()) >= 1, (float) Math.abs(factor));
        }
    }
}
