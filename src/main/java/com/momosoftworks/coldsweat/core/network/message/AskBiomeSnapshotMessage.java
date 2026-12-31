package com.momosoftworks.coldsweat.core.network.message;

import com.momosoftworks.coldsweat.util.world.BiomeSnapshotManager;
import net.minecraft.core.Registry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class AskBiomeSnapshotMessage
{
    ResourceKey<Biome> biome;

    public AskBiomeSnapshotMessage(ResourceKey<Biome> biome)
    {   this.biome = biome;
    }

    public static void encode(AskBiomeSnapshotMessage message, FriendlyByteBuf buffer)
    {   buffer.writeResourceLocation(message.biome.location());
    }

    public static AskBiomeSnapshotMessage decode(FriendlyByteBuf buffer)
    {   return new AskBiomeSnapshotMessage(ResourceKey.create(Registry.BIOME_REGISTRY, buffer.readResourceLocation()));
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
