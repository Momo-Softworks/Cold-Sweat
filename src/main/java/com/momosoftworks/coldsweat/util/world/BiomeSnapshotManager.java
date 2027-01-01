package com.momosoftworks.coldsweat.util.world;

import com.google.common.hash.Hashing;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.core.network.ColdSweatPacketHandler;
import com.momosoftworks.coldsweat.core.network.message.SyncBiomeSnapshotMessage;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.server.ServerWorld;
import net.minecraft.world.storage.FolderName;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.server.FMLServerStartedEvent;
import net.minecraftforge.fml.event.server.FMLServerStoppingEvent;
import net.minecraftforge.fml.network.PacketDistributor;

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

@Mod.EventBusSubscriber
public class BiomeSnapshotManager
{
    // Increase this to replace saved snapshots when the way they are made changes
    private static final int VERSION = 11;

    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(MathHelper.clamp(Runtime.getRuntime().availableProcessors() / 4, 1, 4), task ->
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
    private final Map<RegistryKey<Biome>, CompletableFuture<Optional<BiomeSnapshot>>> snapshots = new HashMap<>();
    private final Deque<RegistryKey<Biome>> queue = new ArrayDeque<>();
    // Shown for biomes that can't be found
    @Nullable
    private BiomeSnapshot missing;
    private final Map<ServerPlayerEntity, Set<RegistryKey<Biome>>> requests = new WeakHashMap<>();

    private BiomeSnapshotManager(MinecraftServer server)
    {
        this.server = server;
        this.folder = server.getWorldPath(FolderName.ROOT).resolve("data").resolve(ColdSweat.MOD_ID).resolve("biome_snapshots");
        String mods = ModList.get().getMods().stream().map(mod -> mod.getModId() + mod.getVersion()).sorted().collect(Collectors.joining(","));
        this.source = Hashing.sha256().hashString(VERSION + mods + server.getPackRepository().getSelectedIds() + server.getWorldData().worldGenSettings().seed(), StandardCharsets.UTF_8).toString();
        try (InputStream stream = server.getDataPackRegistries().getResourceManager().getResource(new ResourceLocation(ColdSweat.MOD_ID, "structures/missing_biome.nbt")).getInputStream())
        {   this.missing = BiomeSnapshot.fromStructure(CompressedStreamTools.readCompressed(stream));
        }
        catch (Exception e)
        {   ColdSweat.LOGGER.error("Couldn't load the icon for missing biomes", e);
        }
        for (ServerWorld level : server.getAllLevels())
        {
            Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registry.BIOME_REGISTRY);
            for (Biome biome : level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes())
            {
                // Otherwise, this happens when a chunk is generated, which isn't safe to do on several threads
                biome.getGenerationSettings().getSurfaceBuilder().get().initNoise(level.getSeed());
                biomes.getResourceKey(biome).ifPresent(key ->
                {   if (snapshots.putIfAbsent(key, new CompletableFuture<>()) == null) queue.add(key);
                });
            }
        }
        snapshots.keySet().forEach(key -> EXECUTOR.execute(this::buildNext));
    }

    @SubscribeEvent
    public static void onServerStarted(FMLServerStartedEvent event)
    {   INSTANCE = new BiomeSnapshotManager(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopping(FMLServerStoppingEvent event)
    {   INSTANCE = null;
    }

    /**
     * Sends the biome's snapshot to the player once it is ready
     */
    public static void request(ServerPlayerEntity player, RegistryKey<Biome> biome)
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
            {   ColdSweatPacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), new SyncBiomeSnapshotMessage(biome, icon, !result.isPresent()));
            }
        }, manager.server);
    }

    private void buildNext()
    {
        RegistryKey<Biome> biome;
        synchronized (queue)
        {   biome = queue.poll();
        }
        if (biome == null || !server.isRunning()) return;

        Optional<BiomeSnapshot> snapshot = Optional.empty();
        try
        {
            File file = folder.resolve(biome.location().getNamespace()).resolve(biome.location().getPath() + ".dat").toFile();
            CompoundNBT saved = this.load(file);
            if (saved != null)
            {   snapshot = saved.contains("Snapshot") ? Optional.of(BiomeSnapshot.deserialize(saved.getCompound("Snapshot"))) : Optional.empty();
            }
            else
            {
                long startTime = System.currentTimeMillis();
                snapshot = BiomeSnapshot.generate(server, biome);
                // The search ends early if the server stops
                if (!server.isRunning()) return;
                ColdSweat.LOGGER.debug("{} {} for its icon in {} ms", snapshot.isPresent() ? "Generated" : "Couldn't find", biome.location(), System.currentTimeMillis() - startTime);
                this.save(file, snapshot);
            }
        }
        catch (Throwable e)
        {   ColdSweat.LOGGER.error("Error creating a snapshot of {}", biome.location(), e);
        }
        snapshots.get(biome).complete(snapshot);
    }

    // Returns null if there is no usable file
    @Nullable
    private CompoundNBT load(File file)
    {
        if (!file.exists()) return null;
        try
        {   CompoundNBT tag = CompressedStreamTools.readCompressed(file);
            return tag.getString("Source").equals(source) ? tag : null;
        }
        catch (Exception e)
        {   ColdSweat.LOGGER.warn("Couldn't read {}, so it will be replaced", file, e);
            return null;
        }
    }

    private void save(File file, Optional<BiomeSnapshot> snapshot)
    {
        CompoundNBT tag = new CompoundNBT();
        tag.putString("Source", source);
        snapshot.ifPresent(value -> tag.put("Snapshot", value.serialize()));
        try
        {
            Files.createDirectories(file.getParentFile().toPath());
            // Avoids leaving an incomplete file if the game closes
            File temp = new File(file.getPath() + ".tmp");
            CompressedStreamTools.writeCompressed(tag, temp);
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        catch (IOException e)
        {   ColdSweat.LOGGER.warn("Couldn't save {}", file, e);
        }
    }
}
