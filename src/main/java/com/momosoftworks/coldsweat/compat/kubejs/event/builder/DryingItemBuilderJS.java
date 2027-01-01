package com.momosoftworks.coldsweat.compat.kubejs.event.builder;

import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.data.codec.configuration.DryingItemData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.requirement.EntityRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemComponentsRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.function.Predicate;

public class DryingItemBuilderJS
{
    public ItemStack result = ItemStack.EMPTY;
    public SoundEvent sound = SoundEvents.WET_GRASS_STEP;
    public NegatableList<ItemRequirement> itemPredicate = new NegatableList<>();
    public NegatableList<EntityRequirement> entityPredicate = new NegatableList<>();

    public DryingItemBuilderJS()
    {}

    public DryingItemBuilderJS items(String... items)
    {
        NegatableList<Either<TagKey<Item>, Item>> itemList = ConfigHelper.getItems(items);
        if (itemList.isEmpty() && items.length != 0)
        {   this.itemPredicate.add(ItemRequirement.NONE, true);
        }
        else
        {   this.itemPredicate.add(new ItemRequirement(itemList, ItemComponentsRequirement.NONE), false);
        }
        return this;
    }

    public DryingItemBuilderJS result(ItemStack result)
    {
        this.result = result;
        return this;
    }

    public DryingItemBuilderJS sound(String soundId)
    {
        this.sound = BuiltInRegistries.SOUND_EVENT.get(ResourceLocation.parse(soundId));
        return this;
    }

    public DryingItemBuilderJS itemPredicate(Predicate<ItemStack> itemPredicate)
    {
        this.itemPredicate.add(new ItemRequirement(itemPredicate), false);
        return this;
    }

    public DryingItemBuilderJS entityPredicate(Predicate<Entity> entityPredicate)
    {
        this.entityPredicate.add(new EntityRequirement(entityPredicate), false);
        return this;
    }

    public DryingItemData build()
    {
        DryingItemData data = new DryingItemData(this.itemPredicate, this.result, this.entityPredicate, this.sound);
        data.setConfigType(ConfigData.Type.KUBEJS);
        return data;
    }
}
