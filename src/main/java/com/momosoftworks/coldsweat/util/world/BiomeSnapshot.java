package com.momosoftworks.coldsweat.util.world;

import com.mojang.serialization.JsonOps;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.util.registries.ModBlocks;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.HugeMushroomBlock;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.INBT;
import net.minecraft.nbt.ListNBT;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.network.PacketBuffer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Direction;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.Rotation;
import net.minecraft.util.SharedSeedRandom;
import net.minecraft.util.Util;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.palette.UpgradeData;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.EmptyBlockReader;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.provider.BiomeProvider;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.IChunk;
import net.minecraft.world.gen.ChunkGenerator;
import net.minecraft.world.gen.GenerationStage;
import net.minecraft.world.gen.Heightmap;
import net.minecraft.world.gen.WorldGenRegion;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.DecoratedFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.structure.StructureManager;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;
import java.util.stream.IntStream;


/**
 * A small piece of a biome, which is generated without affecting the world
 */
public class BiomeSnapshot
{
    public static final int SIZE = 8;
    // How far leaves can extend past the edges
    public static final int OVERHANG = 4;

    private static final int SEARCH_RADIUS = 100;
    // In chunks
    private static final int SEARCH_STEP = 4;
    // The best of these is used
    private static final int MAX_SNAPSHOTS = 4;
    // Chunks can be unusable if they have no caves, or don't have anything unique to the biome
    private static final int MAX_CHUNKS = 30;
    // After this many milliseconds, the best snapshot so far is used
    private static final int MAX_GENERATION_TIME = 5000;
    // Features can read blocks this many chunks away, like in normal generation
    private static final int REGION_RADIUS = 8;

    private static final int FULL_SIZE = SIZE + OVERHANG * 2;
    // Features in this many biomes or fewer are considered unique
    private static final int MAX_FEATURE_BIOMES = 5;
    // Unique features are as important as trees, and features that are shared by more biomes are less important
    private static final int MAX_FEATURE_SCORE = 40;
    private static final int MIN_FEATURE_SCORE = 10;
    // How many biomes have each feature
    private static final Map<ServerWorld, FeatureCounts> FEATURE_BIOMES = Collections.synchronizedMap(new WeakHashMap<>());
    // The number of unique blocks that a cave should have
    private static final int MIN_UNIQUE_BLOCKS = 24;
    // The number of glowing blocks, like fire, that the ground should have in dimensions with a roof
    private static final int MIN_LIGHTS = 2;
    private static final int MAX_LIGHTS = 5;
    // Biomes with less water than this are considered dry, and the opposite for oceans
    private static final float MIN_WATER = 0.2f;
    // Rare biomes are considered dry, because a single lake could cover most of the chunks that were found
    private static final int MIN_WATER_CHUNKS = 15;
    // How far the amount of water can be from what is usual
    private static final float WATER_VARIATION = 0.25f;
    // Steeper slopes don't fit in the snapshot
    private static final int MAX_SLOPE = 10;

    private static final int CHUNK_SIZE = 16;
    private static final int TREE_AREA = CHUNK_SIZE + OVERHANG * 2;
    // Features that don't represent the biome, replace the ground, or are too tall to fit
    private static final Set<Feature<?>> EXCLUDED_FEATURES = new HashSet<>(Arrays.asList(Feature.LAKE, Feature.MONSTER_ROOM, Feature.FOSSIL, Feature.BASALT_PILLAR));
    private static final Set<Heightmap.Type> HEIGHTMAPS = EnumSet.of(Heightmap.Type.MOTION_BLOCKING, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, Heightmap.Type.OCEAN_FLOOR, Heightmap.Type.WORLD_SURFACE);
    private static final Object FEATURE_LOCK = new Object();
    // The biomes that have been found at each step of the search, which are the same for every search in a level
    private static final Map<ServerWorld, Biome[]> SEARCHED_BIOMES = Collections.synchronizedMap(new WeakHashMap<>());
    // The number of blocks that the ground and ceilings fade over
    private static final float FADE_DEPTH = 2.5f;
    // The number of blocks below the ground
    private static final int EDGE_DEPTH = 2;
    private static final int MAX_SURFACE_HEIGHT = 22;
    // How much the ground can vary when looking for open space
    private static final int GROUND_UNEVENNESS = 3;
    private static final int MIN_CAVE_HEIGHT = 3;
    private static final int MAX_CAVE_HEIGHT = 12;
    // Taller caves are shortened to this height
    private static final int SHOWN_CAVE_HEIGHT = 5;
    private static final int CEILING_DEPTH = 3;
    // How much the floor and ceiling can vary
    private static final int CAVE_UNEVENNESS = 5;
    private static final int MIN_CAVE_COLUMNS = 24;

    private final BlockState[] blocks;
    // The highest solid block of the ground in each column
    private final int[] ground;
    private final int height;
    private final boolean hasCeiling;
    // How much there is to see
    private final int score;
    // Whether this has enough of the things that are unique to its biome
    private boolean isRepresentative = true;

    private BiomeSnapshot(IChunk chunk, int left, IntUnaryOperator getY, int front, int height, int[] ground, boolean hasCeiling, int score)
    {
        this(new BlockState[FULL_SIZE * FULL_SIZE * height], ground, height, hasCeiling, score);
        Arrays.fill(blocks, Blocks.AIR.defaultBlockState());
        for (int y = 0; y < height; y++)
        for (int z = 0; z < SIZE; z++)
        for (int x = 0; x < SIZE; x++)
        {   blocks[index(x, y, z)] = getBlock(chunk, left + x, getY.applyAsInt(y), front + z);
        }
    }

    private BiomeSnapshot(BlockState[] blocks, int[] ground, int height, boolean hasCeiling, int score)
    {
        this.blocks = blocks;
        this.ground = ground;
        this.height = height;
        this.hasCeiling = hasCeiling;
        this.score = score;
    }

    private static int index(int x, int y, int z)
    {   return (y * FULL_SIZE + z + OVERHANG) * FULL_SIZE + x + OVERHANG;
    }

    // Adds each unique block to the palette, and returns the index of every block in it
    private int[] fillPalette(List<BlockState> palette)
    {
        Map<BlockState, Integer> indices = new HashMap<>();
        return Arrays.stream(blocks).mapToInt(state -> indices.computeIfAbsent(state, key ->
        {   palette.add(key);
            return palette.size() - 1;
        })).toArray();
    }

    public CompoundNBT serialize()
    {
        List<BlockState> palette = new ArrayList<>();
        CompoundNBT tag = new CompoundNBT();
        tag.putIntArray("Blocks", this.fillPalette(palette));
        ListNBT paletteTag = new ListNBT();
        palette.forEach(state -> paletteTag.add(NBTUtil.writeBlockState(state)));
        tag.put("Palette", paletteTag);
        tag.putIntArray("Ground", ground);
        tag.putInt("Height", height);
        tag.putBoolean("HasCeiling", hasCeiling);
        return tag;
    }

    public static BiomeSnapshot deserialize(CompoundNBT tag)
    {
        BlockState[] palette = tag.getList("Palette", Constants.NBT.TAG_COMPOUND).stream()
                               .map(state -> NBTUtil.readBlockState((CompoundNBT) state)).toArray(BlockState[]::new);
        BlockState[] blocks = Arrays.stream(tag.getIntArray("Blocks")).mapToObj(index -> palette[index]).toArray(BlockState[]::new);
        return new BiomeSnapshot(blocks, tag.getIntArray("Ground"), tag.getInt("Height"), tag.getBoolean("HasCeiling"), 0);
    }

    public void write(PacketBuffer buffer)
    {
        List<BlockState> palette = new ArrayList<>();
        int[] indices = this.fillPalette(palette);
        buffer.writeVarIntArray(palette.stream().mapToInt(Block::getId).toArray());
        buffer.writeVarIntArray(indices);
        buffer.writeVarIntArray(ground);
        buffer.writeVarInt(height);
        buffer.writeBoolean(hasCeiling);
    }

    public static BiomeSnapshot read(PacketBuffer buffer)
    {
        BlockState[] palette = Arrays.stream(buffer.readVarIntArray()).mapToObj(Block::stateById).toArray(BlockState[]::new);
        BlockState[] blocks = Arrays.stream(buffer.readVarIntArray()).mapToObj(index -> palette[index]).toArray(BlockState[]::new);
        return new BiomeSnapshot(blocks, buffer.readVarIntArray(), buffer.readVarInt(), buffer.readBoolean(), 0);
    }

    /**
     * Creates a snapshot from a structure file. The structure's front corner is on the +X and +Z side, and it is centered on the ground
     */
    public static BiomeSnapshot fromStructure(CompoundNBT tag)
    {
        ListNBT size = tag.getList("size", Constants.NBT.TAG_INT);
        int offsetX = (SIZE - size.getInt(0)) / 2, offsetZ = (SIZE - size.getInt(2)) / 2;
        int height = size.getInt(1);
        BlockState[] blocks = new BlockState[FULL_SIZE * FULL_SIZE * height];
        Arrays.fill(blocks, Blocks.AIR.defaultBlockState());
        ListNBT palette = tag.getList("palette", Constants.NBT.TAG_COMPOUND);
        for (INBT element : tag.getList("blocks", Constants.NBT.TAG_COMPOUND))
        {
            CompoundNBT block = (CompoundNBT) element;
            ListNBT pos = block.getList("pos", Constants.NBT.TAG_INT);
            blocks[index(pos.getInt(0) + offsetX, pos.getInt(1), pos.getInt(2) + offsetZ)]
                    = NBTUtil.readBlockState(palette.getCompound(block.getInt("state")));
        }
        int[] ground = new int[SIZE * SIZE];
        for (int i = 0; i < ground.length; i++)
        {   while (ground[i] < height - 1 && blocks[index(i % SIZE, ground[i] + 1, i / SIZE)].isSolidRender(EmptyBlockReader.INSTANCE, BlockPos.ZERO)) ground[i]++;
        }
        // Turn the front corner toward the viewer, who is on the +X and -Z side
        return new BiomeSnapshot(blocks, ground, height, false, 0).turn().turn().turn();
    }

    // Turns the snapshot clockwise by 90 degrees
    private BiomeSnapshot turn()
    {
        BiomeSnapshot turned = new BiomeSnapshot(new BlockState[blocks.length], new int[ground.length], height, hasCeiling, score);
        for (int y = 0; y < height; y++)
        for (int z = -OVERHANG; z < SIZE + OVERHANG; z++)
        for (int x = -OVERHANG; x < SIZE + OVERHANG; x++)
        {   turned.blocks[index(SIZE - 1 - z, y, x)] = blocks[index(x, y, z)].rotate(Rotation.CLOCKWISE_90);
        }
        for (int z = 0; z < SIZE; z++)
        for (int x = 0; x < SIZE; x++)
        {   turned.ground[x * SIZE + SIZE - 1 - z] = ground[z * SIZE + x];
        }
        return turned;
    }

    public int height()
    {   return height;
    }

    /**
     * @return Whether this is the inside of a cave
     */
    public boolean hasCeiling()
    {   return hasCeiling;
    }

    /**
     * @return The height where the ceiling is completely solid, or the top if there is no ceiling
     */
    public int ceilingStart()
    {   return hasCeiling ? height - CEILING_DEPTH : height;
    }

    /**
     * @return Air if the position is outside the snapshot
     */
    public BlockState getBlock(int x, int y, int z)
    {
        return x < -OVERHANG || y < 0 || z < -OVERHANG || x >= SIZE + OVERHANG || y >= height || z >= SIZE + OVERHANG
             ? Blocks.AIR.defaultBlockState()
             : blocks[index(x, y, z)];
    }

    /**
     * @param y The height within the block's column, which can be between blocks
     * @return The opacity of blocks at this height, which fade out below the ground and toward the top of ceilings
     */
    public float getOpacity(int x, double y, int z)
    {
        if (x < 0 || z < 0 || x >= SIZE || z >= SIZE) return 1;
        // Sides that are exposed by lower ground next to them stay visible
        int lowest = ground[z * SIZE + x];
        for (Direction direction : Direction.Plane.HORIZONTAL)
        {
            int nextX = x + direction.getStepX(), nextZ = z + direction.getStepZ();
            if (nextX >= 0 && nextZ >= 0 && nextX < SIZE && nextZ < SIZE)
            {   lowest = Math.min(lowest, ground[nextZ * SIZE + nextX]);
            }
        }
        double opacity = 1 - (lowest + 1 - y) / FADE_DEPTH;
        if (hasCeiling)
        {   opacity = Math.min(opacity, (height - y) / FADE_DEPTH);
        }
        return (float) MathHelper.clamp(opacity, 0, 1);
    }

    /**
     * Finds the biome in the server's world, and generates a chunk of it. This is slow, so it shouldn't be called on the server or render thread.
     * @return Empty if the biome wasn't found, or if there is nothing to show
     */
    public static Optional<BiomeSnapshot> generate(MinecraftServer server, RegistryKey<Biome> biomeKey)
    {
        for (ServerWorld level : server.getAllLevels())
        {
            BiomeProvider source = level.getChunkSource().getGenerator().getBiomeSource();
            Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registry.BIOME_REGISTRY);
            Optional<Biome> biome = source.possibleBiomes().stream().filter(other -> biomes.getResourceKey(other).filter(biomeKey::equals).isPresent()).findFirst();
            if (biome.isPresent())
            {
                boolean hasRoof = level.dimensionType().hasCeiling();
                BiomeSnapshot snapshot = search(level, source, biome.get(), false);
                // Other mods can add cave biomes
                if (snapshot == null && !hasRoof)
                {   snapshot = search(level, source, biome.get(), true);
                }
                return Optional.ofNullable(snapshot);
            }
        }
        return Optional.empty();
    }

    @Nullable
    private static BiomeSnapshot search(ServerWorld level, BiomeProvider source, Biome biome, boolean isCave)
    {
        int seaLevel = level.getChunkSource().getGenerator().getSeaLevel();
        // Cave biomes can be anywhere underground. For other biomes, the highest point is never in a cave biome
        int minY = isCave ? 16 : level.getMaxBuildHeight() - 1;
        int maxY = Math.max(minY, seaLevel);
        // The first layer is for the surface, and the rest are underground
        int layers = Math.max(0, seaLevel) / 16 + 2;
        int width = SEARCH_RADIUS * 2 + 1;
        Biome[] searched = SEARCHED_BIOMES.computeIfAbsent(level, key -> new Biome[width * width * layers]);

        List<ChunkPos> fullChunks = new ArrayList<>();
        // Only used if no chunk is filled by the biome, or if it is a river
        List<ChunkPos> partialChunks = new ArrayList<>();
        // How many places around each chunk are in the same biome
        Map<ChunkPos, Integer> surroundings = new HashMap<>();
        for (BlockPos step : BlockPos.spiralAround(BlockPos.ZERO, SEARCH_RADIUS, Direction.EAST, Direction.SOUTH))
        {
            if (!level.getServer().isRunning() || fullChunks.size() >= MAX_CHUNKS) break;
            ChunkPos pos = new ChunkPos(step.getX() * SEARCH_STEP, step.getZ() * SEARCH_STEP);
            int x = pos.getMinBlockX() + CHUNK_SIZE / 2, z = pos.getMinBlockZ() + CHUNK_SIZE / 2;
            boolean isPartial = false, isFull = false;
            for (int y = minY, layer = isCave ? 1 : 0; y <= maxY && !isFull; y += 16, layer++)
            {
                int index = ((step.getZ() + SEARCH_RADIUS) * width + step.getX() + SEARCH_RADIUS) * layers + layer;
                // Other threads can set this too, but always to the same biome
                if (searched[index] == null)
                {   searched[index] = source.getNoiseBiome(x >> 2, y >> 2, z >> 2);
                }
                if (searched[index] != biome) continue;
                isPartial = true;
                isFull = fillsCorners(source, biome, pos, y);
                if (!isFull) continue;

                int count = 0;
                for (Direction direction : Direction.values())
                {   if (isBiome(source, biome, x + direction.getStepX() * 24, y + direction.getStepY() * 12, z + direction.getStepZ() * 24)) count++;
                }
                surroundings.put(pos, count);
            }
            if (isFull) fullChunks.add(pos);
            else if (isPartial && partialChunks.size() < MAX_CHUNKS) partialChunks.add(pos);
        }
        List<ChunkPos> chunks = new ArrayList<>(fullChunks.isEmpty() ? partialChunks.subList(0, Math.min(partialChunks.size(), MAX_SNAPSHOTS)) : fullChunks);

        // Find how steep this biome usually is, and how much of it is water
        Map<ChunkPos, Terrain> terrain = new HashMap<>();
        if (!isCave && !level.dimensionType().hasCeiling())
        {   chunks.forEach(pos -> Optional.ofNullable(getTerrain(level, pos)).ifPresent(value -> terrain.put(pos, value)));
        }
        int[] slopes = terrain.values().stream().mapToInt(Terrain::slope).sorted().toArray();
        float water = (float) terrain.values().stream().mapToDouble(Terrain::water).average().orElse(0);
        // Biomes that are partly water should show both water and land
        float usualWater = water <= MIN_WATER || terrain.size() < MIN_WATER_CHUNKS ? 0 : water >= 1 - MIN_WATER ? 1 : MathHelper.clamp(water, 0.35f, 0.65f);
        if (biome.getBiomeCategory() == Biome.Category.OCEAN) usualWater = 1;
        // The banks of rivers are at the edges of the biome
        else if (biome.getBiomeCategory() == Biome.Category.RIVER)
        {
            usualWater = 0.5f;
            partialChunks.stream().filter(pos -> !chunks.contains(pos)).forEach(pos -> Optional.ofNullable(getTerrain(level, pos)).ifPresent(value ->
            {   terrain.put(pos, value);
                chunks.add(pos);
            }));
        }
        Terrain usual = new Terrain(slopes.length == 0 ? 0 : slopes[slopes.length / 2], usualWater);

        // Use the most typical chunks, and avoid the edges of the biome
        chunks.sort(Comparator.<ChunkPos>comparingDouble(pos -> usual.getDifference(terrain.getOrDefault(pos, usual)))
                              .thenComparingInt(pos -> -surroundings.getOrDefault(pos, 0)));
        List<BiomeSnapshot> snapshots = new ArrayList<>();
        int generated = 0, representative = 0;
        long startTime = Util.getMillis();
        for (ChunkPos pos : chunks)
        {
            if (!level.getServer().isRunning() || representative >= MAX_SNAPSHOTS) break;
            // Slow servers still get a few snapshots to choose from
            if (snapshots.size() >= MAX_SNAPSHOTS && Util.getMillis() - startTime > MAX_GENERATION_TIME) break;
            generated++;
            BiomeSnapshot snapshot = generateChunk(level, pos, isCave, biome, usual);
            if (snapshot == null) continue;
            snapshots.add(snapshot);
            if (snapshot.isRepresentative) representative++;
        }
        ColdSweat.LOGGER.debug("Found {} full and {} partial chunks of {} ({}, slope {}, water {} -> {}). Generated {}, and {} of {} snapshots are representative", fullChunks.size(), partialChunks.size(),
                               level.registryAccess().registryOrThrow(Registry.BIOME_REGISTRY).getKey(biome), isCave ? "cave" : "surface", usual.slope(), water, usualWater, generated, representative, snapshots.size());
        return snapshots.stream()
               .max(Comparator.<BiomeSnapshot>comparingInt(snapshot -> snapshot.isRepresentative ? 1 : 0).thenComparingInt(snapshot -> snapshot.score))
               .orElse(null);
    }

    /**
     * @param slope The difference in height between the highest and lowest points
     * @param water How much of the surface is water, from 0 to 1
     */
    private static class Terrain
    {
        private final int slope;
        private final float water;

        Terrain(int slope, float water)
        {   this.slope = slope;
            this.water = water;
        }

        public int slope()
        {   return slope;
        }
        public float water()
        {   return water;
        }

        // One block of slope matters as much as 1/8 of the surface being water
        float getDifference(Terrain other)
        {   return Math.abs(slope - other.slope) + Math.abs(water - other.water) * 8;
        }
    }

    // Measures the middle of the chunk without generating it. Returns null if there is no ground
    @Nullable
    private static Terrain getTerrain(ServerWorld level, ChunkPos pos)
    {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        int lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE, water = 0;
        // Check each corner
        for (int i = 0; i < 4; i++)
        {
            int x = pos.getMinBlockX() + CHUNK_SIZE / 2 + (i % 2 == 0 ? -SIZE / 2 : SIZE / 2 - 1);
            int z = pos.getMinBlockZ() + CHUNK_SIZE / 2 + (i < 2 ? -SIZE / 2 : SIZE / 2 - 1);
            int y = generator.getBaseHeight(x, z, Heightmap.Type.WORLD_SURFACE_WG);
            if (y <= 0) return null;
            // Checking the height again is slow, and water is almost never above sea level
            if (y <= generator.getSeaLevel() && generator.getBaseHeight(x, z, Heightmap.Type.OCEAN_FLOOR_WG) < y) water++;
            lowest = Math.min(lowest, y);
            highest = Math.max(highest, y);
        }
        return new Terrain(Math.min(highest - lowest, MAX_SLOPE), water / 4f);
    }

    private static boolean isBiome(BiomeProvider source, Biome biome, int x, int y, int z)
    {   return source.getNoiseBiome(x >> 2, y >> 2, z >> 2) == biome;
    }

    private static boolean fillsCorners(BiomeProvider source, Biome biome, ChunkPos pos, int y)
    {
        return isBiome(source, biome, pos.getMinBlockX(), y, pos.getMinBlockZ())
            && isBiome(source, biome, pos.getMaxBlockX(), y, pos.getMinBlockZ())
            && isBiome(source, biome, pos.getMinBlockX(), y, pos.getMaxBlockZ())
            && isBiome(source, biome, pos.getMaxBlockX(), y, pos.getMaxBlockZ());
    }

    @Nullable
    private static BiomeSnapshot generateChunk(ServerWorld level, ChunkPos center, boolean isCave, Biome biome, Terrain usual)
    {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registry.BIOME_REGISTRY);

        List<IChunk> chunks = new ArrayList<>();
        // Decorating a chunk requires the terrain of its neighbors
        List<ChunkPrimer> terrain = new ArrayList<>();
        for (int z = -REGION_RADIUS; z <= REGION_RADIUS; z++)
        for (int x = -REGION_RADIUS; x <= REGION_RADIUS; x++)
        {
            ChunkPrimer chunk = new ChunkPrimer(new ChunkPos(center.x + x, center.z + z), UpgradeData.EMPTY);
            chunk.setStatus(ChunkStatus.STRUCTURE_REFERENCES);
            chunks.add(chunk);
            if (Math.abs(x) <= 1 && Math.abs(z) <= 1) terrain.add(chunk);
        }
        IChunk chunk = chunks.get(chunks.size() / 2);
        IsolatedRegion region = new IsolatedRegion(level, chunks);
        StructureManager structures = level.structureFeatureManager().forWorldGenRegion(region);

        terrain.forEach(access -> generator.createBiomes(biomes, access));
        setStatus(terrain, ChunkStatus.BIOMES);
        terrain.forEach(access -> generator.fillFromNoise(region, structures, access));
        setStatus(terrain, ChunkStatus.NOISE);
        terrain.forEach(access -> generator.buildSurfaceAndBedrock(region, access));
        // Surface biomes look better without ravines
        if (isCave)
        {   generator.applyCarvers(level.getSeed(), level.getBiomeManager(), chunk, GenerationStage.Carving.AIR);
        }
        setStatus(terrain, ChunkStatus.CARVERS);
        terrain.forEach(access -> Heightmap.primeHeightmaps(access, HEIGHTMAPS));
        int[] ground = new int[CHUNK_SIZE * CHUNK_SIZE];
        for (int i = 0; i < ground.length; i++)
        {   ground[i] = chunk.getHeight(Heightmap.Type.WORLD_SURFACE_WG, i % CHUNK_SIZE, i / CHUNK_SIZE);
        }
        // The lowest block above the ground in each column, like the ceiling of the Nether
        int[] roofs = new int[ground.length];
        Arrays.fill(roofs, Integer.MAX_VALUE);
        if (level.dimensionType().hasCeiling())
        {   findOpenGround(chunk, ground, roofs);
        }
        // Features from other mods might not expect to be placed by several threads
        synchronized (FEATURE_LOCK)
        {   placeFeatures(region, generator, center, biome);
        }
        if (level.dimensionType().hasCeiling())
        {   removeHangingBlocks(region, chunk, ground, roofs);
        }
        // Some islands are features
        for (int i = 0; i < ground.length; i++)
        {
            if (ground[i] < 0)
            {   ground[i] = chunk.getHeight(Heightmap.Type.WORLD_SURFACE, i % CHUNK_SIZE, i / CHUNK_SIZE);
            }
        }
        return isCave ? cutCave(region, chunk, ground, biome) : cutSurface(region, chunk, ground, roofs, usual);
    }

    // Finds the height with the most ground that has open space above it
    private static void findOpenGround(IChunk chunk, int[] ground, int[] roofs)
    {
        int minY = 0;
        int maxY = Arrays.stream(ground).max().getAsInt();
        // The open space above each solid block
        int[][] spaces = new int[ground.length][maxY - minY + 1];
        int[] totals = new int[maxY - minY + 1];
        for (int i = 0; i < ground.length; i++)
        {
            int space = 0;
            for (int y = maxY; y >= minY; y--)
            {
                BlockState state = getBlock(chunk, i % CHUNK_SIZE, y, i / CHUNK_SIZE);
                if (state.isAir())
                {   space++;
                    continue;
                }
                if (state.getFluidState().isEmpty()) spaces[i][y - minY] = Math.min(space, MAX_SURFACE_HEIGHT);
                space = 0;
            }
            for (int y = 0; y < totals.length; y++)
            {   totals[y] += getMostSpace(spaces[i], y);
            }
        }
        int best = 0;
        for (int y = 0; y < totals.length; y++)
        {   if (totals[y] > totals[best]) best = y;
        }
        for (int i = 0; i < ground.length; i++)
        {
            int x = i % CHUNK_SIZE, z = i / CHUNK_SIZE;
            int space = getMostSpace(spaces[i], best);
            int y = minY + best;
            if (space > 0)
            {   y = minY + Math.max(0, best - GROUND_UNEVENNESS);
                while (spaces[i][y - minY] != space) y++;
            }
            // Walls and holes
            else if (getBlock(chunk, x, y, z).isAir())
            {   while (y > minY && getBlock(chunk, x, y, z).isAir()) y--;
            }
            else
            {   while (y < maxY && !getBlock(chunk, x, y + 1, z).isAir()) y++;
            }
            ground[i] = y;
            int roof = y + 1;
            while (roof <= maxY && getBlock(chunk, x, roof, z).isAir()) roof++;
            roofs[i] = roof;
        }
    }

    private static int getMostSpace(int[] spaces, int y)
    {   return Arrays.stream(spaces, Math.max(0, y - GROUND_UNEVENNESS), Math.min(spaces.length, y + GROUND_UNEVENNESS + 1)).max().getAsInt();
    }

    // Removes features that are attached to the roof, like glowstone and vines
    private static void removeHangingBlocks(WorldGenRegion region, IChunk chunk, int[] ground, int[] roofs)
    {
        Queue<BlockPos> queue = new ArrayDeque<>();
        for (int i = 0; i < roofs.length; i++)
        {
            if (roofs[i] - 1 <= ground[i]) continue;
            BlockPos pos = new BlockPos(chunk.getPos().getMinBlockX() + i % CHUNK_SIZE, roofs[i] - 1, chunk.getPos().getMinBlockZ() + i / CHUNK_SIZE);
            BlockState state = chunk.getBlockState(pos);
            // Trees can be tall enough to touch the roof
            if (!isLog(state) && !state.is(BlockTags.LEAVES) && !(state.getBlock() instanceof HugeMushroomBlock)) queue.add(pos);
        }
        while (!queue.isEmpty())
        {
            BlockPos pos = queue.remove();
            BlockState state = chunk.getBlockState(pos);
            if (state.isAir()) continue;
            region.setBlock(pos, Blocks.AIR.defaultBlockState(), Constants.BlockFlags.BLOCK_UPDATE);
            for (Direction direction : Direction.values())
            {
                BlockPos next = pos.relative(direction);
                int x = next.getX() - chunk.getPos().getMinBlockX(), z = next.getZ() - chunk.getPos().getMinBlockZ();
                if (x < 0 || z < 0 || x >= CHUNK_SIZE || z >= CHUNK_SIZE) continue;
                // Don't remove terrain
                int column = z * CHUNK_SIZE + x;
                if (next.getY() <= ground[column] || next.getY() >= roofs[column]) continue;
                BlockState nextState = chunk.getBlockState(next);
                if (nextState.is(state.getBlock()) || direction == Direction.DOWN && !nextState.getMaterial().blocksMotion() && nextState.getFluidState().isEmpty())
                {   queue.add(next);
                }
            }
        }
    }

    // Only includes features from the given biome, and no structures
    private static void placeFeatures(IsolatedRegion region, ChunkGenerator generator, ChunkPos pos, Biome biome)
    {
        BlockPos origin = new BlockPos(pos.getMinBlockX(), 0, pos.getMinBlockZ());
        SharedSeedRandom random = new SharedSeedRandom();
        long seed = random.setDecorationSeed(region.getSeed(), origin.getX(), origin.getZ());
        FeatureCounts featureBiomes = FEATURE_BIOMES.computeIfAbsent(region.getLevel(), key -> new FeatureCounts(generator.getBiomeSource().possibleBiomes()));
        List<List<Supplier<ConfiguredFeature<?, ?>>>> steps = biome.getGenerationSettings().features();
        for (int step = 0; step < steps.size(); step++)
        {
            int index = 0;
            for (Supplier<ConfiguredFeature<?, ?>> supplier : steps.get(step))
            {
                random.setFeatureSeed(seed, index++, step);
                ConfiguredFeature<?, ?> feature = supplier.get();
                if (feature.getFeatures().anyMatch(configured -> EXCLUDED_FEATURES.contains(configured.feature()))) continue;
                region.feature = new ScoredFeature(Math.min(MAX_FEATURE_SCORE, MAX_FEATURE_SCORE * MAX_FEATURE_BIOMES / featureBiomes.get(feature)));
                region.hasUniqueFeatures |= region.feature.isUnique();
                region.hasUniquePlants |= region.feature.isUnique() && step == GenerationStage.Decoration.VEGETAL_DECORATION.ordinal();
                try
                {   feature.place(region, generator, random, origin);
                }
                // The rest of the biome can still be shown
                catch (Exception e)
                {   ColdSweat.LOGGER.warn("Skipped feature {} in biome icon", region.getLevel().registryAccess().registryOrThrow(Registry.CONFIGURED_FEATURE_REGISTRY).getKey(feature), e);
                }
            }
        }
    }

    private static void setStatus(List<ChunkPrimer> chunks, ChunkStatus status)
    {   chunks.forEach(chunk -> chunk.setStatus(status));
    }

    private static BlockState getBlock(IChunk chunk, int x, int y, int z)
    {   return chunk.getBlockState(new BlockPos(chunk.getPos().getMinBlockX() + x, y, chunk.getPos().getMinBlockZ() + z));
    }

    // The part of the chunk with the most plants and unique features, with the usual slope and water
    @Nullable
    private static BiomeSnapshot cutSurface(IsolatedRegion region, IChunk chunk, int[] ground, int[] roofs, Terrain usual)
    {
        int[] allSolid = Arrays.stream(ground).filter(y -> y >= 0).toArray();
        // There is only void here
        if (allSolid.length == 0) return null;
        int minY = Arrays.stream(allSolid).min().getAsInt() - EDGE_DEPTH;
        // The top of anything solid that covers the ground, like basalt columns
        int[] covers = ground.clone();
        for (int i = 0; i < covers.length; i++)
        {
            if (ground[i] < 0) continue;
            BlockState state;
            while (covers[i] < Math.min(roofs[i], chunk.getMaxBuildHeight()) - 1 && (state = getBlock(chunk, i % CHUNK_SIZE, covers[i] + 1, i / CHUNK_SIZE)).isSolidRender(EmptyBlockReader.INSTANCE, BlockPos.ZERO)
            && !isLog(state) && !state.is(BlockTags.LEAVES) && !(state.getBlock() instanceof HugeMushroomBlock))
            {   covers[i]++;
            }
        }
        int[] trees = findTrees(region, chunk.getPos(), ground, minY, Arrays.stream(covers).max().getAsInt() + MAX_SURFACE_HEIGHT + 1 - minY);

        boolean hasRoof = Arrays.stream(roofs).anyMatch(y -> y != Integer.MAX_VALUE);
        int bestLights = 0;
        boolean bestHasUniqueFeature = false;
        boolean bestHasWater = false;
        BiomeSnapshot best = null;
        for (int front = 0; front <= CHUNK_SIZE - SIZE; front++)
        for (int left = 0; left <= CHUNK_SIZE - SIZE; left++)
        {
            int[] floor = new int[SIZE * SIZE];
            int[] cover = new int[floor.length];
            int roof = Integer.MAX_VALUE;
            for (int i = 0; i < floor.length; i++)
            {   int column = (front + i / SIZE) * CHUNK_SIZE + left + i % SIZE;
                floor[i] = ground[column];
                cover[i] = covers[column];
                roof = Math.min(roof, roofs[column]);
            }
            // Raise the ground if most of it is buried, and leave holes where it isn't
            int[] depths = IntStream.range(0, floor.length).map(i -> cover[i] - floor[i]).filter(depth -> depth > EDGE_DEPTH).sorted().toArray();
            boolean isBuried = depths.length >= floor.length * 3 / 4;
            for (int i = 0; i < floor.length && isBuried; i++)
            {   // A few columns can be much shorter than the rest
                int depth = depths[depths.length / 16];
                floor[i] = cover[i] - floor[i] >= depth ? floor[i] + depth : -1;
            }
            int[] solid = Arrays.stream(floor).filter(y -> y >= 0).toArray();
            if (solid.length == 0) continue;
            int lowest = Arrays.stream(solid).min().getAsInt();
            int highest = Arrays.stream(solid).max().getAsInt();
            int bottom = lowest - EDGE_DEPTH;
            int limit = Math.min(roof, bottom + MAX_SURFACE_HEIGHT);
            if (limit <= lowest) continue;
            float water = 0;
            for (int i = 0; i < floor.length; i++)
            {   BlockState state = getBlock(chunk, left + i % SIZE, floor[i], front + i / SIZE);
                if (state.getFluidState().is(FluidTags.WATER) || state.is(Blocks.ICE)) water++;
            }
            water /= floor.length;
            // Avoid unusual terrain, low roofs, and void
            int score = Math.round(-usual.getDifference(new Terrain(highest - lowest, hasRoof ? usual.water : water)) * SIZE * 2) + (limit - bottom - MAX_SURFACE_HEIGHT) * 4 + solid.length - floor.length;
            // This is more important than any plants or trees
            boolean hasUsualWater = hasRoof || Math.abs(water - usual.water) <= WATER_VARIATION;
            if (!hasUsualWater) score -= 1000;
            // The buried part is visible if there are too many holes to raise the ground
            if (hasRoof && !isBuried && depths.length > floor.length / 4) score -= 1000;
            int lights = 0;
            Set<ScoredFeature> features = new HashSet<>();
            for (int i = 0; i < floor.length; i++)
            {
                int x = left + i % SIZE, z = front + i / SIZE;
                floor[i] = Math.max(floor[i], lowest);
                for (int y = floor[i] + 1; y <= limit; y++)
                {
                    int tree = trees[treeIndex(x, y - minY, z)];
                    BlockState state = getBlock(chunk, x, y, z);
                    if (tree >= 0 && !isInside(tree, left, front) || state.isAir()) continue;
                    if (y < limit)
                    {   score++;
                        // Soul stalks are common enough to keep soul fire from being found
                        if (state.getLightEmission() > 0 && state.getFluidState().isEmpty() && !state.is(ModBlocks.SOUL_STALK)) lights++;
                        features.add(region.getFeature(chunk, x, y, z));
                    }
                    // Avoid trees that are too tall to fit
                    else if (tree >= 0) score -= SIZE;
                }
                floor[i] -= bottom;
            }
            features.remove(null);
            score += features.stream().mapToInt(ScoredFeature::score).sum();
            if (hasRoof) score += Math.min(lights, MAX_LIGHTS) * 10;
            if (best != null && score <= best.score) continue;

            // Include the parts of trees that hang over the edges, but not trees that grow outside of them
            BlockState[] blocks = new BlockState[FULL_SIZE * FULL_SIZE * (limit - bottom)];
            Arrays.fill(blocks, Blocks.AIR.defaultBlockState());
            int height = 1;
            for (int y = 0; y < limit - bottom; y++)
            for (int z = -OVERHANG; z < SIZE + OVERHANG; z++)
            for (int x = -OVERHANG; x < SIZE + OVERHANG; x++)
            {
                int blockY = bottom + y;
                int tree = trees[treeIndex(left + x, blockY - minY, front + z)];
                boolean isEdge = x < 0 || z < 0 || x >= SIZE || z >= SIZE;
                if (tree >= 0 ? !isInside(tree, left, front) : isEdge) continue;
                BlockState state = region.getBlockState(new BlockPos(chunk.getPos().getMinBlockX() + left + x, blockY, chunk.getPos().getMinBlockZ() + front + z));
                if (state.isAir()) continue;
                blocks[index(x, y, z)] = state;
                height = y + 1;
            }
            bestLights = lights;
            bestHasUniqueFeature = features.stream().anyMatch(ScoredFeature::isUnique);
            bestHasWater = hasUsualWater;
            best = new BiomeSnapshot(Arrays.copyOf(blocks, FULL_SIZE * FULL_SIZE * height), floor, height, false, score);
        }

        if (best == null) return null;

        // Turn slopes toward the viewer, who is on the +X and -Z side
        int slopeX = 0, slopeZ = 0;
        for (int i = 0; i < best.ground.length; i++)
        {   slopeX += (i % SIZE * 2 - SIZE + 1) * best.ground[i];
            slopeZ += (i / SIZE * 2 - SIZE + 1) * best.ground[i];
        }
        int[] slopes = {slopeZ - slopeX, slopeX + slopeZ, slopeX - slopeZ, -slopeX - slopeZ};
        int turns = 0;
        for (int i = 1; i < slopes.length; i++)
        {   if (slopes[i] > slopes[turns]) turns = i;
        }
        for (int i = 0; i < turns; i++)
        {   best = best.turn();
        }
        // Fire is rare, because it is spread across the full height of the dimension
        // Unique plants can be uncommon, like cacti. Plants in watery biomes might be underwater
        best.isRepresentative = hasRoof ? bestLights >= MIN_LIGHTS : bestHasWater && (bestHasUniqueFeature || !region.hasUniquePlants || usual.water > 0);
        return best;
    }

    private static int treeIndex(int x, int y, int z)
    {   return (y * TREE_AREA + z + OVERHANG) * TREE_AREA + x + OVERHANG;
    }

    // Whether the trunk of the tree is in this part of the chunk
    private static boolean isInside(int tree, int left, int front)
    {
        int x = tree % TREE_AREA - OVERHANG - left;
        int z = tree / TREE_AREA - OVERHANG - front;
        return x >= 0 && z >= 0 && x < SIZE && z < SIZE;
    }

    /**
     * Finds which tree each block belongs to, in the chunk and slightly past its edges
     * @return The column of the lowest log in the block's tree, or -1 if it isn't part of a tree
     */
    private static int[] findTrees(WorldGenRegion region, ChunkPos chunkPos, int[] ground, int minY, int height)
    {
        int[] trees = new int[TREE_AREA * TREE_AREA * height];
        Arrays.fill(trees, -1);
        BlockState[] states = new BlockState[trees.length];
        // Whether blocks are above the ground
        boolean[] isAbove = new boolean[trees.length];
        for (int i = 0; i < trees.length; i++)
        {
            int x = i % TREE_AREA - OVERHANG, z = i / TREE_AREA % TREE_AREA - OVERHANG, y = minY + i / (TREE_AREA * TREE_AREA);
            states[i] = region.getBlockState(new BlockPos(chunkPos.getMinBlockX() + x, y, chunkPos.getMinBlockZ() + z));
            isAbove[i] = y > ground[MathHelper.clamp(z, 0, CHUNK_SIZE - 1) * CHUNK_SIZE + MathHelper.clamp(x, 0, CHUNK_SIZE - 1)];
        }

        // Group logs that touch, including diagonally. This goes from bottom to top, so groups start at their lowest log
        Queue<Integer> leafQueue = new ArrayDeque<>();
        for (int i = 0; i < trees.length; i++)
        {
            if (trees[i] >= 0 || !isAbove[i] || !isLog(states[i])) continue;
            int tree = i % (TREE_AREA * TREE_AREA);
            Queue<Integer> logQueue = new ArrayDeque<>();
            trees[i] = tree;
            logQueue.add(i);
            while (!logQueue.isEmpty())
            {
                int log = logQueue.remove();
                leafQueue.add(log);
                for (int y = -1; y <= 1; y++)
                for (int z = -1; z <= 1; z++)
                for (int x = -1; x <= 1; x++)
                {
                    int next = getNeighbor(log, x, y, z, height);
                    if (next < 0 || trees[next] >= 0 || !isAbove[next] || !isLog(states[next])) continue;
                    trees[next] = tree;
                    logQueue.add(next);
                }
            }
        }
        // Leaves belong to the closest log. The sides of mushrooms only touch the top diagonally
        while (!leafQueue.isEmpty())
        {
            int block = leafQueue.remove();
            for (int y = -1; y <= 1; y++)
            for (int z = -1; z <= 1; z++)
            for (int x = -1; x <= 1; x++)
            {
                int next = getNeighbor(block, x, y, z, height);
                if (next < 0 || trees[next] >= 0 || !isAbove[next] || !isLeaves(states[next])) continue;
                trees[next] = trees[block];
                leafQueue.add(next);
            }
        }
        // Include things that are attached to trees, like vines and snow. This goes from top to bottom to follow hanging vines
        for (int i = trees.length - 1; i >= 0; i--)
        {
            if (trees[i] >= 0 || !isAbove[i] || states[i].isAir()) continue;
            int below = getNeighbor(i, 0, -1, 0, height);
            // It is on the ground
            if (below < 0 || trees[below] < 0 && !states[below].isAir() && !states[below].is(states[i].getBlock())) continue;
            for (Direction direction : Direction.values())
            {
                int next = getNeighbor(i, direction.getStepX(), direction.getStepY(), direction.getStepZ(), height);
                if (next < 0 || trees[next] < 0) continue;
                trees[i] = trees[next];
                break;
            }
        }
        return trees;
    }

    // Returns -1 if the block is out of bounds
    private static int getNeighbor(int index, int offsetX, int offsetY, int offsetZ, int height)
    {
        int x = index % TREE_AREA + offsetX, z = index / TREE_AREA % TREE_AREA + offsetZ, y = index / (TREE_AREA * TREE_AREA) + offsetY;
        return x < 0 || y < 0 || z < 0 || x >= TREE_AREA || y >= height || z >= TREE_AREA ? -1 : (y * TREE_AREA + z) * TREE_AREA + x;
    }

    private static boolean isLog(BlockState state)
    {   return state.is(BlockTags.LOGS) || state.is(Blocks.MUSHROOM_STEM);
    }

    private static boolean isLeaves(BlockState state)
    {
        return state.is(BlockTags.LEAVES) || state.is(BlockTags.WART_BLOCKS) || state.is(Blocks.SHROOMLIGHT)
            || state.getBlock() instanceof HugeMushroomBlock;
    }

    // The open space with the most floor, ceiling, and plants
    @Nullable
    private static BiomeSnapshot cutCave(IsolatedRegion region, IChunk chunk, int[] ground, Biome biome)
    {
        int minY = EDGE_DEPTH;
        int maxY = Arrays.stream(ground).max().getAsInt() - MAX_CAVE_HEIGHT;
        int bestScore = 0, bestLeft = 0, bestFront = 0, bestFloor = 0;
        for (int y = minY; y < maxY; y++)
        {
            int[] scores = new int[CHUNK_SIZE * CHUNK_SIZE];
            for (int i = 0; i < scores.length; i++)
            {
                if (y + MAX_CAVE_HEIGHT < ground[i])
                {   scores[i] = scoreColumn(region, chunk, i % CHUNK_SIZE, y, i / CHUNK_SIZE, biome);
                }
            }
            if (Arrays.stream(scores).filter(score -> score > 0).count() < MIN_CAVE_COLUMNS) continue;

            for (int front = 0; front <= CHUNK_SIZE - SIZE; front++)
            for (int left = 0; left <= CHUNK_SIZE - SIZE; left++)
            {
                int score = 0, columns = 0;
                for (int i = 0; i < SIZE * SIZE; i++)
                {   int column = scores[(front + i / SIZE) * CHUNK_SIZE + left + i % SIZE];
                    score += column;
                    if (column > 0) columns++;
                }
                if (columns >= MIN_CAVE_COLUMNS && score > bestScore)
                {   bestScore = score;
                    bestLeft = left;
                    bestFront = front;
                    bestFloor = y;
                }
            }
        }
        if (bestScore == 0) return null;

        // Find the floor and ceiling of each column
        int[] floors = new int[SIZE * SIZE];
        int[] ceilings = new int[SIZE * SIZE];
        for (int i = 0; i < floors.length; i++)
        {   floors[i] = getFloor(chunk, bestLeft + i % SIZE, bestFloor, bestFront + i / SIZE);
            ceilings[i] = floors[i] < bestFloor ? floors[i] : getCeiling(chunk, bestLeft + i % SIZE, floors[i], bestFront + i / SIZE);
        }
        int mainFloor = getMedian(floors, bestFloor);
        int mainCeiling = getMedian(ceilings, bestFloor);
        int bottom = bestFloor - EDGE_DEPTH;
        int minFloor = bestFloor;
        int[] floor = Arrays.stream(floors).map(y -> (y < minFloor ? mainFloor : y) - bottom).toArray();
        // Take layers out of the middle, which keeps the plants on the floor and ceiling
        int removed = Math.max(0, mainCeiling - mainFloor - 1 - SHOWN_CAVE_HEIGHT);
        int split = mainFloor + 1 + SHOWN_CAVE_HEIGHT / 3 - bottom;
        IntUnaryOperator getY = y -> bottom + y + (y >= split ? removed : 0);
        int ceiling = mainCeiling - removed - bottom;
        BiomeSnapshot snapshot = new BiomeSnapshot(chunk, bestLeft, getY, bestFront, ceiling + CEILING_DEPTH, floor, true, bestScore);
        int uniqueBlocks = 0;
        for (int i = 0; i < floors.length; i++)
        {
            int x = i % SIZE, z = i / SIZE;
            // Count the unique blocks that can be seen
            for (int y = Math.max(floors[i], bestFloor); y <= mainCeiling; y++)
            {   if (region.isUnique(chunk, bestLeft + x, y, bestFront + z)) uniqueBlocks++;
            }
            // Fill holes in the ceiling with the blocks above them
            for (int y = ceiling; y < snapshot.height; y++)
            {
                snapshot.blocks[index(x, y, z)] = Blocks.STONE.defaultBlockState();
                for (int offset = 0; offset <= MAX_CAVE_HEIGHT; offset++)
                {
                    BlockState state = getBlock(chunk, bestLeft + x, getY.applyAsInt(y) + offset, bestFront + z);
                    if (!state.isSolidRender(EmptyBlockReader.INSTANCE, BlockPos.ZERO)) continue;
                    snapshot.blocks[index(x, y, z)] = state;
                    break;
                }
            }
            // Remove walls that block the view, which is from the +X and -Z side
            if (floors[i] >= bestFloor || SIZE - 1 - x + z >= SIZE) continue;
            for (int y = mainFloor + 1 - bottom; y < ceiling; y++)
            {   snapshot.blocks[index(x, y, z)] = Blocks.AIR.defaultBlockState();
            }
        }
        snapshot.isRepresentative = !region.hasUniqueFeatures || uniqueBlocks >= MIN_UNIQUE_BLOCKS;
        return snapshot;
    }

    private static int getMedian(int[] heights, int min)
    {   int[] sorted = Arrays.stream(heights).filter(y -> y >= min).sorted().toArray();
        return sorted[sorted.length / 2];
    }

    // Returns 0 if the column doesn't have a floor and ceiling that fit
    private static int scoreColumn(IsolatedRegion region, IChunk chunk, int x, int minFloor, int z, Biome biome)
    {
        int floor = getFloor(chunk, x, minFloor, z);
        if (floor < minFloor || chunk.getBiomes().getNoiseBiome((chunk.getPos().getMinBlockX() + x) >> 2, (floor + 1) >> 2, (chunk.getPos().getMinBlockZ() + z) >> 2) != biome) return 0;
        int score = 2;
        int ceiling = getCeiling(chunk, x, floor, z);
        for (int y = floor; y <= ceiling; y++)
        {   BlockState state = getBlock(chunk, x, y, z);
            // Bright plants are the most interesting
            if (y > floor && y < ceiling && !state.isAir()) score += 1 + state.getLightEmission() / 4;
            // Includes blocks that replace the floor and ceiling, like sculk
            if (region.isUnique(chunk, x, y, z)) score += 4;
        }
        return score;
    }

    /**
     * @return A lower height than the minimum if there is no floor with a suitable ceiling
     */
    private static int getFloor(IChunk chunk, int x, int minFloor, int z)
    {
        for (int y = minFloor; y < minFloor + CAVE_UNEVENNESS; y++)
        {
            if (isOpen(getBlock(chunk, x, y, z)) || !isOpen(getBlock(chunk, x, y + 1, z))) continue;
            int space = getCeiling(chunk, x, y, z) - y - 1;
            if (space >= MIN_CAVE_HEIGHT && space <= MAX_CAVE_HEIGHT) return y;
        }
        return minFloor - 1;
    }

    private static int getCeiling(IChunk chunk, int x, int floor, int z)
    {
        int y = floor + 1;
        while (y <= floor + MAX_CAVE_HEIGHT + 1 && isOpen(getBlock(chunk, x, y, z))) y++;
        return y;
    }

    private static boolean isOpen(BlockState state)
    {   return !state.getMaterial().blocksMotion() && state.getFluidState().isEmpty();
    }

    private static class ScoredFeature
    {
        private final int score;

        ScoredFeature(int score)
        {   this.score = score;
        }

        int score()
        {   return score;
        }

        boolean isUnique()
        {   return score == MAX_FEATURE_SCORE;
        }
    }

    /**
     * How many biomes have each feature. Biomes can place the same feature in different ways, like cacti, so only what is placed is compared
     */
    private static class FeatureCounts
    {
        private final Map<ConfiguredFeature<?, ?>, Object> contents = new IdentityHashMap<>();
        private final Map<Object, Integer> counts = new HashMap<>();

        FeatureCounts(Collection<Biome> biomes)
        {
            for (Biome biome : biomes)
            {   biome.getGenerationSettings().features().stream().flatMap(List::stream).map(feature -> this.getContents(feature.get())).distinct()
                     .forEach(feature -> counts.merge(feature, 1, Integer::sum));
            }
        }

        int get(ConfiguredFeature<?, ?> feature)
        {   return counts.getOrDefault(this.getContents(feature), 1);
        }

        // Identical features in different biomes aren't always the same object
        private Object getContents(ConfiguredFeature<?, ?> feature)
        {
            Object known = contents.get(feature);
            if (known != null) return known;
            ConfiguredFeature<?, ?> placed = feature;
            while (placed.config() instanceof DecoratedFeatureConfig)
            {   placed = ((DecoratedFeatureConfig) placed.config()).feature.get();
            }
            Object content = placed;
            try
            {   content = ConfiguredFeature.DIRECT_CODEC.encodeStart(JsonOps.INSTANCE, placed).result().<Object>map(json -> json).orElse(placed);
            }
            // Features from other mods might not support this
            catch (Exception ignored) {}
            contents.put(feature, content);
            return content;
        }
    }

    // Changes to normal regions can affect the world's points of interest
    private static class IsolatedRegion extends WorldGenRegion
    {
        // The feature being placed
        @Nullable
        private ScoredFeature feature;
        private boolean hasUniqueFeatures;
        private boolean hasUniquePlants;
        // The features that placed each block, except for very common ones
        private final Map<BlockPos, ScoredFeature> featureBlocks = new HashMap<>();

        IsolatedRegion(ServerWorld level, List<IChunk> chunks)
        {   super(level, chunks);
        }

        @Override
        public boolean setBlock(BlockPos pos, BlockState state, int flags, int recursionLeft)
        {
            if (World.isOutsideBuildHeight(pos)) return false;
            IChunk chunk = this.getChunk(pos);
            chunk.setBlockState(pos, state, false);
            if (feature != null && feature.score >= MIN_FEATURE_SCORE && !state.isAir()) featureBlocks.put(pos.immutable(), feature);
            else featureBlocks.remove(pos);
            if (state.hasTileEntity())
            {
                // Creates the block entity if a feature needs it
                CompoundNBT tag = new CompoundNBT();
                tag.putInt("x", pos.getX());
                tag.putInt("y", pos.getY());
                tag.putInt("z", pos.getZ());
                tag.putString("id", "DUMMY");
                chunk.setBlockEntityNbt(tag);
            }
            else chunk.removeBlockEntity(pos);
            return true;
        }

        /**
         * @return The feature that placed this block, unless it is in many other biomes
         */
        @Nullable
        ScoredFeature getFeature(IChunk chunk, int x, int y, int z)
        {   return featureBlocks.get(new BlockPos(chunk.getPos().getMinBlockX() + x, y, chunk.getPos().getMinBlockZ() + z));
        }

        boolean isUnique(IChunk chunk, int x, int y, int z)
        {   ScoredFeature feature = this.getFeature(chunk, x, y, z);
            return feature != null && feature.isUnique();
        }

        @Override
        public boolean addFreshEntity(Entity entity)
        {   return false;
        }
    }
}
