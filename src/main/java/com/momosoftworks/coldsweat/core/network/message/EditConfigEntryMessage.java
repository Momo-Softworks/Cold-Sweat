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
    // The entry that comes after this one once it is moved
    @Nullable
    private final EntryReference next;
    @Nullable
    private final JsonObject data;
    private final boolean toml;

    private EditConfigEntryMessage(Identifier registry, Action action, @Nullable EntryReference entry, @Nullable EntryReference next, @Nullable JsonObject data, boolean toml)
    {
        this.registry = registry;
        this.action = action;
        this.entry = entry;
        this.next = next;
        this.data = data;
        this.toml = toml;
    }

    public EditConfigEntryMessage(Action action, ConfigEntry<?> entry)
    {   this(entry.registry().id(), action, EntryReference.of(entry), null, null, false);
    }

    /**
     * @param entry The entry to replace, or null to create a new one
     * @param toml Whether to save the entry as TOML instead of JSON
     */
    public static <T extends ConfigData> EditConfigEntryMessage save(RegistryHolder<T> registry, @Nullable ConfigEntry<T> entry, JsonObject data, boolean toml)
    {   return new EditConfigEntryMessage(registry.id(), Action.SAVE, entry != null ? EntryReference.of(entry) : null, null, data, toml);
    }

    /**
     * @param next The entry to place it before, or null to move it to the end
     */
    public static <T extends ConfigData> EditConfigEntryMessage move(ConfigEntry<T> entry, @Nullable ConfigEntry<T> next)
    {   return new EditConfigEntryMessage(entry.registry().id(), Action.MOVE, EntryReference.of(entry), next != null ? EntryReference.of(next) : null, null, false);
    }

    public static EditConfigEntryMessage resetOrder(RegistryHolder<?> registry)
    {   return new EditConfigEntryMessage(registry.id(), Action.RESET_ORDER, null, null, null, false);
    }

    public static void encode(EditConfigEntryMessage message, FriendlyByteBuf buffer)
    {
        buffer.writeIdentifier(message.registry);
        buffer.writeEnum(message.action);
        buffer.writeOptional(Optional.ofNullable(message.entry), (buf, entry) -> entry.write(buf));
        buffer.writeOptional(Optional.ofNullable(message.next), (buf, entry) -> entry.write(buf));
        buffer.writeOptional(Optional.ofNullable(message.data), (buf, data) -> buf.writeUtf(data.toString(), MAX_LENGTH));
        buffer.writeBoolean(message.toml);
    }

    public static EditConfigEntryMessage decode(FriendlyByteBuf buffer)
    {
        return new EditConfigEntryMessage(buffer.readIdentifier(), buffer.readEnum(Action.class), buffer.readOptional(buf -> EntryReference.read(buf)).orElse(null),
                                          buffer.readOptional(buf -> EntryReference.read(buf)).orElse(null),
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
            ConfigEntry<T> current = this.entry != null ? this.entry.find(registry) : null;
            if (current == null && this.action != Action.SAVE && this.action != Action.RESET_ORDER) return;

            boolean isDatapack = current != null && current.data().source() == Source.DATAPACK;
            boolean allowed = switch (this.action)
            {
                case SAVE -> this.data != null && (current == null || current.canEdit());
                case REMOVE -> current.canEdit();
                case ENABLE -> isDatapack && current.state() == State.DISABLED;
                case RESET -> isDatapack && current.state() == State.EDITED;
                case MOVE, RESET_ORDER -> true;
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
                case MOVE -> registry.move(current, this.next != null ? this.next.find(registry) : null, registryAccess);
                case RESET_ORDER -> registry.resetOrder();
            }
            ColdSweat.LOGGER.info("{} changed a {} config ({}, {})", player.getGameProfile().name(), registry.id(), this.action, this.action == Action.RESET_ORDER ? "all" : current == null ? "new" : current.data().sourceId());
            // Sends the new entries to all players on the next tick
            ConfigLoadingHandler.loadConfigs(registryAccess);
            // Singleplayer servers don't tick while the config menu is open, so update the player's menu now
            PacketDistributor.sendToPlayer(player, SyncConfigSettingsMessage.editResponse(null, registryAccess));
        }
        catch (Exception e)
        {   ColdSweat.LOGGER.error("Error changing {} config", registry.id(), e);
            PacketDistributor.sendToPlayer(player, SyncConfigSettingsMessage.editResponse(String.valueOf(e.getMessage()), registryAccess));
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

        <T extends ConfigData> ConfigEntry<T> find(RegistryHolder<T> registry)
        {   return registry.entries().stream().filter(entry -> this.equals(of(entry))).findFirst()
                           .orElseThrow(() -> new IllegalStateException("This entry was changed by someone else"));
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
        RESET,
        // Changes the entry's priority
        MOVE,
        RESET_ORDER
    }
}
