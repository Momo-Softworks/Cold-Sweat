package com.momosoftworks.coldsweat.api.insulation;

import com.momosoftworks.coldsweat.api.event.core.registry.RegisterInsulationBehaviorsEvent;
import com.momosoftworks.coldsweat.client.gui.tooltip.ClientInsulationTooltip;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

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
     * <p>Renders a cell of this insulation type in an item's tooltip, at the origin.<br>
     * Texture path is derived from {@code <namespace>:textures/insulation_type/<path>.png}.</p>
     * <b>Overrides must also be annotated with {@code @OnlyIn(Dist.CLIENT)}!</b>
     */
    @OnlyIn(Dist.CLIENT)
    default void render(GuiGraphics graphics, InsulationContext context)
    {   ClientInsulationTooltip.renderCellTexture(graphics, context.insulation().getTypeId(), Math.abs(context.insulation().getAmount()) >= 1, 1f);
    }
}
