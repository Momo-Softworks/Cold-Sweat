package com.momosoftworks.coldsweat.core.network.message;

import com.momosoftworks.coldsweat.util.world.BiomeSnapshotManager;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.network.NetworkEvent;

import java.util.function.Supplier;

public class AskBiomeSnapshotMessage
{
    RegistryKey<Biome> biome;

    public AskBiomeSnapshotMessage(RegistryKey<Biome> biome)
    {   this.biome = biome;
    }

    public static void encode(AskBiomeSnapshotMessage message, PacketBuffer buffer)
    {   buffer.writeResourceLocation(message.biome.location());
    }

    public static AskBiomeSnapshotMessage decode(PacketBuffer buffer)
    {   return new AskBiomeSnapshotMessage(RegistryKey.create(Registry.BIOME_REGISTRY, buffer.readResourceLocation()));
    }

    public static void handle(AskBiomeSnapshotMessage message, Supplier<NetworkEvent.Context> contextSupplier)
    {
        NetworkEvent.Context context = contextSupplier.get();
        if (context.getSender() != null && context.getDirection().getReceptionSide() == LogicalSide.SERVER)
        {
            context.enqueueWork(() ->
            {   BiomeSnapshotManager.request(context.getSender(), message.biome);
            });
        }
        context.setPacketHandled(true);
    }
}
