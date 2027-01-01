package com.momosoftworks.coldsweat.data.codec.configuration;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.RequirementHolder;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemComponentsRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.requirement.NbtRequirement;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.RegistryList;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import net.minecraft.world.item.ItemStack;


public class ItemInsulationSlotsData extends ConfigData implements RequirementHolder
{
    final NegatableList<ItemRequirement> item;
    final int slots;

    public ItemInsulationSlotsData(NegatableList<ItemRequirement> item, int slots, NegatableList<String> requiredMods)
    {
        super(requiredMods);
        this.item = item;
        this.slots = slots;
    }

    public ItemInsulationSlotsData(NegatableList<ItemRequirement> item, int slots)
    {   this(item, slots, new NegatableList<>());
    }

    public static final Codec<ItemInsulationSlotsData> CODEC = createCodec(RecordCodecBuilder.create(instance -> instance.group(
            NegatableList.codec(ItemRequirement.CODEC).optionalFieldOf("item", new NegatableList<>()).forGetter(ItemInsulationSlotsData::item),
            Codec.INT.fieldOf("slots").forGetter(ItemInsulationSlotsData::slots)
    ).apply(instance, ItemInsulationSlotsData::new)));

    /**
     * Format: {@code ["item_id", slots, *"{nbt}"]}
     */
    public static final Codec<ItemInsulationSlotsData> TOML_CODEC = TomlCodec.create(instance -> instance.group(
            TomlCodec.element(ConfigHelper.ITEM_LIST_CODEC, "item_id").forGetter(data -> RegistryList.merge(data.item(), ItemRequirement::ids)),
            TomlCodec.element(Codec.INT, "slots").forGetter(ItemInsulationSlotsData::slots),
            TomlCodec.optionalElement(ItemComponentsRequirement.TOML_CODEC, "nbt", ItemComponentsRequirement.NONE).forGetter(data -> data.item().first().map(ItemRequirement::components).orElse(ItemComponentsRequirement.NONE))
    ).apply(instance, (items, slots, nbt) -> new ItemInsulationSlotsData(new NegatableList<>(new ItemRequirement(items, nbt)), slots)));

    public NegatableList<ItemRequirement> item()
    {   return item;
    }
    public int slots()
    {   return slots;
    }

    @Override
    public boolean test(ItemStack stack)
    {   return item.test(req -> req.test(stack, true));
    }

    @Override
    public Codec<ItemInsulationSlotsData> getCodec()
    {   return CODEC;
    }
}
