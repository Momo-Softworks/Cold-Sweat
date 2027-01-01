package com.momosoftworks.coldsweat.core.network.message;

import java.util.Objects;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.config.ConfigEntry.State;
import com.momosoftworks.coldsweat.config.ConfigLoadingHandler;
import com.momosoftworks.coldsweat.core.network.BufferHelper;
import com.momosoftworks.coldsweat.core.network.ColdSweatPacketHandler;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.RegistryHolder;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData.Source;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraftforge.fml.network.NetworkEvent;
import net.minecraftforge.fml.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Modifies a registry entry from the config menu. The server reloads configs in response.
 */
public class EditConfigEntryMessage
{
    private static final int MAX_LENGTH = 262144;

    private final ResourceLocation registry;
    private final Action action;
    @Nullable
    private final EntryReference entry;
    // The entry that comes after this one once it is moved
    @Nullable
    private final EntryReference next;
    @Nullable
    private final JsonObject data;
    private final boolean toml;

    private EditConfigEntryMessage(ResourceLocation registry, Action action, @Nullable EntryReference entry, @Nullable EntryReference next, @Nullable JsonObject data, boolean toml)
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

    public static void encode(EditConfigEntryMessage message, PacketBuffer buffer)
    {
        buffer.writeResourceLocation(message.registry);
        buffer.writeEnum(message.action);
        BufferHelper.writeOptional(buffer, Optional.ofNullable(message.entry), (buf, entry) -> entry.write(buf));
        BufferHelper.writeOptional(buffer, Optional.ofNullable(message.next), (buf, entry) -> entry.write(buf));
        BufferHelper.writeOptional(buffer, Optional.ofNullable(message.data), (buf, data) -> buf.writeUtf(data.toString(), MAX_LENGTH));
        buffer.writeBoolean(message.toml);
    }

    public static EditConfigEntryMessage decode(PacketBuffer buffer)
    {
        return new EditConfigEntryMessage(buffer.readResourceLocation(), buffer.readEnum(Action.class), BufferHelper.readOptional(buffer, EntryReference::read).orElse(null),
                                          BufferHelper.readOptional(buffer, EntryReference::read).orElse(null),
                                          BufferHelper.readOptional(buffer, buf -> new JsonParser().parse(buf.readUtf(MAX_LENGTH)).getAsJsonObject()).orElse(null), buffer.readBoolean());
    }

    public static void handle(EditConfigEntryMessage message, Supplier<NetworkEvent.Context> contextSupplier)
    {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() ->
        {
            ServerPlayerEntity player = context.getSender();
            if (player != null && player.hasPermissions(2))
            {   Optional.ofNullable(ModRegistries.getRegistries().get(message.registry)).filter(RegistryHolder::isSynced).ifPresent(registry -> message.apply(registry, player));
            }
        });
        context.setPacketHandled(true);
    }

    private <T extends ConfigData> void apply(RegistryHolder<T> registry, ServerPlayerEntity player)
    {
        DynamicRegistries registryAccess = player.server.registryAccess();
        try
        {
            ConfigEntry<T> current = this.entry != null ? this.entry.find(registry) : null;
            if (current == null && this.action != Action.SAVE && this.action != Action.RESET_ORDER) return;

            boolean isDatapack = current != null && current.data().source() == Source.DATAPACK;
            boolean allowed = false;
            switch (this.action)
            {
                case SAVE : allowed = this.data != null && (current == null || current.canEdit()); break;
                case REMOVE : allowed = current.canEdit(); break;
                case ENABLE : allowed = isDatapack && current.state() == State.DISABLED; break;
                case RESET : allowed = isDatapack && current.state() == State.EDITED; break;
                case MOVE :
                case RESET_ORDER : allowed = true; break;
            }
            if (!allowed)
            {   throw new IllegalStateException("This entry can't be edited");
            }

            switch (this.action)
            {
                case SAVE :
                {
                    T data = registry.fromJson(this.data, registryAccess).getOrThrow(false, message -> {});
                    registry.save(current, data, this.toml, registryAccess);
                    break;
                }
                case REMOVE : registry.remove(current, registryAccess); break;
                case ENABLE : registry.enable(current, registryAccess); break;
                case RESET : registry.reset(current, registryAccess); break;
                case MOVE : registry.move(current, this.next != null ? this.next.find(registry) : null, registryAccess); break;
                case RESET_ORDER : registry.resetOrder(); break;
            }
            ColdSweat.LOGGER.info("{} changed a {} config ({}, {})", player.getGameProfile().getName(), registry.id(), this.action, this.action == Action.RESET_ORDER ? "all" : current == null ? "new" : current.data().sourceId());
            // Sends the new entries to all players on the next tick
            ConfigLoadingHandler.loadConfigs(registryAccess);
            // Singleplayer servers don't tick while the config menu is open, so update the player's menu now
            ColdSweatPacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), SyncConfigSettingsMessage.editResponse(null, registryAccess));
        }
        catch (Exception e)
        {   ColdSweat.LOGGER.error("Error changing {} config", registry.id(), e);
            ColdSweatPacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), SyncConfigSettingsMessage.editResponse(String.valueOf(e.getMessage()), registryAccess));
        }
    }

    /**
     * Identifies an entry on the server, only if its contents haven't changed
     */
    private static class EntryReference
    {
        private final String id;
        private final Source source;
        private final State state;
        private final int hash;

        EntryReference(String id, Source source, State state, int hash)
        {   this.id = id;
            this.source = source;
            this.state = state;
            this.hash = hash;
        }

        public String id()
        {   return id;
        }
        public Source source()
        {   return source;
        }
        public State state()
        {   return state;
        }
        public int hash()
        {   return hash;
        }

        static EntryReference of(ConfigEntry<?> entry)
        {   return new EntryReference(entry.data().sourceId(), entry.data().source(), entry.state(), entry.hash(RegistryHelper.getDynamicRegistries()));
        }

        <T extends ConfigData> ConfigEntry<T> find(RegistryHolder<T> registry)
        {   return registry.entries().stream().filter(entry -> this.equals(of(entry))).findFirst()
                           .orElseThrow(() -> new IllegalStateException("This entry was changed by someone else"));
        }

        void write(PacketBuffer buffer)
        {
            buffer.writeUtf(id);
            buffer.writeEnum(source);
            buffer.writeEnum(state);
            buffer.writeInt(hash);
        }

        static EntryReference read(PacketBuffer buffer)
        {   return new EntryReference(buffer.readUtf(32767), buffer.readEnum(Source.class), buffer.readEnum(State.class), buffer.readInt());
        }

        @Override
        public boolean equals(Object other)
        {
            if (this == other) return true;
            if (!(other instanceof EntryReference)) return false;
            EntryReference that = (EntryReference) other;
            return Objects.equals(id, that.id) && Objects.equals(source, that.source) && Objects.equals(state, that.state) && hash == that.hash;
        }

        @Override
        public int hashCode()
        {   return Objects.hash(id, source, state, hash);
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
