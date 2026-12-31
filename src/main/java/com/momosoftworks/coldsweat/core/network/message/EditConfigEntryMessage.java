package com.momosoftworks.coldsweat.core.network.message;

import net.minecraft.server.permissions.Permissions;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigEntry.State;
import com.momosoftworks.coldsweat.config.ConfigLoadingHandler;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData.Source;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Modifies a registry entry from the config menu. The server reloads configs in response.
 */
public class EditConfigEntryMessage implements CustomPacketPayload
{
    public static final CustomPacketPayload.Type<EditConfigEntryMessage> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "edit_config_entry"));
    public static final StreamCodec<FriendlyByteBuf, EditConfigEntryMessage> CODEC = CustomPacketPayload.codec(EditConfigEntryMessage::encode, EditConfigEntryMessage::decode);

    private static final int MAX_LENGTH = 262144;

    private final Identifier registry;
    private final Action action;
    @Nullable
    private final EntryReference entry;
    @Nullable
    private final JsonObject data;
    private final boolean toml;

    private EditConfigEntryMessage(Identifier registry, Action action, @Nullable EntryReference entry, @Nullable JsonObject data, boolean toml)
    {
        this.registry = registry;
        this.action = action;
        this.entry = entry;
        this.data = data;
        this.toml = toml;
    }

    public EditConfigEntryMessage(Action action, ConfigEntry<?> entry)
    {   this(entry.registry().id(), action, EntryReference.of(entry), null, false);
    }

    /**
     * @param entry The entry to replace, or null to create a new one
     * @param toml Whether to save the entry as TOML instead of JSON
     */
    public static <T extends ConfigData> EditConfigEntryMessage save(RegistryHolder<T> registry, @Nullable ConfigEntry<T> entry, JsonObject data, boolean toml)
    {   return new EditConfigEntryMessage(registry.id(), Action.SAVE, entry != null ? EntryReference.of(entry) : null, data, toml);
    }

    public static void encode(EditConfigEntryMessage message, FriendlyByteBuf buffer)
    {
        buffer.writeIdentifier(message.registry);
        buffer.writeEnum(message.action);
        buffer.writeOptional(Optional.ofNullable(message.entry), (buf, entry) -> entry.write(buf));
        buffer.writeOptional(Optional.ofNullable(message.data), (buf, data) -> buf.writeUtf(data.toString(), MAX_LENGTH));
        buffer.writeBoolean(message.toml);
    }

    public static EditConfigEntryMessage decode(FriendlyByteBuf buffer)
    {
        return new EditConfigEntryMessage(buffer.readIdentifier(), buffer.readEnum(Action.class), buffer.readOptional(buf -> EntryReference.read(buf)).orElse(null),
                                          buffer.readOptional(buf -> JsonParser.parseString(buf.readUtf(MAX_LENGTH)).getAsJsonObject()).orElse(null), buffer.readBoolean());
    }

    public static void handle(EditConfigEntryMessage message, IPayloadContext context)
    {
        context.enqueueWork(() ->
        {
            if (context.player() instanceof ServerPlayer player && player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
            {   Optional.ofNullable(ModRegistries.getRegistries().get(message.registry)).filter(RegistryHolder::isSynced).ifPresent(registry -> message.apply(registry, player));
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {   return TYPE;
    }

    private <T extends ConfigData> void apply(RegistryHolder<T> registry, ServerPlayer player)
    {
        RegistryAccess registryAccess = player.level().getServer().registryAccess();
        try
        {
            ConfigEntry<T> current = null;
            if (this.entry != null)
            {   current = registry.entries().stream().filter(entry -> this.entry.equals(EntryReference.of(entry))).findFirst()
                                              .orElseThrow(() -> new IllegalStateException("This entry was changed by someone else"));
            }
            else if (this.action != Action.SAVE) return;

            boolean isDatapack = current != null && current.data().source() == Source.DATAPACK;
            boolean allowed = switch (this.action)
            {
                case SAVE -> this.data != null && (current == null || current.canEdit());
                case REMOVE -> current.canEdit();
                case ENABLE -> isDatapack && current.state() == State.DISABLED;
                case RESET -> isDatapack && current.state() == State.EDITED;
            };
            if (!allowed)
            {   throw new IllegalStateException("This entry can't be edited");
            }

            switch (this.action)
            {
                case SAVE ->
                {
                    T data = registry.fromJson(this.data, registryAccess).getOrThrow();
                    registry.save(current, data, this.toml, registryAccess);
                }
                case REMOVE -> registry.remove(current, registryAccess);
                case ENABLE -> registry.enable(current, registryAccess);
                case RESET -> registry.reset(current, registryAccess);
            }
            ColdSweat.LOGGER.info("{} changed a {} config ({}, {})", player.getGameProfile().name(), registry.id(), this.action, current == null ? "new" : current.data().sourceId());
            // Sends the new entries to all players on the next tick
            ConfigLoadingHandler.loadConfigs(registryAccess);
            // Singleplayer servers don't tick while the config menu is open, so update the player's menu now
            PacketDistributor.sendToPlayer(player, new SyncConfigSettingsMessage(registryAccess));
        }
        catch (Exception e)
        {   ColdSweat.LOGGER.error("Error changing {} config", registry.id(), e);
            PacketDistributor.sendToPlayer(player, SyncConfigSettingsMessage.error(String.valueOf(e.getMessage()), registryAccess));
        }
    }

    /**
     * Identifies an entry on the server, only if its contents haven't changed
     */
    private record EntryReference(String id, Source source, State state, int hash)
    {
        static EntryReference of(ConfigEntry<?> entry)
        {   return new EntryReference(entry.data().sourceId(), entry.data().source(), entry.state(), entry.hash(RegistryHelper.getRegistryAccess()));
        }

        void write(FriendlyByteBuf buffer)
        {
            buffer.writeUtf(id);
            buffer.writeEnum(source);
            buffer.writeEnum(state);
            buffer.writeInt(hash);
        }

        static EntryReference read(FriendlyByteBuf buffer)
        {   return new EntryReference(buffer.readUtf(), buffer.readEnum(Source.class), buffer.readEnum(State.class), buffer.readInt());
        }
    }

    public enum Action
    {
        SAVE,
        // Deletes user-defined entries, and disables datapack entries
        REMOVE,
        ENABLE,
        RESET
    }
}
