package com.momosoftworks.coldsweat.mixin_public;

import com.google.common.collect.Multimap;
import com.google.common.collect.MultimapBuilder;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.client.event.TooltipHandler;
import com.momosoftworks.coldsweat.client.gui.tooltip.util.RequirementCheck;
import com.momosoftworks.coldsweat.common.capability.handler.ItemInsulationManager;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulationTypeData;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import com.momosoftworks.coldsweat.data.codec.util.AttributeModifierMap;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddAttributeTooltipsEvent;

import java.nio.charset.StandardCharsets;
import java.util.*;

@EventBusSubscriber(Dist.CLIENT)
public class MixinItemTooltipAdditional
{
    private static final ResourceLocation INSULATION_MODIFIER = ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "insulation");
    private static final ResourceLocation UNMET_INSULATION_MODIFIER = ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "insulation/unmet");

    @SubscribeEvent
    public static void addModifiers(AddAttributeTooltipsEvent event)
    {
        ItemStack stack = event.getStack();
        if (!ItemInsulationManager.givesInsulation(stack)) return;

        List<InsulatorData> insulators = new ArrayList<>(ConfigSettings.INSULATING_ARMORS.get().get(stack.getItem()));
        insulators.addAll(ItemInsulationManager.getAppliedArmorInsulators(stack));
        List<InsulationContext> met = new ArrayList<>();
        List<InsulationContext> unmet = new ArrayList<>();
        splitByRequirement(ItemInsulationManager.getTooltipContexts(stack, insulators, event.getContext().player()), stack, met, unmet);

        List<Component> lines = new ArrayList<>();
        TooltipHandler.addModifierTooltipLines(lines, new AttributeModifierMap(sumModifiers(met, INSULATION_MODIFIER)), true, false);
        TooltipHandler.addModifierTooltipLines(lines, new AttributeModifierMap(sumModifiers(unmet, UNMET_INSULATION_MODIFIER)), true, true);
        addEffectLines(lines, sumImmunities(met), sumImmunities(unmet), sumDamageOffsets(met), sumDamageOffsets(unmet));
        event.addTooltipLines(lines.toArray(Component[]::new));
    }

    /**
     * Adds a titled section with the insulation's attribute modifiers, temp modifier immunities, and damage multipliers
     */
    public static void addInsulatorSection(List<Component> tooltip, List<InsulationContext> contexts, ItemStack stack, Component title)
    {
        List<InsulationContext> met = new ArrayList<>();
        List<InsulationContext> unmet = new ArrayList<>();
        splitByRequirement(contexts, stack, met, unmet);

        AttributeModifierMap attributes = new AttributeModifierMap(sumModifiers(met, INSULATION_MODIFIER));
        AttributeModifierMap unmetAttributes = new AttributeModifierMap(sumModifiers(unmet, UNMET_INSULATION_MODIFIER));
        Map<ResourceLocation, Double> immunities = sumImmunities(met);
        Map<ResourceLocation, Double> unmetImmunities = sumImmunities(unmet);
        Map<InsulationTypeData.DamageTypeKey, Double> damage = sumDamageOffsets(met);
        Map<InsulationTypeData.DamageTypeKey, Double> unmetDamage = sumDamageOffsets(unmet);
        if (!attributes.isEmpty() || !unmetAttributes.isEmpty() || !immunities.isEmpty() || !unmetImmunities.isEmpty()
        || !damage.isEmpty() || !unmetDamage.isEmpty())
        {
            tooltip.add(Component.empty());
            tooltip.add(title);
            TooltipHandler.addModifierTooltipLines(tooltip, attributes, true, false);
            TooltipHandler.addModifierTooltipLines(tooltip, unmetAttributes, true, true);
            addEffectLines(tooltip, immunities, unmetImmunities, damage, unmetDamage);
        }
    }

    private static void addEffectLines(List<Component> tooltip, Map<ResourceLocation, Double> immunities, Map<ResourceLocation, Double> unmetImmunities,
                                       Map<InsulationTypeData.DamageTypeKey, Double> damage, Map<InsulationTypeData.DamageTypeKey, Double> unmetDamage)
    {
        TooltipHandler.addImmunityTooltipLines(tooltip, immunities, true, false);
        TooltipHandler.addImmunityTooltipLines(tooltip, unmetImmunities, true, true);
        TooltipHandler.addDamageMultiplierTooltipLines(tooltip, damage, true, false);
        TooltipHandler.addDamageMultiplierTooltipLines(tooltip, unmetDamage, true, true);
    }

    /**
     * Sorts contexts by whether their insulator's requirements are met, dropping unmet ones that should be hidden
     */
    private static void splitByRequirement(List<InsulationContext> contexts, ItemStack stack, List<InsulationContext> met, List<InsulationContext> unmet)
    {
        for (InsulationContext context : contexts)
        {
            InsulatorData insulator = context.insulation().getInsulatorParent();
            if (insulator == null) continue;
            RequirementCheck check = TooltipHandler.checkRequirement(insulator);
            if (check.passed() || check.unknown())
            {   met.add(context);
            }
            else if (!insulator.hideIfUnmet(stack))
            {   unmet.add(context);
            }
        }
    }

    /**
     * @return One modifier per attribute & operation, instead of one per insulation instance
     */
    private static Multimap<Holder<Attribute>, AttributeModifier> sumModifiers(List<InsulationContext> contexts, ResourceLocation id)
    {
        AttributeModifier.Operation[] operations = AttributeModifier.Operation.values();
        // Null if no modifier has the operation, so modifiers that sum to 0 are still shown
        Map<Holder<Attribute>, Double[]> sums = new LinkedHashMap<>();
        for (InsulationContext context : contexts)
        {
            context.getAttributeModifiers().getMap().forEach((attribute, modifier) ->
            {
                Double[] amounts = sums.computeIfAbsent(attribute, k -> new Double[operations.length]);
                int index = modifier.operation().ordinal();
                amounts[index] = (amounts[index] == null ? 0 : amounts[index]) + modifier.amount();
            });
        }
        Multimap<Holder<Attribute>, AttributeModifier> summed = MultimapBuilder.linkedHashKeys().arrayListValues().build();
        sums.forEach((attribute, amounts) ->
        {
            for (AttributeModifier.Operation operation : operations)
            {
                Double amount = amounts[operation.ordinal()];
                if (amount != null)
                {
                    UUID uuid = UUID.nameUUIDFromBytes((id + "|" + attribute.getRegisteredName() + "|" + operation).getBytes(StandardCharsets.UTF_8));
                    summed.put(attribute, new AttributeModifier(id.withSuffix("/" + uuid), amount, operation));
                }
            }
        });
        return summed;
    }

    private static Map<ResourceLocation, Double> sumImmunities(List<InsulationContext> contexts)
    {
        Map<ResourceLocation, Double> immunities = new LinkedHashMap<>();
        for (InsulationContext context : contexts)
        {   context.getModifierImmunities().forEach((id, immunity) -> immunities.merge(id, immunity, Double::sum));
        }
        return immunities;
    }

    private static Map<InsulationTypeData.DamageTypeKey, Double> sumDamageOffsets(List<InsulationContext> contexts)
    {
        Map<InsulationTypeData.DamageTypeKey, Double> offsets = new LinkedHashMap<>();
        for (InsulationContext context : contexts)
        {   context.getDamageMultiplierOffsets().forEach((damage, offset) -> offsets.merge(damage, offset, Double::sum));
        }
        return offsets;
    }
}
