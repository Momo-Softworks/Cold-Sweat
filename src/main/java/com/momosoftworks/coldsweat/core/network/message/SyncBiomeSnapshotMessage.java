package com.momosoftworks.coldsweat.core.network.message;

import com.momosoftworks.coldsweat.client.gui.config.editor.BiomeIconRenderer;
import com.momosoftworks.coldsweat.util.world.BiomeSnapshot;
import net.minecraft.core.Registry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SyncBiomeSnapshotMessage
{
    ResourceKey<Biome> biome;
    BiomeSnapshot snapshot;
    boolean isMissing;

    public SyncBiomeSnapshotMessage(ResourceKey<Biome> biome, BiomeSnapshot snapshot, boolean isMissing)
    {
        this.biome = biome;
        this.snapshot = snapshot;
        this.isMissing = isMissing;
    }

    public static void encode(SyncBiomeSnapshotMessage message, FriendlyByteBuf buffer)
    {
        buffer.writeResourceLocation(message.biome.location());
        message.snapshot.write(buffer);
        buffer.writeBoolean(message.isMissing);
    }

    public static SyncBiomeSnapshotMessage decode(FriendlyByteBuf buffer)
    {   return new SyncBiomeSnapshotMessage(ResourceKey.create(Registry.BIOME_REGISTRY, buffer.readResourceLocation()), BiomeSnapshot.read(buffer), buffer.readBoolean());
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
