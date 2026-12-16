package com.momosoftworks.coldsweat.compat.kubejs.event;

import com.mojang.blaze3d.vertex.PoseStack;
import com.momosoftworks.coldsweat.api.event.core.registry.RegisterInsulationBehaviorsEvent;
import com.momosoftworks.coldsweat.api.insulation.InsulationBehavior;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import dev.latvian.mods.kubejs.event.KubeEvent;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class InsulationBehaviorsEventJS implements KubeEvent
{
    private final RegisterInsulationBehaviorsEvent event;

    public InsulationBehaviorsEventJS(RegisterInsulationBehaviorsEvent event)
    {   this.event = event;
    }

    public void tick(String type, Consumer<InsulationContext> callback)
    {
        event.register(ResourceLocation.parse(type), new InsulationBehavior()
        {
            @Override
            public void tick(InsulationContext context)
            {   callback.accept(context);
            }
        });
    }

    public void onEquip(String type, Consumer<InsulationContext> callback)
    {
        event.register(ResourceLocation.parse(type), new InsulationBehavior()
        {
            @Override
            public void onEquip(InsulationContext context)
            {   callback.accept(context);
            }
        });
    }

    public void onUnequip(String type, Consumer<InsulationContext> callback)
    {
        event.register(ResourceLocation.parse(type), new InsulationBehavior()
        {
            @Override
            public void onUnequip(InsulationContext context)
            {   callback.accept(context);
            }
        });
    }

    public void onDamage(String type, BiConsumer<InsulationContext, LivingIncomingDamageEvent> callback)
    {
        event.register(ResourceLocation.parse(type), new InsulationBehavior()
        {
            @Override
            public void onDamage(InsulationContext context, LivingIncomingDamageEvent hurtEvent)
            {   callback.accept(context, hurtEvent);
            }
        });
    }

    public void onAttack(String type, BiConsumer<InsulationContext, LivingIncomingDamageEvent> callback)
    {
        event.register(ResourceLocation.parse(type), new InsulationBehavior()
        {
            @Override
            public void onAttack(InsulationContext context, LivingIncomingDamageEvent hurtEvent)
            {   callback.accept(context, hurtEvent);
            }
        });
    }

    public void onDeath(String type, BiConsumer<InsulationContext, LivingDeathEvent> callback)
    {
        event.register(ResourceLocation.parse(type), new InsulationBehavior()
        {
            @Override
            public void onDeath(InsulationContext context, LivingDeathEvent deathEvent)
            {   callback.accept(context, deathEvent);
            }
        });
    }

    public void canApply(String type, Predicate<InsulationContext> callback)
    {
        event.register(ResourceLocation.parse(type), new InsulationBehavior()
        {
            @Override
            public boolean canApply(InsulationContext context)
            {   return callback.test(context);
            }
        });
    }

    public void onApplied(String type, Consumer<InsulationContext> callback)
    {
        event.register(ResourceLocation.parse(type), new InsulationBehavior()
        {
            @Override
            public void onApplied(InsulationContext context)
            {   callback.accept(context);
            }
        });
    }

    public void onRemoved(String type, Consumer<InsulationContext> callback)
    {
        event.register(ResourceLocation.parse(type), new InsulationBehavior()
        {
            @Override
            public void onRemoved(InsulationContext context)
            {   callback.accept(context);
            }
        });
    }

    public void renderArmor(String type, ArmorRenderer callback)
    {
        event.register(ResourceLocation.parse(type), new InsulationBehavior()
        {
            @Override
            @OnlyIn(Dist.CLIENT)
            public void renderArmor(PoseStack poseStack, MultiBufferSource buffer, int light, Model model, InsulationContext context)
            {   callback.render(poseStack, buffer, light, model, context);
            }
        });
    }

    public void renderTooltip(String type, CellRenderer callback)
    {
        event.register(ResourceLocation.parse(type), new InsulationBehavior()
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
