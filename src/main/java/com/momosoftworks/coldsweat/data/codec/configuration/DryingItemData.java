package com.momosoftworks.coldsweat.data.codec.configuration;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.RequirementHolder;
import com.momosoftworks.coldsweat.data.codec.requirement.EntityRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemComponentsRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.RegistryList;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;

import java.util.Optional;

public class DryingItemData extends ConfigData implements RequirementHolder
{
    private final NegatableList<ItemRequirement> item;
    // Items don't have components yet when datapacks are loaded, so this can't be an ItemStack
    private final Optional<ItemStackTemplate> result;
    private final NegatableList<EntityRequirement> entity;
    private final SoundEvent sound;

    public DryingItemData(NegatableList<ItemRequirement> item, Optional<ItemStackTemplate> result, NegatableList<EntityRequirement> entity, SoundEvent sound,
                          NegatableList<String> requiredMods)
    {
        super(requiredMods);
        this.item = item;
        this.result = result;
        this.entity = entity;
        this.sound = sound;
    }

    public DryingItemData(NegatableList<ItemRequirement> item, Optional<ItemStackTemplate> result, NegatableList<EntityRequirement> entity, SoundEvent sound)
    {
        this(item, result, entity, sound, new NegatableList<>(BuiltInRegistries.ITEM.getKey(result.map(stack -> stack.item().value()).orElse(Items.AIR)).getNamespace()));
    }

    public DryingItemData(NegatableList<ItemRequirement> item, ItemStack result, NegatableList<EntityRequirement> entity, SoundEvent sound)
    {
        this(item, result.isEmpty() ? Optional.empty() : Optional.of(ItemStackTemplate.fromNonEmptyStack(result)), entity, sound);
    }

    /**
     * Accepts the ID of a registered sound, or a sound object
     */
    private static final Codec<SoundEvent> SOUND_CODEC = Codec.either(BuiltInRegistries.SOUND_EVENT.byNameCodec(), SoundEvent.DIRECT_CODEC)
                                                              .xmap(either -> either.map(sound -> sound, sound -> sound),
                                                                    sound -> BuiltInRegistries.SOUND_EVENT.containsValue(sound) ? Either.left(sound) : Either.right(sound));

    public static final Codec<DryingItemData> CODEC = createCodec(RecordCodecBuilder.create(builder -> builder.group(
            NegatableList.codec(ItemRequirement.CODEC).fieldOf("item").forGetter(data -> data.item),
            ItemStackTemplate.CODEC.optionalFieldOf("result").forGetter(data -> data.result),
            NegatableList.codec(EntityRequirement.getCodec()).optionalFieldOf("entity", new NegatableList<>()).forGetter(data -> data.entity),
            SOUND_CODEC.optionalFieldOf("sound", SoundEvents.WET_GRASS.stepSound().orElseThrow().value()).forGetter(data -> data.sound)
    ).apply(builder, DryingItemData::new)));

    /**
     * Format: {@code ["item_id", "turns_into", *"sound"]}
     */
    public static final Codec<DryingItemData> TOML_CODEC = TomlCodec.create(instance -> instance.group(
            TomlCodec.element(ConfigHelper.ITEM_LIST_CODEC, "item_id").forGetter(data -> RegistryList.merge(data.item(), ItemRequirement::ids)),
            TomlCodec.element(BuiltInRegistries.ITEM.byNameCodec(), "turns_into").forGetter(data -> data.result().getItem()),
            TomlCodec.optionalElement(BuiltInRegistries.SOUND_EVENT.byNameCodec(), "sound", SoundEvents.WET_GRASS.stepSound().orElseThrow().value()).forGetter(DryingItemData::sound)
    ).apply(instance, (items, result, sound) -> new DryingItemData(new NegatableList<>(new ItemRequirement(items, ItemComponentsRequirement.NONE)), new ItemStack(result), new NegatableList<>(), sound)));

    public NegatableList<ItemRequirement> item()
    {   return item;
    }
    public ItemStack result()
    {   return result.map(ItemStackTemplate::create).orElse(ItemStack.EMPTY);
    }
    public NegatableList<EntityRequirement> entity()
    {   return entity;
    }
    public SoundEvent sound()
    {   return sound;
    }

    @Override
    public boolean test(Entity entity)
    {   return this.entity.test(req -> req.test(entity));
    }

    @Override
    public boolean test(ItemStack stack)
    {   return this.item.test(req -> req.test(stack, true));
    }

    @Override
    public Codec<DryingItemData> getCodec()
    {   return CODEC;
    }
}
