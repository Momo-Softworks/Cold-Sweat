package com.momosoftworks.coldsweat.core.network.message;

import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.config.spec.EntitySettingsConfig;
import com.momosoftworks.coldsweat.config.spec.ItemSettingsConfig;
import com.momosoftworks.coldsweat.config.spec.MainSettingsConfig;
import com.momosoftworks.coldsweat.config.spec.WorldSettingsConfig;
import com.momosoftworks.coldsweat.core.network.ColdSweatPacketHandler;
import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import com.momosoftworks.coldsweat.config.ConfigLoadingHandler;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.util.serialization.DynamicHolder.SyncType;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.fml.util.thread.EffectiveSide;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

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
    CompoundTag configValues;
    // Compressed to stay under the packet size limit
    byte[] entries;
    @Nullable
    UUID menuOpener;
    // Whether this is the response to an edit from the config menu
    boolean editResponse;
    @Nullable
    String error;

    public SyncConfigSettingsMessage(RegistryAccess registryAccess)
    {   this(null, registryAccess);
    }

    public SyncConfigSettingsMessage(@Nullable UUID menuOpener, RegistryAccess registryAccess)
    {   this(ConfigSettings.encode(registryAccess), encodeEntries(registryAccess), menuOpener, false, null);
    }

    private SyncConfigSettingsMessage(CompoundTag values, byte[] entries, @Nullable UUID menuOpener, boolean editResponse, @Nullable String error)
    {   this.configValues = values;
        this.entries = entries;
        this.menuOpener = menuOpener;
        this.editResponse = editResponse;
        this.error = error;
    }

    /**
     * Sent to the player that edited an entry in the config menu
     * @param error Displayed in the menu, to tell the player why the edit failed. Null if it succeeded
     */
    public static SyncConfigSettingsMessage editResponse(@Nullable String error, RegistryAccess registryAccess)
    {   return new SyncConfigSettingsMessage(ConfigSettings.encode(registryAccess), encodeEntries(registryAccess), null, true, error);
    }

    private static byte[] encodeEntries(RegistryAccess registryAccess)
    {
        if (EffectiveSide.get().isClient()) return new byte[0];
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        try
        {   NbtIo.writeCompressed(ConfigLoadingHandler.encodeEntries(registryAccess), stream);
        }
        catch (IOException e)
        {   throw ColdSweat.LOGGER.throwing(new UncheckedIOException("Failed to encode config entries", e));
        }
        return stream.toByteArray();
    }

    public static void encode(SyncConfigSettingsMessage message, FriendlyByteBuf buffer)
    {
        buffer.writeNbt(message.configValues);
        buffer.writeByteArray(message.entries);
        buffer.writeOptional(Optional.ofNullable(message.menuOpener), FriendlyByteBuf::writeUUID);
        buffer.writeBoolean(message.editResponse);
        buffer.writeOptional(Optional.ofNullable(message.error), FriendlyByteBuf::writeUtf);
    }

    public static SyncConfigSettingsMessage decode(FriendlyByteBuf buffer)
    {
        return new SyncConfigSettingsMessage(buffer.readNbt(), buffer.readByteArray(), buffer.readOptional(FriendlyByteBuf::readUUID).orElse(null),
                                             buffer.readBoolean(), buffer.readOptional(FriendlyByteBuf::readUtf).orElse(null));
    }

    public static void handle(SyncConfigSettingsMessage message, Supplier<NetworkEvent.Context> contextSupplier)
    {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() ->
        {
            RegistryAccess registryAccess = RegistryHelper.getRegistryAccess();

            if (context.getDirection().getReceptionSide().isServer())
            {
                if (context.getSender() != null && context.getSender().hasPermissions(2))
                {
                    ConfigSettings.decode(message.configValues);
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
                {   ConfigSettings.decode(message.configValues);
                    // The client shares its entries with the server in singleplayer
                    if (SyncType.ONE_WAY.canReceive())
                    {   ConfigLoadingHandler.decodeEntries(NbtIo.readCompressed(new ByteArrayInputStream(message.entries)), registryAccess);
                    }
                    ClientOnlyHelper.onSettingsReceived();
                }
                catch (Exception e)
                {   ColdSweat.LOGGER.error("Failed to decode config settings from server: ", e);
                }
                ClientOnlyHelper.updateConfigEntries(message.editResponse, message.error);
                if (message.menuOpener != null && message.menuOpener.equals(ClientOnlyHelper.getClientPlayer().getUUID()))
                {   ClientOnlyHelper.openConfigScreen();
                }
            }
        });
        context.setPacketHandled(true);
    }
}
