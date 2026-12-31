package com.momosoftworks.coldsweat.util.world;

import com.google.common.hash.Hashing;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.core.network.message.SyncBiomeSnapshotMessage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

@EventBusSubscriber
public class BiomeSnapshotManager
{
    // Increase this to replace saved snapshots when the way they are made changes
    private static final int VERSION = 11;

    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(Mth.clamp(Runtime.getRuntime().availableProcessors() / 4, 1, 4), task ->
    {   Thread thread = new Thread(task, "Cold Sweat Biome Snapshots");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });

    private static BiomeSnapshotManager INSTANCE;

    private final MinecraftServer server;
    private final Path folder;
    // Changes if the server's mods, data packs, or seed change
    private final String source;
    private final Map<ResourceKey<Biome>, CompletableFuture<Optional<BiomeSnapshot>>> snapshots = new HashMap<>();
    private final Deque<ResourceKey<Biome>> queue = new ArrayDeque<>();
    // Shown for biomes that can't be found
    @Nullable
    private BiomeSnapshot missing;
    private final Map<ServerPlayer, Set<ResourceKey<Biome>>> requests = new WeakHashMap<>();

    private BiomeSnapshotManager(MinecraftServer server)
    {
        this.server = server;
        this.folder = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(ColdSweat.MOD_ID).resolve("biome_snapshots");
        String mods = ModList.get().getMods().stream().map(mod -> mod.getModId() + mod.getVersion()).sorted().collect(Collectors.joining(","));
        this.source = Hashing.sha256().hashString(VERSION + mods + server.getPackRepository().getSelectedIds() + server.getWorldGenSettings().options().seed(), StandardCharsets.UTF_8).toString();
        try (InputStream stream = server.getResourceManager().open(Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "structure/missing_biome.nbt")))
        {   this.missing = BiomeSnapshot.fromStructure(NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap()));
        }
        catch (Exception e)
        {   ColdSweat.LOGGER.error("Couldn't load the icon for missing biomes", e);
        }
        for (ServerLevel level : server.getAllLevels())
        {   level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes().forEach(biome -> biome.unwrapKey().ifPresent(key ->
            {   if (snapshots.putIfAbsent(key, new CompletableFuture<>()) == null) queue.add(key);
            }));
        }
        snapshots.keySet().forEach(key -> EXECUTOR.execute(this::buildNext));
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event)
    {   INSTANCE = new BiomeSnapshotManager(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event)
    {   INSTANCE = null;
    }

    /**
     * Sends the biome's snapshot to the player once it is ready
     */
    public static void request(ServerPlayer player, ResourceKey<Biome> biome)
    {
        BiomeSnapshotManager manager = INSTANCE;
        if (manager == null || !manager.requests.computeIfAbsent(player, key -> new HashSet<>()).add(biome)) return;
        // Some biomes don't generate in this world
        CompletableFuture<Optional<BiomeSnapshot>> snapshot = manager.snapshots.getOrDefault(biome, CompletableFuture.completedFuture(Optional.empty()));
        // Build snapshots that players are waiting for first
        synchronized (manager.queue)
        {   if (manager.queue.remove(biome)) manager.queue.addFirst(biome);
        }
        snapshot.thenAcceptAsync(result ->
        {
            BiomeSnapshot icon = result.orElse(manager.missing);
            if (icon != null && !player.hasDisconnected())
            {   PacketDistributor.sendToPlayer(player, new SyncBiomeSnapshotMessage(biome, icon, result.isEmpty()));
            }
        }, manager.server);
    }

    private void buildNext()
    {
        ResourceKey<Biome> biome;
        synchronized (queue)
        {   biome = queue.poll();
        }
        if (biome == null || !server.isRunning()) return;

        Optional<BiomeSnapshot> snapshot = Optional.empty();
        try
        {
            File file = folder.resolve(biome.identifier().getNamespace()).resolve(biome.identifier().getPath() + ".dat").toFile();
            CompoundTag saved = this.load(file);
            if (saved != null)
            {   snapshot = saved.contains("Snapshot") ? Optional.of(BiomeSnapshot.deserialize(saved.getCompoundOrEmpty("Snapshot"))) : Optional.empty();
            }
            else
            {
                long startTime = System.currentTimeMillis();
                snapshot = BiomeSnapshot.generate(server, biome);
                // The search ends early if the server stops
                if (!server.isRunning()) return;
                ColdSweat.LOGGER.debug("{} {} for its icon in {} ms", snapshot.isPresent() ? "Generated" : "Couldn't find", biome.identifier(), System.currentTimeMillis() - startTime);
                this.save(file, snapshot);
            }
        }
        catch (Throwable e)
        {   ColdSweat.LOGGER.error("Error creating a snapshot of {}", biome.identifier(), e);
        }
        snapshots.get(biome).complete(snapshot);
    }

    // Returns null if there is no usable file
    @Nullable
    private CompoundTag load(File file)
    {
        if (!file.exists()) return null;
        try
        {   CompoundTag tag = NbtIo.readCompressed(file.toPath(), NbtAccounter.unlimitedHeap());
            return tag.getStringOr("Source", "").equals(source) ? tag : null;
        }
        catch (Exception e)
        {   ColdSweat.LOGGER.warn("Couldn't read {}, so it will be replaced", file, e);
            return null;
        }
    }

    private void save(File file, Optional<BiomeSnapshot> snapshot)
    {
        CompoundTag tag = new CompoundTag();
        tag.putString("Source", source);
        snapshot.ifPresent(value -> tag.put("Snapshot", value.serialize()));
        try
        {
            Files.createDirectories(file.getParentFile().toPath());
            // Avoids leaving an incomplete file if the game closes
            File temp = new File(file.getPath() + ".tmp");
            NbtIo.writeCompressed(tag, temp.toPath());
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        catch (IOException e)
        {   ColdSweat.LOGGER.warn("Couldn't save {}", file, e);
        }
    }
}
