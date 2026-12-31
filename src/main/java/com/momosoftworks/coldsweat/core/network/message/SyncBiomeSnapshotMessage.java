package com.momosoftworks.coldsweat.core.network.message;

import com.momosoftworks.coldsweat.client.gui.config.editor.BiomeIconRenderer;
import com.momosoftworks.coldsweat.util.world.BiomeSnapshot;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.network.NetworkEvent;

import java.util.function.Supplier;

public class SyncBiomeSnapshotMessage
{
    RegistryKey<Biome> biome;
    BiomeSnapshot snapshot;
    boolean isMissing;

    public SyncBiomeSnapshotMessage(RegistryKey<Biome> biome, BiomeSnapshot snapshot, boolean isMissing)
    {
        this.biome = biome;
        this.snapshot = snapshot;
        this.isMissing = isMissing;
    }

    public static void encode(SyncBiomeSnapshotMessage message, PacketBuffer buffer)
    {
        buffer.writeResourceLocation(message.biome.location());
        message.snapshot.write(buffer);
        buffer.writeBoolean(message.isMissing);
    }

    public static SyncBiomeSnapshotMessage decode(PacketBuffer buffer)
    {   return new SyncBiomeSnapshotMessage(RegistryKey.create(Registry.BIOME_REGISTRY, buffer.readResourceLocation()), BiomeSnapshot.read(buffer), buffer.readBoolean());
    }

    public static void handle(SyncBiomeSnapshotMessage message, Supplier<NetworkEvent.Context> contextSupplier)
    {
        NetworkEvent.Context context = contextSupplier.get();
        if (context.getDirection().getReceptionSide() == LogicalSide.CLIENT)
        {
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
            {   BiomeIconRenderer.setSnapshot(message.biome, message.snapshot, message.isMissing);
            }));
        }
        context.setPacketHandled(true);
    }
}
