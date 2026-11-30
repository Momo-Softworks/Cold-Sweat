package com.momosoftworks.coldsweat.mixin;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import com.google.common.collect.MultimapBuilder;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.client.event.TooltipHandler;
import com.momosoftworks.coldsweat.client.gui.tooltip.util.RequirementCheck;
import com.momosoftworks.coldsweat.common.capability.handler.EntityTempManager;
import com.momosoftworks.coldsweat.common.capability.handler.ItemInsulationManager;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulationTypeData;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import com.momosoftworks.coldsweat.data.codec.util.AttributeModifierMap;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.util.ResourceLocation;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.MobEntity;
import net.minecraft.entity.ai.attributes.Attribute;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.EquipmentSlotType;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

import java.nio.charset.StandardCharsets;
import java.util.*;

@Mixin(ItemStack.class)
public class MixinItemTooltip
{
    ItemStack stack = (ItemStack) (Object) this;

    @Inject(method = "getTooltipLines", at = @At(value = "FIELD", target = "Lnet/minecraft/item/ItemStack$TooltipDisplayFlags;MODIFIERS:Lnet/minecraft/item/ItemStack$TooltipDisplayFlags;", shift = At.Shift.AFTER),
            locals = LocalCapture.CAPTURE_FAILHARD)
    private void injectBeforeAttributes(PlayerEntity player, ITooltipFlag advanced, CallbackInfoReturnable<List<ITextComponent>> cir,
                                      List<ITextComponent> tooltip)
    {
        ItemStack stack = (ItemStack) (Object) this;

        clearArmorEffects();

        // Add insulation effects to tooltip
        addInsulatorSection(tooltip, ItemInsulationManager.getTooltipContexts(stack, ConfigSettings.INSULATION_ITEMS.get().get(stack.getItem()), player), stack, "item.modifiers.insulation");
        // Add curio effects to tooltip
        addInsulatorSection(tooltip, ItemInsulationManager.getTooltipContexts(stack, ConfigSettings.INSULATING_CURIOS.get().get(stack.getItem()), player), stack, "item.modifiers.curio");
    }

    private static void addInsulatorSection(List<ITextComponent> tooltip, List<InsulationContext> contexts, ItemStack stack, String titleKey)
    {
        List<InsulationContext> met = new ArrayList<>();
        List<InsulationContext> unmet = new ArrayList<>();
        splitByRequirement(contexts, stack, met, unmet);

        AttributeModifierMap attributes = new AttributeModifierMap(sumModifiers(met, "cold_sweat:insulation"));
        AttributeModifierMap unmetAttributes = new AttributeModifierMap(sumModifiers(unmet, "cold_sweat:insulation/unmet"));
        Map<ResourceLocation, Double> immunities = sumImmunities(met);
        Map<ResourceLocation, Double> unmetImmunities = sumImmunities(unmet);
        Map<InsulationTypeData.DamageTypeKey, Double> damage = sumDamageOffsets(met);
        Map<InsulationTypeData.DamageTypeKey, Double> unmetDamage = sumDamageOffsets(unmet);
        if (!attributes.isEmpty() || !unmetAttributes.isEmpty() || !immunities.isEmpty() || !unmetImmunities.isEmpty()
        || !damage.isEmpty() || !unmetDamage.isEmpty())
        {
            tooltip.add(new StringTextComponent(""));
            tooltip.add(new TranslationTextComponent(titleKey).withStyle(TextFormatting.GRAY));
            TooltipHandler.addModifierTooltipLines(tooltip, attributes, true, false);
            TooltipHandler.addModifierTooltipLines(tooltip, unmetAttributes, true, true);
            addEffectLines(tooltip, immunities, unmetImmunities, damage, unmetDamage);
        }
    }

    private static void addEffectLines(List<ITextComponent> tooltip, Map<ResourceLocation, Double> immunities, Map<ResourceLocation, Double> unmetImmunities,
                                       Map<InsulationTypeData.DamageTypeKey, Double> damage, Map<InsulationTypeData.DamageTypeKey, Double> unmetDamage)
    {
        TooltipHandler.addImmunityTooltipLines(tooltip, immunities, true, false);
        TooltipHandler.addImmunityTooltipLines(tooltip, unmetImmunities, true, true);
        TooltipHandler.addDamageMultiplierTooltipLines(tooltip, damage, true, false);
        TooltipHandler.addDamageMultiplierTooltipLines(tooltip, unmetDamage, true, true);
    }

    private static EquipmentSlotType CURRENT_SLOT_QUERY = null;

    @Inject(method = "getTooltipLines", at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;getAttributeModifiers(Lnet/minecraft/inventory/EquipmentSlotType;)Lcom/google/common/collect/Multimap;"),
            locals = LocalCapture.CAPTURE_FAILHARD)
    private void setCurrentSlot(PlayerEntity player, ITooltipFlag advanced, CallbackInfoReturnable<List<ITextComponent>> cir,
                                List<ITextComponent> tooltip, IFormattableTextComponent name, int hideFlags, EquipmentSlotType[] allSlots, int var7, int var8, EquipmentSlotType slot)
    {
        CURRENT_SLOT_QUERY = slot;
    }

    private static Multimap<Attribute, AttributeModifier> INSULATION_MODIFIERS = HashMultimap.create();
    private static Multimap<Attribute, AttributeModifier> UNMET_MODIFIERS = HashMultimap.create();
    private static final AttributeModifierMap ZERO_ARMOR_MODIFIERS = new AttributeModifierMap();
    private static final AttributeModifierMap UNMET_ZERO_ARMOR_MODIFIERS = new AttributeModifierMap();
    private static final Map<ResourceLocation, Double> ARMOR_IMMUNITIES = new LinkedHashMap<>();
    private static final Map<ResourceLocation, Double> UNMET_ARMOR_IMMUNITIES = new LinkedHashMap<>();
    private static final Map<InsulationTypeData.DamageTypeKey, Double> ARMOR_DAMAGE = new LinkedHashMap<>();
    private static final Map<InsulationTypeData.DamageTypeKey, Double> UNMET_ARMOR_DAMAGE = new LinkedHashMap<>();

    @ModifyVariable(method = "getTooltipLines", at = @At(value = "STORE", ordinal = 0), ordinal = 0)
    private Multimap<Attribute, AttributeModifier> modifyAttributeModifiers(Multimap<Attribute, AttributeModifier> original, PlayerEntity player, ITooltipFlag advanced)
    {
        if (player == null) return original;
        INSULATION_MODIFIERS.clear();
        UNMET_MODIFIERS.clear();
        Multimap<Attribute, AttributeModifier> modifiers = MultimapBuilder.linkedHashKeys().arrayListValues().build(original);
        if (MobEntity.getEquipmentSlotForItem(stack) == CURRENT_SLOT_QUERY)
        {
            List<InsulatorData> insulators = new ArrayList<>(ConfigSettings.INSULATING_ARMORS.get().get(stack.getItem()));
            ItemInsulationManager.getInsulationCap(stack).ifPresent(cap -> insulators.addAll(cap.getInsulators()));
            List<InsulationContext> met = new ArrayList<>();
            List<InsulationContext> unmet = new ArrayList<>();
            splitByRequirement(ItemInsulationManager.getTooltipContexts(stack, insulators, player), stack, met, unmet);

            // Vanilla doesn't show 0-amount modifiers, so they're added with the other effects
            sumModifiers(met, "cold_sweat:insulation").forEach((attribute, modifier) ->
            {   (modifier.getAmount() == 0 ? ZERO_ARMOR_MODIFIERS.getMap() : INSULATION_MODIFIERS).put(attribute, modifier);
            });
            sumModifiers(unmet, "cold_sweat:insulation/unmet").forEach((attribute, modifier) ->
            {   (modifier.getAmount() == 0 ? UNMET_ZERO_ARMOR_MODIFIERS.getMap() : UNMET_MODIFIERS).put(attribute, modifier);
            });
            modifiers.putAll(INSULATION_MODIFIERS);
            modifiers.putAll(UNMET_MODIFIERS);
            ARMOR_IMMUNITIES.putAll(sumImmunities(met));
            UNMET_ARMOR_IMMUNITIES.putAll(sumImmunities(unmet));
            ARMOR_DAMAGE.putAll(sumDamageOffsets(met));
            UNMET_ARMOR_DAMAGE.putAll(sumDamageOffsets(unmet));
        }
        return modifiers;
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
    private static Multimap<Attribute, AttributeModifier> sumModifiers(List<InsulationContext> contexts, String name)
    {
        AttributeModifier.Operation[] operations = AttributeModifier.Operation.values();
        // Null if no modifier has the operation, so modifiers that sum to 0 are still shown
        Map<Attribute, Double[]> sums = new LinkedHashMap<>();
        for (InsulationContext context : contexts)
        {
            context.getAttributeModifiers().getMap().forEach((attribute, modifier) ->
            {
                Double[] amounts = sums.computeIfAbsent(attribute, k -> new Double[operations.length]);
                int index = modifier.getOperation().ordinal();
                amounts[index] = (amounts[index] == null ? 0 : amounts[index]) + modifier.getAmount();
            });
        }
        Multimap<Attribute, AttributeModifier> summed = MultimapBuilder.linkedHashKeys().arrayListValues().build();
        sums.forEach((attribute, amounts) ->
        {
            for (AttributeModifier.Operation operation : operations)
            {
                Double amount = amounts[operation.ordinal()];
                if (amount != null)
                {
                    UUID uuid = UUID.nameUUIDFromBytes((name + "|" + attribute.getDescriptionId() + "|" + operation).getBytes(StandardCharsets.UTF_8));
                    summed.put(attribute, new AttributeModifier(uuid, name, amount, operation));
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

    private static void clearArmorEffects()
    {
        ZERO_ARMOR_MODIFIERS.clear();
        UNMET_ZERO_ARMOR_MODIFIERS.clear();
        ARMOR_IMMUNITIES.clear();
        UNMET_ARMOR_IMMUNITIES.clear();
        ARMOR_DAMAGE.clear();
        UNMET_ARMOR_DAMAGE.clear();
    }

    // Effects vanilla doesn't show are added to the armor's section after vanilla builds it
    @Inject(method = "getTooltipLines",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;hasTag()Z", ordinal = 0),
            slice = @Slice(from = @At(value = "FIELD", target = "Lnet/minecraft/item/ItemStack$TooltipDisplayFlags;MODIFIERS:Lnet/minecraft/item/ItemStack$TooltipDisplayFlags;")),
            locals = LocalCapture.CAPTURE_FAILHARD)
    private void injectAfterAttributes(PlayerEntity player, ITooltipFlag advanced, CallbackInfoReturnable<List<ITextComponent>> cir,
                                       List<ITextComponent> tooltip)
    {
        if (ZERO_ARMOR_MODIFIERS.isEmpty() && UNMET_ZERO_ARMOR_MODIFIERS.isEmpty()
        && ARMOR_IMMUNITIES.isEmpty() && UNMET_ARMOR_IMMUNITIES.isEmpty() && ARMOR_DAMAGE.isEmpty() && UNMET_ARMOR_DAMAGE.isEmpty())
        {   return;
        }
        String titleKey = "item.modifiers." + MobEntity.getEquipmentSlotForItem(stack).getName();
        int titleIndex = CSMath.getIndexOf(tooltip, line -> line instanceof TranslationTextComponent && ((TranslationTextComponent) line).getKey().equals(titleKey));
        int index;
        if (titleIndex == -1)
        {
            tooltip.add(new StringTextComponent(""));
            tooltip.add(new TranslationTextComponent(titleKey).withStyle(TextFormatting.GRAY));
            index = tooltip.size();
        }
        else
        {
            // Find the end of the section
            index = titleIndex + 1;
            while (index < tooltip.size() && !tooltip.get(index).getString().isEmpty())
            {   index++;
            }
        }
        List<ITextComponent> lines = new ArrayList<>();
        TooltipHandler.addModifierTooltipLines(lines, ZERO_ARMOR_MODIFIERS, true, false);
        TooltipHandler.addModifierTooltipLines(lines, UNMET_ZERO_ARMOR_MODIFIERS, true, true);
        addEffectLines(lines, ARMOR_IMMUNITIES, UNMET_ARMOR_IMMUNITIES, ARMOR_DAMAGE, UNMET_ARMOR_DAMAGE);
        tooltip.addAll(index, lines);
        clearArmorEffects();
    }

    private static Attribute ATTRIBUTE = null;
    private static AttributeModifier MODIFIER = null;

    @Inject(method = "getTooltipLines",
            at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"),
            slice = @Slice
                    (
                            from = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z", ordinal = 7),
                            to = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z", ordinal = 9)
                    ),
            locals = LocalCapture.CAPTURE_FAILHARD)
    private void setupCustomAttributeDisplay(PlayerEntity pPlayer, ITooltipFlag pIsAdvanced, CallbackInfoReturnable<List<ITextComponent>> cir,
                                             // Locals
                                             List<ITextComponent> tooltip, IFormattableTextComponent name, int hideFlags, EquipmentSlotType[] var6, int var7, int var8,
                                             EquipmentSlotType equipmentslot, Multimap<Attribute, AttributeModifier> attributeMap, Iterator<AttributeModifier> entryIterator,
                                             Map.Entry<Attribute, AttributeModifier> entry)
    {
        ATTRIBUTE = entry.getKey();
        MODIFIER = entry.getValue();
    }

    @ModifyArg(method = "getTooltipLines",
               at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"),
               slice = @Slice
               (
                   from = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z", ordinal = 7),
                   to = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z", ordinal = 9)
               ))
    private <E> E customAttributeFormatting(E obj)
    {
        if (obj instanceof IFormattableTextComponent
        && ATTRIBUTE != null && MODIFIER != null)
        {
            IFormattableTextComponent component = (IFormattableTextComponent) obj;
            boolean hasUnmetRequirements = UNMET_MODIFIERS.remove(ATTRIBUTE, MODIFIER);
            boolean isFromInsulation = INSULATION_MODIFIERS.remove(ATTRIBUTE, MODIFIER) || hasUnmetRequirements;

            if (EntityTempManager.isTemperatureAttribute(ATTRIBUTE))
            {
                IFormattableTextComponent newline = TooltipHandler.getFormattedAttributeModifier(ATTRIBUTE, MODIFIER.getAmount(), MODIFIER.getOperation(), isFromInsulation, hasUnmetRequirements);

                for (ITextComponent sibling : component.getSiblings())
                {   newline = newline.append(sibling);
                }
                return (E) newline;
            }
            else return (E) TooltipHandler.addTooltipFlags(component, isFromInsulation, hasUnmetRequirements);
        }
        return obj;
    }
}
