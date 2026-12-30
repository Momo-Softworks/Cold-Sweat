package com.momosoftworks.coldsweat.core.init;

import net.minecraft.nbt.NbtAccounter;
import com.mojang.serialization.Codec;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.common.capability.insulation.ItemInsulationCap;
import com.momosoftworks.coldsweat.data.item_component.SoulspringLampData;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModItemComponents
{
    public static final DeferredRegister<DataComponentType<?>> DATA_COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, ColdSweat.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SoulspringLampData>> SOULSPRING_LAMP_DATA = DATA_COMPONENTS.register("soulspring_data",
                                               () -> DataComponentType.<SoulspringLampData>builder().persistent(SoulspringLampData.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(SoulspringLampData.CODEC, NbtAccounter::defaultQuota)).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemInsulationCap>> ARMOR_INSULATION = DATA_COMPONENTS.register("armor_insulation",
                                               () -> DataComponentType.<ItemInsulationCap>builder().persistent(ItemInsulationCap.CODEC).networkSynchronized(ItemInsulationCap.STREAM_CODEC).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Double>> ARMOR_ADAPTATION = DATA_COMPONENTS.register("armor_adaptation",
                                               () -> DataComponentType.<Double>builder().persistent(Codec.DOUBLE).networkSynchronized(ByteBufCodecs.DOUBLE).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Double>> WATER_TEMPERATURE = DATA_COMPONENTS.register("temperature",
                                               () -> DataComponentType.<Double>builder().persistent(Codec.DOUBLE).networkSynchronized(ByteBufCodecs.DOUBLE).build());

    /* DEPRECATED Components */
    @Deprecated(since = "2.4", forRemoval = true)
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Double>> SOULSPRING_LAMP_FUEL = DATA_COMPONENTS.register("fuel",
                                               () -> DataComponentType.<Double>builder().persistent(Codec.DOUBLE).networkSynchronized(ByteBufCodecs.DOUBLE).build());
}
