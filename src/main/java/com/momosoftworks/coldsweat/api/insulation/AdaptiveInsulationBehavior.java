package com.momosoftworks.coldsweat.api.insulation;

import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.gui.tooltip.ClientInsulationTooltip;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.util.ResourceLocation;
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
    public void render(GuiGraphics graphics, InsulationContext context)
    {
        // Render base cell
        InsulationBehavior.super.render(graphics, context);
        // Render cell tint overlay
        Insulation insulation = context.insulation();
        double factor = CSMath.clamp(insulation.getDouble(FACTOR), -1, 1);
        if (factor != 0)
        {   ClientInsulationTooltip.renderCellTexture(graphics, factor < 0 ? COLD_OVERLAY : HEAT_OVERLAY, Math.abs(insulation.getAmount()) >= 1, (float) Math.abs(factor));
        }
    }
}
