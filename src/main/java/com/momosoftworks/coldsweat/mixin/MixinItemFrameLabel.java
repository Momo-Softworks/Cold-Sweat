package com.momosoftworks.coldsweat.mixin;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.gui.Overlays;
import com.momosoftworks.coldsweat.common.item.ThermometerItem;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.util.world.WorldHelper;
import net.minecraft.client.renderer.IRenderTypeBuffer;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.ItemFrameEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.Color;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ItemFrameRenderer.class)
public class MixinItemFrameLabel
{
    private static int LABEL_ENTITY = -1;
    private static long LABEL_TIMESTAMP = 0;
    private static double LABEL_TEMP = 0;

    @ModifyArg(index = 1, method = "renderNameTag(Lnet/minecraft/entity/item/ItemFrameEntity;Lnet/minecraft/util/text/ITextComponent;Lcom/mojang/blaze3d/matrix/MatrixStack;Lnet/minecraft/client/renderer/IRenderTypeBuffer;I)V",
               at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;renderNameTag(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/text/ITextComponent;Lcom/mojang/blaze3d/matrix/MatrixStack;Lnet/minecraft/client/renderer/IRenderTypeBuffer;I)V"))
    private ITextComponent modifyItemFrameLabel(Entity entity, ITextComponent original, MatrixStack matrixStack, IRenderTypeBuffer buffer, int packedLight)
    {
        if (entity instanceof ItemFrameEntity && ((ItemFrameEntity) entity).getItem().getItem() instanceof ThermometerItem)
        {
            // Only refresh once per second, since getting the temperature is too costly to do every frame
            long gameTime = entity.level.getGameTime();
            if (entity.getId() != LABEL_ENTITY || Math.abs(gameTime - LABEL_TIMESTAMP) >= 20)
            {
                LABEL_ENTITY = entity.getId();
                LABEL_TIMESTAMP = gameTime;
                LABEL_TEMP = WorldHelper.getTemperatureAt(entity.level, entity.blockPosition());
            }
            double worldTemp = LABEL_TEMP;
            double minTemp = ConfigSettings.MIN_TEMP.get();
            double maxTemp = ConfigSettings.MAX_TEMP.get();
            Temperature.Units units = ConfigSettings.UNITS.get();
            Style tempColor = Style.EMPTY.withColor(Color.fromRgb(Overlays.getWorldTempColor(worldTemp, minTemp, maxTemp)));
            int convertedTemp = (int) Temperature.convert(worldTemp, Temperature.Units.MC, units, true) + ConfigSettings.TEMP_OFFSET.get();
            return new StringTextComponent(convertedTemp + " " + units.getFormattedName().getString()).withStyle(tempColor);
        }
        return original;
    }

    @Redirect(method = "shouldShowName(Lnet/minecraft/entity/item/ItemFrameEntity;)Z", at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;hasCustomHoverName()Z"))
    private boolean alwaysShowThermometerName(ItemStack instance)
    {
        if (instance.getItem() instanceof ThermometerItem)
        {   return true;
        }
        return instance.hasCustomHoverName();
    }
}
