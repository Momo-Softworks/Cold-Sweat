package com.momosoftworks.coldsweat.api.insulation;

import com.mojang.blaze3d.vertex.PoseStack;
import com.momosoftworks.coldsweat.api.event.core.registry.RegisterInsulationBehaviorsEvent;
import com.momosoftworks.coldsweat.client.gui.tooltip.ClientInsulationTooltip;
import com.momosoftworks.coldsweat.client.renderer.layer.InsulatedArmorLayer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Logic attached to an insulation type. Register with {@link RegisterInsulationBehaviorsEvent}.<br>
 * One behavior handles every instance of its type, so per-instance state should be stored in the instance's NBT.
 */
public interface InsulationBehavior
{
    /**
     * Called every 20 ticks for each equipped instance of the insulation type.
     */
    default void tick(InsulationContext context) {}

    /**
     * Called when an instance of the insulation type is equipped, or its requirements become met.
     */
    default void onEquip(InsulationContext context) {}

    /**
     * Called when an instance of the insulation type is unequipped, or its requirements stop being met.<br>
     * Not called when the entity is removed.
     */
    default void onUnequip(InsulationContext context) {}

    /**
     * Called when the wearer is hurt, for each active instance of the insulation type. Server-side only.<br>
     * Fired after insulation damage multipliers, but before armor reduction.
     */
    default void onDamage(InsulationContext context, LivingIncomingDamageEvent event) {}

    /**
     * Called when the wearer hurts another entity, directly or with a projectile, for each active instance of the insulation type. Server-side only.<br>
     * Fired after insulation damage multipliers, but before damage reduction from armor.
     */
    default void onAttack(InsulationContext context, LivingIncomingDamageEvent event) {}

    /**
     * Called when the wearer dies, for each active instance of the insulation type. Server-side only.
     */
    default void onDeath(InsulationContext context, LivingDeathEvent event) {}

    /**
     * Called on both sides, when the sewing table checks whether an insulator can be sewn onto armor.<br>
     * The context holds a new instance, the player using the table, and no equipment slot.
     * @return False to prevent the insulator from being sewn onto the armor
     */
    default boolean canApply(InsulationContext context)
    {   return true;
    }

    /**
     * Called when an insulator with the insulation type is sewn onto armor. Server-side only.<br>
     * The context holds the player using the sewing table, and no equipment slot.
     */
    default void onApplied(InsulationContext context) {}

    /**
     * Called when an insulator with the insulation type is removed from armor by shears,
     * or because the armor no longer has enough insulation slots. Server-side only.
     */
    default void onRemoved(InsulationContext context) {}

    /**
     * <p>Renders over armor worn by players, each frame, whether or not the instance is active.<br>
     * Use {@link InsulatedArmorLayer#renderArmorTexture} to render a texture on the armor's model.</p>
     * <b>Overrides must also be annotated with {@code @OnlyIn(Dist.CLIENT)}!</b>
     * @param model The armor's model, already posed
     */
    @OnlyIn(Dist.CLIENT)
    default void renderArmor(PoseStack poseStack, MultiBufferSource buffer, int light, Model model, InsulationContext context) {}

    /**
     * <p>Renders a cell of this insulation type in an item's tooltip, at the origin.<br>
     * Texture path is derived from {@code <namespace>:textures/insulation_type/<path>.png}.</p>
     * <b>Overrides must also be annotated with {@code @OnlyIn(Dist.CLIENT)}!</b>
     */
    @OnlyIn(Dist.CLIENT)
    default void renderTooltip(GuiGraphics graphics, InsulationContext context)
    {   ClientInsulationTooltip.renderCellTexture(graphics, context.insulation().getTypeId(), Math.abs(context.insulation().getAmount()) >= 1, 1f);
    }
}
