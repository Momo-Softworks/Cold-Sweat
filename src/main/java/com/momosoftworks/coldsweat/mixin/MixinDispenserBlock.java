package com.momosoftworks.coldsweat.mixin;

import com.google.common.collect.ImmutableList;
import com.momosoftworks.coldsweat.common.block.SoulStalkBlock;
import com.momosoftworks.coldsweat.data.tag.ModItemTags;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Lets any item in the {@code grows_soul_stalk} tag grow soul stalks when dispensed.<br>
 * The item's own dispense behaviors are used if there is no soul stalk in front of the dispenser
 */
@Mixin(DispenserBlock.class)
public class MixinDispenserBlock
{
    @Inject(method = "getDispenseMethods", at = @At("RETURN"), cancellable = true)
    private void addSoulStalkGrowing(ServerLevel level, ItemStack stack, CallbackInfoReturnable<List<DispenseBehavior>> cir)
    {
        if (stack.is(ModItemTags.GROWS_SOUL_STALK))
        {
            cir.setReturnValue(ImmutableList.<DispenseBehavior>builder()
                                            .add(SoulStalkBlock.GrowDispenseBehavior.INSTANCE)
                                            .addAll(cir.getReturnValue())
                                            .build());
        }
    }
}
