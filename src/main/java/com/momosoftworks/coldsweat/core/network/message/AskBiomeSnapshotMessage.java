package com.momosoftworks.coldsweat.core.network.message;

import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.util.world.BiomeSnapshotManager;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public class AskBiomeSnapshotMessage implements CustomPacketPayload
{
    public static final CustomPacketPayload.Type<AskBiomeSnapshotMessage> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ColdSweat.MOD_ID, "ask_biome_snapshot"));
    public static final StreamCodec<FriendlyByteBuf, AskBiomeSnapshotMessage> CODEC = CustomPacketPayload.codec(AskBiomeSnapshotMessage::encode, AskBiomeSnapshotMessage::decode);

    ResourceKey<Biome> biome;

    public AskBiomeSnapshotMessage(ResourceKey<Biome> biome)
    {   this.biome = biome;
    }

    public static void encode(AskBiomeSnapshotMessage message, FriendlyByteBuf buffer)
    {   buffer.writeResourceKey(message.biome);
    }

    public static AskBiomeSnapshotMessage decode(FriendlyByteBuf buffer)
    {   return new AskBiomeSnapshotMessage(buffer.readResourceKey(Registries.BIOME));
    }

    public static void handle(AskBiomeSnapshotMessage message, IPayloadContext context)
    {
        context.enqueueWork(() ->
        {
            if (context.player() instanceof ServerPlayer player)
            {   BiomeSnapshotManager.request(player, message.biome);
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {   return TYPE;
    }
}
