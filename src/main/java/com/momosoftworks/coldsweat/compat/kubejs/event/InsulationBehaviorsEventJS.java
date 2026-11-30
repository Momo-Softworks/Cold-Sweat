package com.momosoftworks.coldsweat.compat.kubejs.event;

import com.momosoftworks.coldsweat.api.event.core.registry.RegisterInsulationBehaviorsEvent;
import com.momosoftworks.coldsweat.api.insulation.InsulationBehavior;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import dev.latvian.mods.kubejs.event.EventJS;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.function.Consumer;

public class InsulationBehaviorsEventJS extends EventJS
{
    private final RegisterInsulationBehaviorsEvent event;

    public InsulationBehaviorsEventJS(RegisterInsulationBehaviorsEvent event)
    {   this.event = event;
    }

    public void tick(String type, Consumer<InsulationContext> callback)
    {
        event.register(new ResourceLocation(type), new InsulationBehavior()
        {
            @Override
            public void tick(InsulationContext context)
            {   callback.accept(context);
            }
        });
    }

    public void onEquip(String type, Consumer<InsulationContext> callback)
    {
        event.register(new ResourceLocation(type), new InsulationBehavior()
        {
            @Override
            public void onEquip(InsulationContext context)
            {   callback.accept(context);
            }
        });
    }

    public void onUnequip(String type, Consumer<InsulationContext> callback)
    {
        event.register(new ResourceLocation(type), new InsulationBehavior()
        {
            @Override
            public void onUnequip(InsulationContext context)
            {   callback.accept(context);
            }
        });
    }

    public void render(String type, CellRenderer callback)
    {
        event.register(new ResourceLocation(type), new InsulationBehavior()
        {
            @Override
            @OnlyIn(Dist.CLIENT)
            public void render(GuiGraphics graphics, InsulationContext context)
            {   callback.render(graphics, context);
            }
        });
    }

    // Graphics is typed as Object, so this class can load on dedicated servers
    @FunctionalInterface
    public interface CellRenderer
    {   void render(Object graphics, InsulationContext context);
    }
}
