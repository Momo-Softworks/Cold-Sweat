package com.momosoftworks.coldsweat.compat.kubejs;

import java.util.stream.Collectors;
import java.util.Arrays;
import com.momosoftworks.coldsweat.api.registry.TempModifierRegistry;
import com.momosoftworks.coldsweat.api.temperature.modifier.TempModifier;
import com.momosoftworks.coldsweat.api.util.placement.Placement;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.renderer.layer.InsulatedArmorLayer;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.common.capability.handler.ItemInsulationManager;
import com.momosoftworks.coldsweat.core.init.AttributeInit;
import com.momosoftworks.coldsweat.util.serialization.DynamicHolder;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import com.momosoftworks.coldsweat.util.world.WorldHelper;
import com.mojang.blaze3d.matrix.MatrixStack;
import dev.latvian.kubejs.world.BlockContainerJS;
import dev.latvian.kubejs.world.WorldJS;
import net.minecraft.client.renderer.IRenderTypeBuffer;
import net.minecraft.client.renderer.model.Model;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.attributes.Attribute;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.List;

public class KubeBindings
{
    public static DynamicHolder<?> getConfigSetting(String id)
    {   return ConfigSettings.getSetting(new ResourceLocation(id));
    }

    public static DynamicRegistries getRegistryAccess()
    {   return RegistryHelper.getDynamicRegistries();
    }

    public static double getTemperature(Entity entity, String trait)
    {
        if (entity instanceof LivingEntity)
        {   return Temperature.get(((LivingEntity) entity), Temperature.Trait.fromID(trait));
        }
        return 0;
    }

    public static void setTemperature(Entity entity, String trait, double temperature)
    {
        if (entity instanceof LivingEntity)
        {   Temperature.set(((LivingEntity) entity), Temperature.Trait.fromID(trait), temperature);
        }
    }

    public static double convertTemperature(double temperature, String from, String to, boolean absolute)
    {   return Temperature.convert(temperature, Temperature.Units.fromID(from), Temperature.Units.fromID(to), absolute);
    }

    @Nullable
    public static TempModifier createModifier(String id)
    {   return TempModifierRegistry.getValue(new ResourceLocation(id)).orElse(null);
    }

    public static void addModifier(Entity entity, TempModifier modifier, String trait)
    {
        if (entity instanceof LivingEntity)
        {   Temperature.addModifier(((LivingEntity) entity), modifier, Temperature.Trait.fromID(trait), Placement.LAST);
        }
    }

    public static List<TempModifier> getModifiers(Entity entity, String id, String trait)
    {
        if (entity instanceof LivingEntity)
        {
            ResourceLocation modifierId = new ResourceLocation(id);
            return Temperature.getModifiers(((LivingEntity) entity), Temperature.Trait.fromID(trait), mod -> mod.getID().equals(modifierId));
        }
        return null;
    }

    public static Temperature.Trait getTrait(String id)
    {   return Temperature.Trait.fromID(id);
    }

    public static List<InsulationContext> getInsulation(Entity entity)
    {
        if (!(entity instanceof LivingEntity))
        {   return Arrays.asList();
        }
        LivingEntity living = (LivingEntity) entity;
        return ItemInsulationManager.getInsulationContexts(living);
    }

    public static List<InsulationContext> getInsulation(Entity entity, String type)
    {
        if (!(entity instanceof LivingEntity))
        {   return Arrays.asList();
        }
        LivingEntity living = (LivingEntity) entity;
        ResourceLocation typeId = new ResourceLocation(type);
        return ItemInsulationManager.getInsulationContexts(living).stream().filter(context -> context.insulation().getTypeId().equals(typeId)).collect(Collectors.toList());
    }

    /**
     * @deprecated Use {@link #getInsulation(Entity)}
     */
    @Deprecated(forRemoval = true)
    public static double getColdInsulation(Entity entity)
    {   return getLegacyInsulation(entity, true);
    }

    /**
     * @deprecated Use {@link #getInsulation(Entity)}
     */
    @Deprecated(forRemoval = true)
    public static double getHeatInsulation(Entity entity)
    {   return getLegacyInsulation(entity, false);
    }

    private static double getLegacyInsulation(Entity entity, boolean cold)
    {
        Attribute attribute = cold ? AttributeInit.COLD_INSULATION.get() : AttributeInit.HEAT_INSULATION.get();
        double total = 0;
        for (InsulationContext context : getInsulation(entity))
        {
            if (!context.isActive()) continue;
            total += context.getAttributeModifiers().get(attribute).stream()
                            .filter(mod -> mod.getOperation() == AttributeModifier.Operation.ADDITION)
                            .mapToDouble(AttributeModifier::getAmount).sum();
        }
        // A full cell was 2 legacy points
        return total * 2;
    }

    public static double getBlockTemperature(BlockContainerJS block)
    {   return WorldHelper.getBlockTemperature(block.getLevel().minecraftLevel, block.getBlockState());
    }

    public static double getBiomeTemperature(WorldJS level, BlockPos pos)
    {   return WorldHelper.getBiomeTemperature(level.minecraftLevel, level.minecraftLevel.getBiome(pos));
    }

    public static double getTemperatureAt(World level, BlockPos pos)
    {   return WorldHelper.getTemperatureAt(level, pos);
    }

    /**
     * Renders a texture on an armor model. Meant to be used in {@code renderArmor()}.<br>
     * Client types are typed as Object, so this class can load on dedicated servers
     */
    public static void renderArmorTexture(Object poseStack, Object buffer, int light, Object model, String texture,
                                          float red, float green, float blue, float alpha)
    {   InsulatedArmorLayer.renderArmorTexture((MatrixStack) poseStack, (IRenderTypeBuffer) buffer, light, (Model) model,
                                               new ResourceLocation(texture), red, green, blue, alpha);
    }
}
