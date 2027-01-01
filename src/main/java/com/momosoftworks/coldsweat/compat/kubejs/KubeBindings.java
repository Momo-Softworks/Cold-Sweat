package com.momosoftworks.coldsweat.compat.kubejs;

import com.momosoftworks.coldsweat.api.registry.TempModifierRegistry;
import com.momosoftworks.coldsweat.api.temperature.modifier.TempModifier;
import com.momosoftworks.coldsweat.api.util.placement.Placement;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.renderer.layer.InsulatedArmorLayer;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.common.capability.handler.ItemInsulationManager;
import com.momosoftworks.coldsweat.core.init.ModAttributes;
import com.momosoftworks.coldsweat.util.serialization.DynamicHolder;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import com.momosoftworks.coldsweat.util.world.WorldHelper;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.latvian.mods.kubejs.level.LevelBlock;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

public class KubeBindings
{
    public static DynamicHolder<?> getConfigSetting(String id)
    {   return ConfigSettings.getSetting(Identifier.parse(id));
    }

    public static RegistryAccess getRegistryAccess()
    {   return RegistryHelper.getRegistryAccess();
    }

    public static double getTemperature(Entity entity, String trait)
    {
        if (entity instanceof LivingEntity living)
        {   return Temperature.get(living, Temperature.Trait.fromID(trait));
        }
        return 0;
    }

    public static void setTemperature(Entity entity, String trait, double temperature)
    {
        if (entity instanceof LivingEntity living)
        {   Temperature.set(living, Temperature.Trait.fromID(trait), temperature);
        }
    }

    public static double convertTemperature(double temperature, String from, String to, boolean absolute)
    {   return Temperature.convert(temperature, Temperature.Units.fromID(from), Temperature.Units.fromID(to), absolute);
    }

    @Nullable
    public static TempModifier createModifier(String id)
    {   return TempModifierRegistry.getValue(Identifier.parse(id)).orElse(null);
    }

    public static void addModifier(Entity entity, TempModifier modifier, String trait)
    {
        if (entity instanceof LivingEntity living)
        {   Temperature.addModifier(living, modifier, Temperature.Trait.fromID(trait), Placement.LAST);
        }
    }

    public static List<TempModifier> getModifiers(Entity entity, String id, String trait)
    {
        if (entity instanceof LivingEntity living)
        {
            Identifier modifierId = Identifier.parse(id);
            return Temperature.getModifiers(living, Temperature.Trait.fromID(trait), mod -> mod.getID().equals(modifierId));
        }
        return null;
    }

    public static Temperature.Trait getTrait(String id)
    {   return Temperature.Trait.fromID(id);
    }

    public static List<InsulationContext> getInsulation(Entity entity)
    {
        if (!(entity instanceof LivingEntity living))
        {   return List.of();
        }
        return ItemInsulationManager.getInsulationContexts(living);
    }

    public static List<InsulationContext> getInsulation(Entity entity, String type)
    {
        if (!(entity instanceof LivingEntity living))
        {   return List.of();
        }
        Identifier typeId = Identifier.parse(type);
        return ItemInsulationManager.getInsulationContexts(living).stream().filter(context -> context.insulation().getTypeId().equals(typeId)).toList();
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
        Holder<Attribute> attribute = cold ? ModAttributes.COLD_INSULATION : ModAttributes.HEAT_INSULATION;
        double total = 0;
        for (InsulationContext context : getInsulation(entity))
        {
            if (!context.isActive()) continue;
            total += context.getAttributeModifiers().get(attribute).stream()
                            .filter(mod -> mod.operation() == AttributeModifier.Operation.ADD_VALUE)
                            .mapToDouble(AttributeModifier::amount).sum();
        }
        // A full cell was 2 legacy points
        return total * 2;
    }

    public static double getBlockTemperature(LevelBlock block)
    {   return WorldHelper.getBlockTemperature(block.getLevel(), block.getBlockState());
    }

    public static double getBiomeTemperature(Level level, BlockPos pos)
    {   return WorldHelper.getBiomeTemperature(level, level.getBiome(pos));
    }

    public static double getTemperatureAt(Level level, BlockPos pos)
    {   return WorldHelper.getTemperatureAt(level, pos);
    }

    /**
     * Renders a texture on an armor model. Meant to be used in {@code renderArmor()}.<br>
     * Client types are typed as Object, so this class can load on dedicated servers
     */
    @SuppressWarnings("unchecked")
    public static void renderArmorTexture(Object poseStack, Object collector, int light, Object model, Object renderState, String texture,
                                          float red, float green, float blue, float alpha)
    {   InsulatedArmorLayer.renderArmorTexture((PoseStack) poseStack, (SubmitNodeCollector) collector, light, (Model<? super HumanoidRenderState>) model, (HumanoidRenderState) renderState,
                                               Identifier.parse(texture), red, green, blue, alpha);
    }
}
