package com.momosoftworks.coldsweat.core.init;

import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegistryBuilder;
import net.minecraft.resources.ResourceKey;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.temperature.effect.TempEffectType;
import com.momosoftworks.coldsweat.api.temperature.effect.entity.DecreaseDropsEffect;
import com.momosoftworks.coldsweat.api.temperature.effect.entity.EntityDamageEffect;
import com.momosoftworks.coldsweat.api.temperature.effect.entity.PreventBreedingEffect;
import com.momosoftworks.coldsweat.api.temperature.effect.player.*;
import net.minecraft.core.Registry;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModTempEffects
{
    public static final ResourceKey<Registry<TempEffectType<?>>> REGISTRY_KEY = ResourceKey.createRegistryKey(ColdSweat.createKey("temp_effect"));
    public static final Registry<TempEffectType<?>> REGISTRY = new RegistryBuilder<>(REGISTRY_KEY).create();

    public static final DeferredRegister<TempEffectType<?>> TEMP_EFFECTS = DeferredRegister.create(REGISTRY_KEY, ColdSweat.MOD_ID);

    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> FREEZE_HEALING = TEMP_EFFECTS.register("freeze_healing", () -> new TempEffectType<>(FreezeHealingEffect::new));
    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> FREEZE_HEARTS = TEMP_EFFECTS.register("freeze_hearts", () -> new TempEffectType<>(FreezeHeartsEffect::new));
    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> FREEZE_KNOCKBACK = TEMP_EFFECTS.register("freeze_knockback", () -> new TempEffectType<>(FreezeKnockbackEffect::new));
    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> FREEZE_MINING_SPEED = TEMP_EFFECTS.register("freeze_mining_speed", () -> new TempEffectType<>(FreezeMineSpeedEffect::new));
    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> FREEZE_MOVEMENT_SPEED = TEMP_EFFECTS.register("freeze_movement_speed", () -> new TempEffectType<>(FreezeMoveSpeedEffect::new));
    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> FREEZE_SHIVER = TEMP_EFFECTS.register("freeze_shiver", () -> new TempEffectType<>(FreezeShiverEffect::new));
    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> FREEZE_OVERLAY = TEMP_EFFECTS.register("freeze_overlay", () -> new TempEffectType<>(FreezeVignetteEffect::new));
    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> FREEZE_DAMAGE = TEMP_EFFECTS.register("freeze_damage", () -> new TempEffectType<>((type, bounds) -> new PlayerDamageEffect(type, bounds, false)));

    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> HEAT_BLUR = TEMP_EFFECTS.register("heat_blur", () -> new TempEffectType<>(HeatBlurEffect::new));
    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> HEAT_FOG = TEMP_EFFECTS.register("heat_fog", () -> new TempEffectType<>(HeatFogEffect::new));
    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> HEAT_HUNGER = TEMP_EFFECTS.register("heat_hunger", () -> new TempEffectType<>(HeatHungerEffect::new));
    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> HEAT_SWAY = TEMP_EFFECTS.register("heat_sway", () -> new TempEffectType<>(HeatSwayEffect::new));
    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> HEAT_OVERLAY = TEMP_EFFECTS.register("heat_vignette", () -> new TempEffectType<>(HeatVignetteEffect::new));
    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> HEAT_DAMAGE = TEMP_EFFECTS.register("heat_damage", () -> new TempEffectType<>((type, bounds) -> new PlayerDamageEffect(type, bounds, true)));

    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> PREVENT_BREEDING = TEMP_EFFECTS.register("prevent_breeding", () -> new TempEffectType<>(PreventBreedingEffect::new));
    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> DECREASE_DROPS = TEMP_EFFECTS.register("decrease_drops", () -> new TempEffectType<>(DecreaseDropsEffect::new));
    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> ENTITY_FREEZE_DAMAGE = TEMP_EFFECTS.register("entity_freeze_damage", () -> new TempEffectType<>((type, bounds) -> new EntityDamageEffect(type, bounds, false)));
    public static final DeferredHolder<TempEffectType<?>, TempEffectType<?>> ENTITY_HEAT_DAMAGE = TEMP_EFFECTS.register("entity_heat_damage", () -> new TempEffectType<>((type, bounds) -> new EntityDamageEffect(type, bounds, true)));

    public static void createRegistry(NewRegistryEvent event)
    {   event.register(REGISTRY);
    }
}
