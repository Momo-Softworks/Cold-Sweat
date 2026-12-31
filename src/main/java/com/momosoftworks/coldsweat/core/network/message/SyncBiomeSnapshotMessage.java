package com.momosoftworks.coldsweat.core.network.message;

import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.client.gui.config.editor.BiomeIconRenderer;
import com.momosoftworks.coldsweat.util.world.BiomeSnapshot;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public class SyncBiomeSnapshotMessage implements CustomPacketPayload
{
    public static final CustomPacketPayload.Type<SyncBiomeSnapshotMessage> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "sync_biome_snapshot"));
    public static final StreamCodec<FriendlyByteBuf, SyncBiomeSnapshotMessage> CODEC = CustomPacketPayload.codec(SyncBiomeSnapshotMessage::encode, SyncBiomeSnapshotMessage::decode);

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
        buffer.writeResourceKey(message.biome);
        message.snapshot.write(buffer);
        buffer.writeBoolean(message.isMissing);
    }

    public static SyncBiomeSnapshotMessage decode(FriendlyByteBuf buffer)
    {   return new SyncBiomeSnapshotMessage(buffer.readResourceKey(Registries.BIOME), BiomeSnapshot.read(buffer), buffer.readBoolean());
    }

    public static void handle(SyncBiomeSnapshotMessage message, IPayloadContext context)
    {
        context.enqueueWork(() ->
        {   BiomeIconRenderer.setSnapshot(message.biome, message.snapshot, message.isMissing);
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {   return TYPE;
    }
}
