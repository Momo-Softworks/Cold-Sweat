package com.momosoftworks.coldsweat.common.capability.insulation;

import com.google.common.collect.Multimap;
import com.mojang.datafixers.util.Pair;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.ConfiguredInsulation;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.common.capability.handler.ItemInsulationManager;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.*;

public class ItemInsulationCap implements IInsulatableCap
{
    public static final String INSULATION_KEY = "insulation";
    public static final String BUILTIN_INSULATION_KEY = "builtin_insulation";
    private static final String LEGACY_ADAPTATION_KEY = "InsulationAdaptation";
    private static final ResourceLocation ADAPTIVE = new ResourceLocation(ColdSweat.MOD_ID, "adaptive");

    private final ItemStack holder;
    private final List<Pair<ItemStack, List<Insulation>>> insulation = new ArrayList<>();
    private List<Insulation> builtinInsulation = new ArrayList<>();

    // Track config state & refresh insulation when changed
    private Multimap<Item, InsulatorData> matchedItems, matchedArmors, matchedCurios;
    private boolean loaded = false;

    // Insulation that could not be loaded due to missing configs; preserved in NBT
    private final List<List<CompoundTag>> missingInsulation = new ArrayList<>();
    private final List<CompoundTag> missingBuiltinInsulation = new ArrayList<>();

    public ItemInsulationCap(ItemStack holder)
    {   this.holder = holder;
    }

    private void initialize()
    {
        if (loaded) return;
        loaded = true;
        // Parse insulation directly from item NBT if present
        CompoundTag tag = holder.getTag();
        if (tag != null && (tag.contains(INSULATION_KEY) || tag.contains(BUILTIN_INSULATION_KEY)))
        {   this.deserializeNBT(tag);
        }
    }

    private void refreshInsulation()
    {
        this.initialize();
        Multimap<Item, InsulatorData> items = ConfigSettings.INSULATION_ITEMS.get();
        Multimap<Item, InsulatorData> armors = ConfigSettings.INSULATING_ARMORS.get();
        Multimap<Item, InsulatorData> curios = ConfigSettings.INSULATING_CURIOS.get();
        // Don't refresh if insulation up to date with current registries
        if (items == matchedItems && armors == matchedArmors && curios == matchedCurios) return;
        matchedItems = items;
        matchedArmors = armors;
        matchedCurios = curios;

        // Migrate the legacy adaptation factor of built-in insulation
        CompoundTag tag = holder.getTag();
        if (tag != null && tag.contains(LEGACY_ADAPTATION_KEY))
        {
            if (builtinInsulation.isEmpty() && missingBuiltinInsulation.isEmpty())
            {   missingBuiltinInsulation.add(legacyAdaptive(tag.getDouble(LEGACY_ADAPTATION_KEY)));
            }
            tag.remove(LEGACY_ADAPTATION_KEY);
        }

        List<InsulatorData> builtinInsulators = new ArrayList<>(ItemInsulationManager.getInsulatorsForSlotType(Insulation.Slot.ARMOR).get(holder.getItem()));
        builtinInsulators.addAll(ItemInsulationManager.getInsulatorsForSlotType(Insulation.Slot.CURIO).get(holder.getItem()));
        builtinInsulation = linkInsulationConfigs(builtinInsulation, missingBuiltinInsulation, builtinInsulators);

        for (int i = 0; i < insulation.size(); i++)
        {
            Pair<ItemStack, List<Insulation>> pair = insulation.get(i);
            insulation.set(i, Pair.of(pair.getFirst(), linkInsulationConfigs(pair.getSecond(), missingInsulation.get(i), ItemInsulationManager.getInsulatorsForItem(pair.getFirst(), Insulation.Slot.ITEM))));
        }
    }

    /**
     * Link existing Insulation instances to currently-loaded configs, or add it if absent; preserve missing instances in NBT
     */
    private static List<Insulation> linkInsulationConfigs(List<Insulation> current, List<CompoundTag> missingInsulation, List<InsulatorData> insulationConfigs)
    {
        List<ConfiguredInsulation> configurations = insulationConfigs.stream().map(InsulatorData::insulation).flatMap(Collection::stream).toList();
        List<Insulation> unclaimed = new ArrayList<>(current);
        List<Insulation> matched = new ArrayList<>();
        for (ConfiguredInsulation configuration : configurations)
        {
            ResourceLocation typeId = configuration.getTypeId();
            // Find a live instance of the same type
            Insulation instance = unclaimed.stream().filter(insul -> insul.getTypeId().equals(typeId)).findFirst().orElse(null);
            if (instance != null)
            {   unclaimed.remove(instance);
                instance.setConfiguration(configuration);
            }
            else // If not found, search unloaded "missing" NBT
            {
                CompoundTag missing = missingInsulation.stream().filter(tag -> tag.getString("type").equals(typeId.toString())).findFirst().orElse(null);
                if (missing != null)
                {   missingInsulation.remove(missing);
                    instance = configuration.createInstance(missing.getCompound("data"));
                }
                else instance = configuration.createInstance();
            }
            matched.add(instance);
        }
        // Keep data for unmatched instances
        for (Insulation instance : unclaimed)
        {
            if (!instance.getNBT().isEmpty())
            {   missingInsulation.add(instance.save());
            }
        }
        missingInsulation.removeIf(tag -> tag.getCompound("data").isEmpty());
        return matched;
    }

    private static CompoundTag legacyAdaptive(double factor)
    {
        CompoundTag tag = new CompoundTag();
        tag.putString("type", ADAPTIVE.toString());
        CompoundTag data = new CompoundTag();
        data.putDouble("factor", factor);
        tag.put("data", data);
        return tag;
    }

    @Override
    public List<Pair<ItemStack, List<Insulation>>> getInsulation()
    {
        this.refreshInsulation();
        return Collections.unmodifiableList(this.insulation);
    }

    @Override
    public List<Insulation> getBuiltinInsulation()
    {
        this.refreshInsulation();
        return Collections.unmodifiableList(this.builtinInsulation);
    }

    @Override
    public List<Insulation> getBuiltinInsulation(Insulation.Slot slot)
    {
        this.refreshInsulation();
        return this.builtinInsulation.stream().filter(insul -> insul.getInsulatorParent().slot() == slot).toList();
    }

    @Override
    public List<InsulatorData> getInsulators()
    {
        this.initialize();
        List<InsulatorData> insulators = new ArrayList<>();
        for (Pair<ItemStack, List<Insulation>> pair : insulation)
        {   insulators.addAll(ItemInsulationManager.getInsulatorsForItem(pair.getFirst(), Insulation.Slot.ITEM));
        }
        return insulators;
    }

    @Override
    public void addInsulationItem(ItemStack stack)
    {
        this.refreshInsulation();
        List<InsulatorData> insulators = ItemInsulationManager.getInsulatorsForItem(stack, Insulation.Slot.ITEM);
        if (!insulators.isEmpty())
        {   this.insulation.add(Pair.of(stack, linkInsulationConfigs(new ArrayList<>(), new ArrayList<>(), insulators)));
            this.missingInsulation.add(new ArrayList<>());
        }
    }

    @Override
    public ItemStack removeInsulationItem(ItemStack stack)
    {
        this.initialize();
        for (int i = 0; i < insulation.size(); i++)
        {
            if (insulation.get(i).getFirst().equals(stack))
            {   insulation.remove(i);
                missingInsulation.remove(i);
                break;
            }
        }
        return stack;
    }

    @Override
    public ItemStack getInsulationItem(int index)
    {   this.initialize();
        return this.insulation.get(index).getFirst();
    }

    @Override
    public boolean canAddInsulationItem(ItemStack armorItem, ItemStack insulationItem)
    {
        List<InsulatorData> newInsulators = ItemInsulationManager.getInsulatorsForItem(insulationItem, Insulation.Slot.ITEM);
        if (newInsulators.isEmpty())
        {   return false;
        }
        int needed = Math.max(1, newInsulators.stream().mapToInt(InsulatorData::slots).sum());
        return ItemInsulationManager.getSlotsFilled(armorItem) + needed <= ItemInsulationManager.getInsulationSlots(armorItem);
    }

    @Override
    public CompoundTag serializeNBT()
    {
        this.initialize();
        CompoundTag nbt = new CompoundTag();
        ListTag sewn = new ListTag();
        for (int i = 0; i < insulation.size(); i++)
        {
            Pair<ItemStack, List<Insulation>> pair = insulation.get(i);
            CompoundTag entry = new CompoundTag();
            entry.put("item", pair.getFirst().save(new CompoundTag()));
            entry.put(INSULATION_KEY, saveInstances(pair.getSecond(), missingInsulation.get(i)));
            sewn.add(entry);
        }
        if (!sewn.isEmpty())
        {   nbt.put(INSULATION_KEY, sewn);
        }
        // Built-in insulation only needs to be stored if it has data
        if (!missingBuiltinInsulation.isEmpty() || builtinInsulation.stream().anyMatch(insul -> !insul.getNBT().isEmpty()))
        {   nbt.put(BUILTIN_INSULATION_KEY, saveInstances(builtinInsulation, missingBuiltinInsulation));
        }
        return nbt;
    }

    private static ListTag saveInstances(List<Insulation> instances, List<CompoundTag> missingData)
    {
        ListTag list = new ListTag();
        for (Insulation instance : instances)
        {   list.add(instance.save());
        }
        for (CompoundTag tag : missingData)
        {   list.add(tag.copy());
        }
        return list;
    }

    @Override
    public void deserializeNBT(CompoundTag tag)
    {
        this.loaded = true;
        // Skip if nothing changed, to keep the live instances
        CompoundTag current = this.serializeNBT();
        if (Objects.equals(tag.get(INSULATION_KEY), current.get(INSULATION_KEY))
        && Objects.equals(tag.get(BUILTIN_INSULATION_KEY), current.get(BUILTIN_INSULATION_KEY)))
        {   return;
        }

        this.insulation.clear();
        this.missingInsulation.clear();
        ListTag sewn = tag.getList(INSULATION_KEY, 10);
        for (int i = 0; i < sewn.size(); i++)
        {
            CompoundTag entry = sewn.getCompound(i);
            ItemStack item = ItemStack.of(entry.getCompound("item"));
            if (!item.isEmpty())
            {   this.insulation.add(Pair.of(item, new ArrayList<>()));
                this.missingInsulation.add(loadInstances(entry.getList(INSULATION_KEY, 10)));
            }
        }
        this.builtinInsulation = new ArrayList<>();
        this.missingBuiltinInsulation.clear();
        this.missingBuiltinInsulation.addAll(loadInstances(tag.getList(BUILTIN_INSULATION_KEY, 10)));
        // Force instances to be matched with their definitions
        this.matchedItems = this.matchedArmors = this.matchedCurios = null;
    }

    private static List<CompoundTag> loadInstances(ListTag list)
    {
        List<CompoundTag> instances = new ArrayList<>();
        for (int i = 0; i < list.size(); i++)
        {
            CompoundTag instance = list.getCompound(i);
            // Legacy format; carry over the adaptation factor
            if (instance.contains("config_type") || instance.contains("id"))
            {
                getLegacyAdaptationFactor(instance).ifPresent(factor -> instances.add(legacyAdaptive(factor)));
                continue;
            }
            instances.add(instance.copy());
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
    public void copy(IInsulatableCap cap)
    {   this.deserializeNBT(cap.serializeNBT());
    }
}
