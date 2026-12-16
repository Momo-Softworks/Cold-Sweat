package com.momosoftworks.coldsweat.compat.kubejs.event;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.momosoftworks.coldsweat.api.event.core.registry.RegisterInsulationBehaviorsEvent;
import com.momosoftworks.coldsweat.api.insulation.InsulationBehavior;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import dev.latvian.kubejs.event.EventJS;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.renderer.model.Model;
import net.minecraft.client.renderer.IRenderTypeBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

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

    public void onDamage(String type, BiConsumer<InsulationContext, LivingHurtEvent> callback)
    {
        event.register(new ResourceLocation(type), new InsulationBehavior()
        {
            @Override
            public void onDamage(InsulationContext context, LivingHurtEvent hurtEvent)
            {   callback.accept(context, hurtEvent);
            }
        });
    }

    public void onAttack(String type, BiConsumer<InsulationContext, LivingHurtEvent> callback)
    {
        event.register(new ResourceLocation(type), new InsulationBehavior()
        {
            @Override
            public void onAttack(InsulationContext context, LivingHurtEvent hurtEvent)
            {   callback.accept(context, hurtEvent);
            }
        });
    }

    public void onDeath(String type, BiConsumer<InsulationContext, LivingDeathEvent> callback)
    {
        event.register(new ResourceLocation(type), new InsulationBehavior()
        {
            @Override
            public void onDeath(InsulationContext context, LivingDeathEvent deathEvent)
            {   callback.accept(context, deathEvent);
            }
        });
    }

    public void canApply(String type, Predicate<InsulationContext> callback)
    {
        event.register(new ResourceLocation(type), new InsulationBehavior()
        {
            @Override
            public boolean canApply(InsulationContext context)
            {   return callback.test(context);
            }
        });
    }

    public void onApplied(String type, Consumer<InsulationContext> callback)
    {
        event.register(new ResourceLocation(type), new InsulationBehavior()
        {
            @Override
            public void onApplied(InsulationContext context)
            {   callback.accept(context);
            }
        });
    }

    public void onRemoved(String type, Consumer<InsulationContext> callback)
    {
        event.register(new ResourceLocation(type), new InsulationBehavior()
        {
            @Override
            public void onRemoved(InsulationContext context)
            {   callback.accept(context);
            }
        });
    }

    public void renderArmor(String type, ArmorRenderer callback)
    {
        event.register(new ResourceLocation(type), new InsulationBehavior()
        {
            @Override
            @OnlyIn(Dist.CLIENT)
            public void renderArmor(MatrixStack poseStack, IRenderTypeBuffer buffer, int light, Model model, InsulationContext context)
            {   callback.render(poseStack, buffer, light, model, context);
            }
        });
    }

    public void renderTooltip(String type, CellRenderer callback)
    {
        event.register(new ResourceLocation(type), new InsulationBehavior()
        {
            @Override
            @OnlyIn(Dist.CLIENT)
            public void renderTooltip(GuiGraphics graphics, InsulationContext context)
            {   callback.render(graphics, context);
            }
        });
    }

    // Graphics is typed as Object, so this class can load on dedicated servers
    @FunctionalInterface
    public interface CellRenderer
    {   void render(Object graphics, InsulationContext context);
    }

    // Client types are typed as Object, for the same reason
    @FunctionalInterface
    public interface ArmorRenderer
    {   void render(Object poseStack, Object buffer, int light, Object model, InsulationContext context);
    }
}
