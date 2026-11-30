package com.momosoftworks.coldsweat.common.capability.insulation;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.ConfiguredInsulation;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.common.capability.handler.ItemInsulationManager;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.*;

/**
 * Immutable. Holds the insulator items sewn onto an item, and the saved data of its {@link Insulation} instances.<br>
 * Instances are recreated from the current configs when read; changes to their NBT are saved with {@link #withSewnInstances} or {@link #withBuiltinInstances}.
 */
public final class ItemInsulationCap
{
    public static final String INSULATION_KEY = "insulation";
    public static final String BUILTIN_INSULATION_KEY = "builtin_insulation";
    private static final ResourceLocation ADAPTIVE = ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "adaptive");

    // Sewn insulator items, with their instances' saved data
    private final List<Pair<ItemStack, List<CompoundTag>>> insulation;
    // Saved data of the item's built-in instances. Only stored if they have data
    private final List<CompoundTag> builtinInsulation;

    private static final Codec<Pair<ItemStack, List<CompoundTag>>> SEWN_ITEM_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ItemStack.CODEC.fieldOf("item").forGetter(Pair::getFirst),
            CompoundTag.CODEC.listOf().optionalFieldOf(INSULATION_KEY, List.of()).forGetter(Pair::getSecond)
    ).apply(instance, (item, instances) -> Pair.of(item, loadInstances(instances))));

    public static final Codec<ItemInsulationCap> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            SEWN_ITEM_CODEC.listOf().optionalFieldOf(INSULATION_KEY, List.of()).forGetter(ItemInsulationCap::insulation),
            CompoundTag.CODEC.listOf().optionalFieldOf(BUILTIN_INSULATION_KEY, List.of()).forGetter(ItemInsulationCap::builtinInsulation)
    ).apply(instance, (sewn, builtin) -> new ItemInsulationCap(sewn, loadInstances(builtin))));

    public static final StreamCodec<RegistryFriendlyByteBuf, ItemInsulationCap> STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public static final ItemInsulationCap EMPTY = new ItemInsulationCap(List.of(), List.of());

    public ItemInsulationCap(List<Pair<ItemStack, List<CompoundTag>>> insulation, List<CompoundTag> builtinInsulation)
    {
        this.insulation = insulation.stream().map(pair -> Pair.of(pair.getFirst(), List.copyOf(pair.getSecond()))).toList();
        this.builtinInsulation = List.copyOf(builtinInsulation);
    }

    /**
     * @return The sewn insulator items, with their instances' saved data. Do not modify the data.
     */
    public List<Pair<ItemStack, List<CompoundTag>>> insulation()
    {   return insulation;
    }

    /**
     * @return The saved data of the item's built-in instances. Do not modify the data.
     */
    public List<CompoundTag> builtinInsulation()
    {   return builtinInsulation;
    }

    public boolean isEmpty()
    {   return insulation.isEmpty() && builtinInsulation.isEmpty();
    }

    /**
     * @return The sewn insulator items, with new instances of their insulation
     */
    public List<Pair<ItemStack, List<Insulation>>> getInsulation()
    {
        List<Pair<ItemStack, List<Insulation>>> instances = new ArrayList<>();
        for (Pair<ItemStack, List<CompoundTag>> pair : insulation)
        {   instances.add(Pair.of(pair.getFirst(), linkInstances(ItemInsulationManager.getInsulatorsForItem(pair.getFirst(), Insulation.Slot.ITEM), pair.getSecond())));
        }
        return instances;
    }

    public List<InsulatorData> getInsulators()
    {
        List<InsulatorData> insulators = new ArrayList<>();
        for (Pair<ItemStack, List<CompoundTag>> pair : insulation)
        {   insulators.addAll(ItemInsulationManager.getInsulatorsForItem(pair.getFirst(), Insulation.Slot.ITEM));
        }
        return insulators;
    }

    public int getSewnSlotsFilled()
    {   return this.getInsulators().stream().mapToInt(InsulatorData::slots).sum();
    }

    public ItemStack getInsulationItem(int index)
    {   return insulation.get(index).getFirst();
    }

    public ItemInsulationCap addInsulationItem(ItemStack stack)
    {
        if (ItemInsulationManager.getInsulatorsForItem(stack, Insulation.Slot.ITEM).isEmpty())
        {   return this;
        }
        List<Pair<ItemStack, List<CompoundTag>>> newInsulation = new ArrayList<>(insulation);
        newInsulation.add(Pair.of(stack, List.of()));
        return new ItemInsulationCap(newInsulation, builtinInsulation);
    }

    public ItemInsulationCap removeInsulationItem(int index)
    {
        if (index < 0 || index >= insulation.size()) return this;
        List<Pair<ItemStack, List<CompoundTag>>> newInsulation = new ArrayList<>(insulation);
        newInsulation.remove(index);
        return new ItemInsulationCap(newInsulation, builtinInsulation);
    }

    public ItemInsulationCap removeInsulationItem(ItemStack stack)
    {
        int index = -1;
        for (int i = 0; i < insulation.size(); i++)
        {
            ItemStack item = insulation.get(i).getFirst();
            if (item == stack)
            {   index = i;
                break;
            }
            if (index == -1 && ItemStack.matches(item, stack))
            {   index = i;
            }
        }
        return this.removeInsulationItem(index);
    }

    public boolean canAddInsulationItem(ItemStack armorItem, ItemStack insulationItem)
    {
        List<InsulatorData> newInsulators = ItemInsulationManager.getInsulatorsForItem(insulationItem, Insulation.Slot.ITEM);
        if (newInsulators.isEmpty())
        {   return false;
        }
        int needed = Math.max(1, newInsulators.stream().mapToInt(InsulatorData::slots).sum());
        int filled = ItemInsulationManager.getBuiltinSlotsFilled(armorItem) + this.getSewnSlotsFilled();
        return filled + needed <= ItemInsulationManager.getInsulationSlots(armorItem);
    }

    /**
     * @return A copy with the given instances' data saved for the sewn item at the given index
     */
    public ItemInsulationCap withSewnInstances(int sewnIndex, List<Insulation> instances)
    {
        List<Pair<ItemStack, List<CompoundTag>>> newInsulation = new ArrayList<>(insulation);
        Pair<ItemStack, List<CompoundTag>> pair = newInsulation.get(sewnIndex);
        newInsulation.set(sewnIndex, Pair.of(pair.getFirst(), saveInstances(instances, pair.getSecond())));
        return new ItemInsulationCap(newInsulation, builtinInsulation);
    }

    /**
     * @param previous The saved data the instances were created from
     * @return A copy with the given built-in instances' data saved
     */
    public ItemInsulationCap withBuiltinInstances(List<Insulation> instances, List<CompoundTag> previous)
    {   return new ItemInsulationCap(insulation, saveInstances(instances, previous));
    }

    /**
     * Creates instances of the insulators' insulation, with the saved data of the same type
     */
    public static List<Insulation> linkInstances(Collection<InsulatorData> insulators, List<CompoundTag> saved)
    {
        List<CompoundTag> unclaimed = new ArrayList<>(saved);
        List<Insulation> instances = new ArrayList<>();
        for (InsulatorData insulator : insulators)
        {
            for (ConfiguredInsulation configuration : insulator.insulation())
            {
                String typeId = configuration.getTypeId().toString();
                CompoundTag match = unclaimed.stream().filter(tag -> tag.getString("type").equals(typeId)).findFirst().orElse(null);
                if (match != null)
                {   unclaimed.remove(match);
                    instances.add(configuration.createInstance(match.getCompound("data")));
                }
                else instances.add(configuration.createInstance());
            }
        }
        return instances;
    }

    /**
     * Saves the instances' data, keeping data of other types that can't be loaded right now
     */
    private static List<CompoundTag> saveInstances(List<Insulation> instances, List<CompoundTag> previous)
    {
        List<CompoundTag> unclaimed = new ArrayList<>(previous);
        for (Insulation instance : instances)
        {
            String typeId = instance.getTypeId().toString();
            unclaimed.stream().filter(tag -> tag.getString("type").equals(typeId)).findFirst().ifPresent(unclaimed::remove);
        }
        unclaimed.removeIf(tag -> tag.getCompound("data").isEmpty());
        // Nothing to store if no instance has data
        if (unclaimed.isEmpty() && instances.stream().allMatch(instance -> instance.getNBT().isEmpty()))
        {   return List.of();
        }
        List<CompoundTag> saved = new ArrayList<>();
        for (Insulation instance : instances)
        {   saved.add(instance.save());
        }
        for (CompoundTag tag : unclaimed)
        {   saved.add(tag.copy());
        }
        return saved;
    }

    /**
     * @return Saved data for an adaptive instance with the given factor
     */
    public static CompoundTag legacyAdaptive(double factor)
    {
        CompoundTag tag = new CompoundTag();
        tag.putString("type", ADAPTIVE.toString());
        CompoundTag data = new CompoundTag();
        data.putDouble("factor", factor);
        tag.put("data", data);
        return tag;
    }

    private static List<CompoundTag> loadInstances(List<CompoundTag> list)
    {
        List<CompoundTag> instances = new ArrayList<>();
        for (CompoundTag instance : list)
        {
            // Legacy format stored whole insulators; carry over the adaptation factor
            if (instance.contains("config_type") || instance.contains("id"))
            {   getLegacyAdaptationFactor(instance).ifPresent(factor -> instances.add(legacyAdaptive(factor)));
                continue;
            }
            instances.add(instance);
        }
        return instances;
    }

    private static Optional<Double> getLegacyAdaptationFactor(CompoundTag legacyInsulator)
    {
        List<CompoundTag> values = new ArrayList<>();
        if (legacyInsulator.contains("insulation", 9))
        {   legacyInsulator.getList("insulation", 10).forEach(value -> values.add((CompoundTag) value));
        }
        else if (legacyInsulator.contains("insulation", 10))
        {   values.add(legacyInsulator.getCompound("insulation"));
        }
        return values.stream().filter(value -> value.contains("factor")).map(value -> value.getDouble("factor")).findFirst();
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (!(obj instanceof ItemInsulationCap other)
        || insulation.size() != other.insulation.size()
        || !builtinInsulation.equals(other.builtinInsulation))
        {   return false;
        }
        for (int i = 0; i < insulation.size(); i++)
        {
            Pair<ItemStack, List<CompoundTag>> pair = insulation.get(i);
            Pair<ItemStack, List<CompoundTag>> otherPair = other.insulation.get(i);
            if (!ItemStack.matches(pair.getFirst(), otherPair.getFirst()) || !pair.getSecond().equals(otherPair.getSecond()))
            {   return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode()
    {
        int hash = builtinInsulation.hashCode();
        for (Pair<ItemStack, List<CompoundTag>> pair : insulation)
        {   hash = 31 * hash + ItemStack.hashItemAndComponents(pair.getFirst()) * 31 + pair.getFirst().getCount() + pair.getSecond().hashCode();
        }
        return hash;
    }

    @Override
    public String toString()
    {   return "ItemInsulationCap{insulation=" + insulation + ", builtinInsulation=" + builtinInsulation + "}";
    }
}
