package com.momosoftworks.coldsweat.mixin.compat;

import com.momosoftworks.coldsweat.compat.CompatManager;
import com.momosoftworks.coldsweat.util.registries.ModItems;
import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.crafting.StrictNBTIngredient;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import toughasnails.block.entity.WaterPurifierBlockEntity;
import toughasnails.crafting.WaterPurifierRecipe;

/**
 * Matches waterskins by purity alone, since recipes don't expect them to have a temperature or damage
 */
@Mixin(WaterPurifierRecipe.class)
public class MixinTaNWaterPurifier
{
    @Shadow(remap = false) @Final
    protected StrictNBTIngredient ingredient;

    @Inject(method = {"matches", "m_5818_"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void matchWaterskin(Container container, Level level, CallbackInfoReturnable<Boolean> cir)
    {
        ItemStack stack = container.getItem(0);
        ItemStack recipeInput = this.ingredient.getItems()[0];
        if (stack.is(ModItems.FILLED_WATERSKIN) && CompatManager.Thirst.hasPurity(stack)
        && recipeInput.is(ModItems.FILLED_WATERSKIN) && CompatManager.Thirst.hasPurity(recipeInput))
        {   cir.setReturnValue(CompatManager.Thirst.getPurity(stack) == CompatManager.Thirst.getPurity(recipeInput));
        }
    }

    @Mixin(WaterPurifierBlockEntity.class)
    public static class Output
    {
        @Shadow(remap = false)
        private NonNullList<ItemStack> items;

        // Keep the waterskin's temperature and remaining uses
        @ModifyVariable(method = "filter", at = @At("STORE"), ordinal = 1, remap = false)
        private ItemStack purifyWaterskin(ItemStack result)
        {
            ItemStack input = this.items.get(0);
            if (input.is(ModItems.FILLED_WATERSKIN)
            && result.is(ModItems.FILLED_WATERSKIN) && CompatManager.Thirst.hasPurity(result))
            {
                ItemStack purified = input.copy();
                purified.setCount(result.getCount());
                return CompatManager.Thirst.setPurity(purified, CompatManager.Thirst.getPurity(result));
            }
            return result;
        }
    }
}
