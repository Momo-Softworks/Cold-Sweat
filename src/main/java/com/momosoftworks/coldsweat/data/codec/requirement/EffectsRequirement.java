package com.momosoftworks.coldsweat.data.codec.requirement;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.data.codec.util.IntegerBounds;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public record EffectsRequirement(Map<Holder<MobEffect>, Instance> effects)
{
    public static final Codec<EffectsRequirement> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(ConfigHelper.tagOrBuiltinHolderCodec(Registries.MOB_EFFECT, BuiltInRegistries.MOB_EFFECT), Instance.CODEC)
            .xmap(map ->
                  {
                        Map<Holder<MobEffect>, Instance> effects = new HashMap<>();
                        for (Map.Entry<Either<TagKey<MobEffect>, Holder<MobEffect>>, Instance> entry : map.entrySet())
                        {
                            entry.getKey().map(
                            tag ->
                            {   BuiltInRegistries.MOB_EFFECT.getTag(tag).get().stream().forEach(effect -> effects.put(effect, entry.getValue()));
                                return null;
                            },
                            effect -> effects.put(effect, entry.getValue()));
                        }
                        return effects;
                  },
                  effects ->
                  {
                      Map<Either<TagKey<MobEffect>, Holder<MobEffect>>, Instance> map = new HashMap<>();
                      for (Map.Entry<Holder<MobEffect>, Instance> entry : effects.entrySet())
                      {
                          map.put(Either.right(entry.getKey()), entry.getValue());
                      }
                      return map;
                  }).fieldOf("effects").forGetter(predicate -> predicate.effects)
    ).apply(instance, EffectsRequirement::new));

    public boolean test(Entity entity)
    {   return entity instanceof LivingEntity living && test(living.getActiveEffects());
    }

    public boolean test(Collection<MobEffectInstance> effects)
    {
        for (Map.Entry<Holder<MobEffect>, Instance> entry : this.effects.entrySet())
        {
            if (effects.stream().noneMatch(effect -> effect.is(entry.getKey()) && entry.getValue().test(effect)))
            {   return false;
            }
        }
        return true;
    }

    public boolean test(MobEffectInstance effect)
    {
        Instance instance = effects.get(effect.getEffect());
        return instance == null || instance.test(effect);
    }

    @Override
    public String toString()
    {   return CODEC.encodeStart(JsonOps.INSTANCE, this).result().map(Object::toString).orElse("serialize_failed");
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        EffectsRequirement that = (EffectsRequirement) obj;
        return effects.equals(that.effects);
    }

    public record Instance(IntegerBounds amplifier, IntegerBounds duration, Optional<Boolean> ambient, Optional<Boolean> visible)
    {
        public static final Codec<Instance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                IntegerBounds.CODEC.optionalFieldOf("amplifier", IntegerBounds.NONE).forGetter(effect -> effect.amplifier),
                IntegerBounds.CODEC.optionalFieldOf("duration", IntegerBounds.NONE).forGetter(effect -> effect.duration),
                Codec.BOOL.optionalFieldOf("ambient").forGetter(effect -> effect.ambient),
                Codec.BOOL.optionalFieldOf("visible").forGetter(effect -> effect.visible)
        ).apply(instance, Instance::new));

        public boolean test(MobEffectInstance effect)
        {
            return amplifier.test(effect.getAmplifier()) && testDuration(effect)
                && (ambient.isEmpty() || ambient.get() == effect.isAmbient())
                && (visible.isEmpty() || visible.get() == effect.isVisible());
        }

        private boolean testDuration(MobEffectInstance effect)
        {
            if (effect.isInfiniteDuration())
            {   // Infinite effects are longer than any minimum. They can also be checked for with a duration of -1
                return duration.test(Integer.MAX_VALUE) || duration.max() == MobEffectInstance.INFINITE_DURATION;
            }
            return duration.test(effect.getDuration());
        }

        @Override
        public String toString()
        {   return CODEC.encodeStart(JsonOps.INSTANCE, this).result().map(Object::toString).orElse("serialize_failed");
        }

        @Override
        public boolean equals(Object obj)
        {
            if (this == obj) return true;
            if (obj == null || getClass() != obj.getClass()) return false;

            Instance that = (Instance) obj;
            return amplifier.equals(that.amplifier)
                    && duration.equals(that.duration)
                    && ambient.equals(that.ambient)
                    && visible.equals(that.visible);
        }
    }
}
