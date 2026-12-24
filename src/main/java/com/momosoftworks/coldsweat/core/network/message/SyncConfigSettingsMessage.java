package com.momosoftworks.coldsweat.core.network.message;

import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.config.spec.EntitySettingsConfig;
import com.momosoftworks.coldsweat.config.spec.ItemSettingsConfig;
import com.momosoftworks.coldsweat.config.spec.MainSettingsConfig;
import com.momosoftworks.coldsweat.config.spec.WorldSettingsConfig;
import com.momosoftworks.coldsweat.core.network.BufferHelper;
import com.momosoftworks.coldsweat.core.network.ColdSweatPacketHandler;
import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import com.momosoftworks.coldsweat.config.ConfigLoadingHandler;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.util.serialization.DynamicHolder.SyncType;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fml.common.thread.EffectiveSide;
import net.minecraftforge.fml.network.NetworkEvent;
import net.minecraftforge.fml.network.PacketDistributor;

import javax.annotation.Nullable;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Syncs config settings, and the registry entries that some of them are filled from.<br>
 * Registry entries are only sent to the client.
 */
public class SyncConfigSettingsMessage
{
    CompoundNBT configValues;
    // Compressed to stay under the packet size limit
    byte[] entries;
    @Nullable
    UUID menuOpener;
    @Nullable
    String error;

    public SyncConfigSettingsMessage(DynamicRegistries registryAccess)
    {   this(null, registryAccess);
    }

    public SyncConfigSettingsMessage(@Nullable UUID menuOpener, DynamicRegistries registryAccess)
    {   this(ConfigSettings.encode(registryAccess), encodeEntries(registryAccess), menuOpener, null);
    }

    private SyncConfigSettingsMessage(CompoundNBT values, byte[] entries, @Nullable UUID menuOpener, @Nullable String error)
    {   this.configValues = values;
        this.entries = entries;
        this.menuOpener = menuOpener;
        this.error = error;
    }

    /**
     * @param error Displayed in the config menu, to tell the player why an edit failed
     */
    public static SyncConfigSettingsMessage error(String error, DynamicRegistries registryAccess)
    {   return new SyncConfigSettingsMessage(ConfigSettings.encode(registryAccess), encodeEntries(registryAccess), null, error);
    }

    private static byte[] encodeEntries(DynamicRegistries registryAccess)
    {
        if (EffectiveSide.get().isClient()) return new byte[0];
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        try
        {   CompressedStreamTools.writeCompressed(ConfigLoadingHandler.encodeEntries(registryAccess), stream);
        }
        catch (IOException e)
        {   throw ColdSweat.LOGGER.throwing(new UncheckedIOException("Failed to encode config entries", e));
        }
        return stream.toByteArray();
    }

    public static void encode(SyncConfigSettingsMessage message, PacketBuffer buffer)
    {
        buffer.writeNbt(message.configValues);
        buffer.writeByteArray(message.entries);
        BufferHelper.writeOptional(buffer, Optional.ofNullable(message.menuOpener), PacketBuffer::writeUUID);
        BufferHelper.writeOptional(buffer, Optional.ofNullable(message.error), PacketBuffer::writeUtf);
    }

    public static SyncConfigSettingsMessage decode(PacketBuffer buffer)
    {
        return new SyncConfigSettingsMessage(buffer.readNbt(), buffer.readByteArray(), BufferHelper.readOptional(buffer, PacketBuffer::readUUID).orElse(null),
                                             BufferHelper.readOptional(buffer, buf -> buf.readUtf(32767)).orElse(null));
    }

    public static void handle(SyncConfigSettingsMessage message, Supplier<NetworkEvent.Context> contextSupplier)
    {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() ->
        {
            DynamicRegistries registryAccess = RegistryHelper.getDynamicRegistries();

            if (context.getDirection().getReceptionSide().isServer())
            {
                if (context.getSender() != null && context.getSender().hasPermissions(2))
                {
                    ConfigSettings.decode(message.configValues, registryAccess);
                    ConfigSettings.saveValues(registryAccess);
                    MainSettingsConfig.save();
                    WorldSettingsConfig.save();
                    ItemSettingsConfig.save();
                    EntitySettingsConfig.save();
                    ColdSweatPacketHandler.INSTANCE.send(PacketDistributor.ALL.noArg(), new SyncConfigSettingsMessage(null, registryAccess));
                }
            }
            else if (context.getDirection().getReceptionSide().isClient())
            {
                try
                {   ConfigSettings.decode(message.configValues, registryAccess);
                    // The client shares its entries with the server in singleplayer
                    if (SyncType.ONE_WAY.canReceive())
                    {   ConfigLoadingHandler.decodeEntries(CompressedStreamTools.readCompressed(new ByteArrayInputStream(message.entries)), registryAccess);
                    }
                }
                catch (Exception e)
                {   ColdSweat.LOGGER.error("Failed to decode config settings from server: ", e);
                }
                ClientOnlyHelper.updateConfigEntries(message.error);
                if (message.menuOpener != null && message.menuOpener.equals(ClientOnlyHelper.getClientPlayer().getUUID()))
                {   ClientOnlyHelper.openConfigScreen();
                }
            }
        });
        context.setPacketHandled(true);
    }
}
