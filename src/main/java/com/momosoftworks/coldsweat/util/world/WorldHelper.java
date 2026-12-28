package com.momosoftworks.coldsweat.util.world;

import com.google.common.collect.MapMaker;
import com.mojang.datafixers.util.Pair;
import com.momosoftworks.coldsweat.api.registry.BlockTempRegistry;
import com.momosoftworks.coldsweat.api.temperature.block_temp.BlockTemp;
import com.momosoftworks.coldsweat.api.temperature.modifier.*;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.common.blockentity.HearthBlockEntity;
import com.momosoftworks.coldsweat.common.capability.handler.EntityTempManager;
import com.momosoftworks.coldsweat.common.capability.handler.ShearableFurManager;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.codec.configuration.BiomeTempData;
import com.momosoftworks.coldsweat.data.tag.ModBlockTags;
import com.momosoftworks.coldsweat.util.entity.DummyEntity;
import com.momosoftworks.coldsweat.util.entity.DummyPlayer;
import com.momosoftworks.coldsweat.core.network.ColdSweatPacketHandler;
import com.momosoftworks.coldsweat.core.network.message.BlockDataUpdateMessage;
import com.momosoftworks.coldsweat.core.network.message.ParticleBatchMessage;
import com.momosoftworks.coldsweat.core.network.message.PlayEntityAttachedSoundMessage;
import com.momosoftworks.coldsweat.core.network.message.SyncForgeDataMessage;
import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import com.momosoftworks.coldsweat.compat.CompatManager;
import com.momosoftworks.coldsweat.util.math.CSMath;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.ConfiguredStructureFeature;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.util.Lazy;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.*;

@Mod.EventBusSubscriber
public abstract class WorldHelper
{
    static Map<Level, DummyPlayer> DUMMY_PLAYERS = new ConcurrentHashMap<>();
    static Map<Level, DummyEntity> DUMMY_ENTITIES = new ConcurrentHashMap<>();
    static Map<Level, Map<BlockPos, TempSnapshot>> TEMPERATURE_CACHE = new ConcurrentHashMap<>();
    static Map<Level, Map<BlockPos, HearthSnapshot>> HEARTH_CACHE = new ConcurrentHashMap<>();

    private static final Map<BlockEntity, Pair<CompoundTag, Long>> BLOCK_ENTITY_DATA_CACHE = new MapMaker().weakKeys().makeMap();

    @SubscribeEvent
    public static void clearCachesOnUnload(WorldEvent.Unload event)
    {
        LevelAccessor level = event.getWorld();
        DUMMY_PLAYERS.remove(level);
        DUMMY_ENTITIES.remove(level);
        TEMPERATURE_CACHE.remove(level);
        HEARTH_CACHE.remove(level);
        EntityTempManager.CAP_CACHE.removeIf(entity -> entity.level == level);
        ShearableFurManager.CAP_CACHE.removeIf(entity -> entity.level == level);
    }

    public static int getHeight(BlockPos pos, Level level, Heightmap.Types heightmap)
    {
        int minHeight = level.getMinBuildHeight();
        int maxHeight = level.getMaxBuildHeight();
        int seaLevel = level.getSeaLevel();
        // If chunk isn't loaded, return sea level
        if (!level.isLoaded(pos)) return seaLevel;

        ChunkAccess chunk = getChunk(level, pos);
        if (chunk == null) return seaLevel;

        if (level.isClientSide())
        {
            int y = level.getMaxBuildHeight();
            BlockPos.MutableBlockPos mutable = pos.mutable();
            mutable.setY(CSMath.clamp(mutable.getY(), minHeight, maxHeight));

            BlockState state = null;

            for (; state == null || !heightmap.isOpaque().test(state); y--)
            {
                if (!CSMath.betweenInclusive(mutable.getY(), minHeight, maxHeight))
                {   return seaLevel;
                }
                mutable.setY(y);
                state = chunk.getBlockState(mutable);
            }
            return y;
        }
        else return chunk.getHeight(heightmap, pos.getX(), pos.getZ());
    }

    public static int getHeight(BlockPos pos, Level level)
    {   return getHeight(pos, level, Heightmap.Types.MOTION_BLOCKING);
    }

    public static int getAverageHeight(BlockPos pos, Level level, Heightmap.Types... heightmaps)
    {
        int totalHeight = 0;
        for (Heightmap.Types heightmap : heightmaps)
        {   totalHeight += getHeight(pos, level, heightmap);
        }
        return totalHeight / heightmaps.length;
    }

    /**
     * Returns all block positions in a grid of the specified size<br>
     * Search area scales with the number of samples
     * @param pos The center of the search area
     * @param samples The total number of checks performed.
     * @param interval How far apart each check is. Higher values = less dense and larger search area
     */
    public static List<BlockPos> getPositionGrid(BlockPos pos, int samples, int interval)
    {
        List<BlockPos> posList = new ArrayList<>();
        int sampleRoot = (int) Math.sqrt(samples);
        int radius = (sampleRoot * interval) / 2;

        for (int x = -radius; x < radius; x += interval)
        {
            for (int z = -radius; z < radius; z += interval)
            {   posList.add(pos.offset(x + interval / 2, 0, z + interval / 2));
            }
        }

        return posList;
    }

    /**
     * Returns a cube of BlockPos of the specified size and density
     * @param pos The center of the cube
     * @param size The side length of the cube, in intervals
     * @param interval The length of one interval (distance between each BlockPos)
     * @return A list of BlockPos
     */
    public static List<BlockPos> getPositionCube(BlockPos pos, int size, int interval)
    {
        List<BlockPos> posList = new ArrayList<>();
        int radius = (size * interval) / 2;
        int halfInterval = interval / 2;

        for (int x = -radius + halfInterval; x < radius + halfInterval; x += interval)
        {
            for (int y = -radius + halfInterval; y < radius + halfInterval; y += interval)
            {
                for (int z = -radius + halfInterval; z < radius + halfInterval; z += interval)
                {   posList.add(pos.offset(x, y, z));
                }
            }
        }

        return posList;
    }

    public static boolean isInSublevel(Level level, BlockPos pos)
    {
        if (CompatManager.isValkyrienSkiesLoaded())
        {   return CompatManager.Valkyrien.isInShipyard(level, pos);
        }
        return false;
    }

    /**
     * Gets the real position of the BlockPos, in world space, if it's part of a dynamic object
     */
    public static BlockPos sublevelToWorld(Level level, BlockPos pos)
    {
        if (CompatManager.isValkyrienSkiesLoaded())
        {   return CompatManager.Valkyrien.transformShipToWorld(level, pos);
        }
        return pos;
    }
    public static BlockPos worldToSublevel(Level level, BlockPos pos)
    {
        if (CompatManager.isValkyrienSkiesLoaded())
        {   return CompatManager.Valkyrien.transformWorldToShip(level, pos);
        }
        return pos;
    }

    /**
     * Gets the real position of the AABB, in world space, if it's part of a dynamic object
     */
    public static AABB sublevelToWorld(Level level, AABB aabb)
    {
        if (CompatManager.isValkyrienSkiesLoaded())
        {   return CompatManager.Valkyrien.transformShipToWorld(level, aabb);
        }
        return aabb;
    }
    /**
     * Gets the sublevel-space areas of the dynamic objects (i.e. Valkyrien Skies ships) intersecting the given world-space area
     * @return One transformed AABB per intersecting object, or an empty collection if there are none
     */
    public static Collection<AABB> worldToSublevel(Level level, AABB aabb)
    {
        Set<AABB> sublevelAreas = new HashSet<>();
        if (CompatManager.isValkyrienSkiesLoaded())
        {   sublevelAreas.addAll(CompatManager.Valkyrien.transformWorldToShip(level, aabb));
        }
        return sublevelAreas;
    }

    /**
     * More accurate method for detecting skylight access. Relies on block hitbox shape instead of light level.
     * @param pos The position to check
     * @param maxDistance The maximum distance to check
     * @return True if the specified position can see the sky (if no full y-axis block faces are within the detection range)
     */
    public static boolean canSeeSky(Level level, BlockPos pos, int maxDistance)
    {
        ChunkAccess chunk = getChunk(level, pos);
        if (chunk == null) return true;

        int maxY = Math.min(pos.getY() + maxDistance, level.getMaxBuildHeight());
        BlockPos.MutableBlockPos scanPos = pos.mutable();
        // Skip sublevel checking if no sublevels intersect the search area
        boolean intersectsSublevels = !worldToSublevel(level, new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX(), maxY, pos.getZ())).isEmpty();

        for (int y = pos.getY(); y < maxY; y++)
        {
            scanPos.setY(y);
            List<BlockState> states = CSMath.arrayList(chunk.getBlockState(scanPos));
            if (intersectsSublevels)
            {   BlockPos sublevelScanPos = worldToSublevel(level, scanPos);
                if (!sublevelScanPos.equals(scanPos))
                {   states.add(level.getBlockState(sublevelScanPos));
                }
            }
            List<Block> blocks = CSMath.mapList(states, BlockState::getBlock);

            if (CSMath.containsAny(ConfigSettings.THERMAL_SOURCE_SPREAD_BLACKLIST.get(), blocks)) return false;
            if (states.stream().allMatch(state -> state.isAir() || state.getMaterial().isLiquid())
            || ConfigSettings.THERMAL_SOURCE_SPREAD_WHITELIST.get().containsAll(blocks))
            {   continue;
            }

            for (int i = 0; i < states.size(); i++)
            {
                BlockState state = states.get(i);
                VoxelShape shape = state.getShape(level, scanPos, CollisionContext.empty());
                if (shape.equals(Shapes.block()) || isFullSide(shape, Direction.UP))
                {   return false;
                }
            }
        }
        return true;
    }

    public static boolean isSpreadBlocked(LevelAccessor level, BlockState state, BlockPos pos, Direction fromDir, Direction toDir)
    {   return getSpreadResult(level, state, pos, fromDir, toDir) != SpreadResult.SUCCESS;
    }

    /**
     * Checks if air can pass through the given block.
     * @param fromDir The direction the air is moving when it enters the block
     * @param toDir The direction the air is moving when it exits the block
     * @return Which side of the block stops the air, if any. Solid blocks always block entry.
     */
    public static SpreadResult getSpreadResult(LevelAccessor level, BlockState state, BlockPos pos, Direction fromDir, Direction toDir)
    {
        Block block = state.getBlock();

        if (state.isAir() || ConfigSettings.THERMAL_SOURCE_SPREAD_WHITELIST.get().contains(block))
        {   return SpreadResult.SUCCESS;
        }
        if (ConfigSettings.THERMAL_SOURCE_SPREAD_BLACKLIST.get().contains(block)) return SpreadResult.ENTRY_BLOCKED;

        VoxelShape shape = state.getCollisionShape(level, pos, CollisionContext.empty());
        if (shape.equals(Shapes.block()) || isFullFace(shape, fromDir.getOpposite())) return SpreadResult.ENTRY_BLOCKED;

        // Flatten the whole block if going straight through, otherwise only check the exit face
        boolean exitBlocked = fromDir == toDir ? isFullSide(shape, toDir) : isFullFace(shape, toDir);
        return exitBlocked ? SpreadResult.EXIT_BLOCKED : SpreadResult.SUCCESS;
    }

    public enum SpreadResult
    {   SUCCESS, ENTRY_BLOCKED, EXIT_BLOCKED
    }

    public static boolean isFullFace(VoxelShape shape, Direction face)
    {
        // getFaceShape() returns a broken shape if this edge of the block is out of bounds
        double edge = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 0.9999999 : 1.0E-7;
        if (shape.min(face.getAxis()) > edge || shape.max(face.getAxis()) <= edge) return false;

        return isFullSide(shape.getFaceShape(face), face);
    }

    public static boolean isFullSide(VoxelShape shape, Direction dir)
    {   // Allow for rounding error
        return CSMath.getFlattenedArea(dir.getAxis(), shape) >= 1 - 1.0E-6;
    }

    @Nullable
    public static ChunkAccess getChunk(LevelAccessor level, BlockPos pos)
    {   return getChunk(level, pos.getX() >> 4, pos.getZ() >> 4);
    }

    @Nullable
    public static ChunkAccess getChunk(LevelAccessor level, ChunkPos pos)
    {   return getChunk(level, pos.x, pos.z);
    }

    @Nullable
    public static ChunkAccess getChunk(LevelAccessor level, int chunkX, int chunkZ)
    {   return level.getChunkSource().getChunkNow(chunkX, chunkZ);
    }

    public static LevelChunkSection getChunkSection(ChunkAccess chunk, int y)
    {   LevelChunkSection[] sections = chunk.getSections();

        return sections[CSMath.clamp(chunk.getSectionIndex(y), 0, sections.length - 1)];
    }

    public static Optional<Holder<ConfiguredStructureFeature<?,?>>> getStructureAt(Level level, BlockPos pos)
    {
        pos = sublevelToWorld(level, pos);
        if (!(level instanceof ServerLevel serverLevel) || !level.isLoaded(pos)) return Optional.empty();

        StructureFeatureManager structureManager = serverLevel.structureFeatureManager();
        Registry<ConfiguredStructureFeature<?, ?>> registry = serverLevel.registryAccess().registryOrThrow(Registry.CONFIGURED_STRUCTURE_FEATURE_REGISTRY);
        for (Map.Entry<ConfiguredStructureFeature<?, ?>, LongSet> entry : structureManager.getAllStructuresAt(pos).entrySet())
        {
            ConfiguredStructureFeature<?, ?> structure = entry.getKey();
            StructureStart start = structureManager.getStructureWithPieceAt(pos, structure);
            if (start.isValid())
            {
                return registry.getHolder(registry.getResourceKey(structure).orElseThrow());
            }
        }
        return Optional.empty();
    }

    public static StructureStart getStructureWithPieceAt(StructureFeatureManager structureManager, BlockPos pos, TagKey<ConfiguredStructureFeature<?,?>> structureTag)
    {
        Registry<ConfiguredStructureFeature<?,?>> registry = structureManager.registryAccess().registryOrThrow(Registry.CONFIGURED_STRUCTURE_FEATURE_REGISTRY);
        Collection<StructureStart> structureStarts = structureManager.startsForFeature(SectionPos.of(pos), (p_220503_) ->
        {
            return registry.getHolder(registry.getId(p_220503_))
                   .map((p_220472_) -> p_220472_.is(structureTag))
                   .orElse(false);
        });

        for (StructureStart structurestart : structureStarts)
        {
            if (structureManager.structureHasPieceAt(pos, structurestart))
            {   return structurestart;
            }
        }

        return StructureStart.INVALID_START;
    }

    /**
     * Plays a sound for all tracking clients that follows the source entity around.<br>
     * Why this isn't in Vanilla Minecraft is beyond me
     * @param sound The SoundEvent to play
     * @param entity The entity to attach the sound to (all tracking entities will hear the sound)
     * @param volume The volume of the sound
     * @param pitch The pitch of the sound
     */
    public static void playEntitySound(SoundEvent sound, Entity entity, SoundSource source, float volume, float pitch)
    {
        if (!entity.isSilent())
        {
            if (entity.level.isClientSide)
            {   ClientOnlyHelper.playEntitySound(sound, source, volume, pitch, entity);
            }
            else
            {   ColdSweatPacketHandler.INSTANCE.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity),
                        new PlayEntityAttachedSoundMessage(sound, source, volume, pitch, entity.getId()));
            }
        }
    }

    public static boolean isInWater(Entity entity)
    {   BlockPos pos = entity.blockPosition();
        ChunkAccess chunk = WorldHelper.getChunk(entity.level, pos);
        if (chunk == null) return false;

        return entity.isInWater() || chunk.getBlockState(pos).getBlock() == Blocks.BUBBLE_COLUMN;
    }

    public static boolean isRainingAt(Level level, BlockPos pos)
    {
        pos = sublevelToWorld(level, pos);
        return level.isRaining() && level.getBiomeManager().getBiome(pos).value().getPrecipitation() == Biome.Precipitation.RAIN
            && canSeeSky(level, pos.above(), level.getMaxBuildHeight())
            && !CompatManager.SereneSeasons.isColdEnoughToSnow(level, pos);
    }

    /**
     * Iterates through every block along the given vector
     * @param from The starting position
     * @param to The ending position
     * @param rayTracer function to run on each found block
     * @param maxHits the maximum number of blocks to act upon before the ray expires
     */
    public static void forBlocksInRay(Vec3 from, Vec3 to, Level level, ChunkAccess chunk, Long2ObjectOpenHashMap<BlockState> stateCache,
                                      BiConsumer<BlockState, BlockPos> rayTracer, int maxHits)
    {
        // Don't bother if the ray has no length
        if (!from.equals(to))
        {
            Vec3 ray = to.subtract(from);
            Vec3 normalRay = ray.normalize();
            BlockPos.MutableBlockPos pos = new BlockPos(from).mutable();
            ChunkAccess workingChunk = chunk;

            // Iterate over every block-long segment of the ray
            for (int i = 0; i < ray.length(); i++)
            {
                // Get the position of the current segment
                Vec3 vec = from.add(normalRay.scale(i));

                // Skip if the position is the same as the last one
                if (new BlockPos(vec).equals(pos)) continue;
                pos.set(vec.x, vec.y, vec.z);

                // Get the blockstate at the current position
                BlockState state = stateCache.get(pos.asLong());

                if (state == null)
                {   // Set new workingChunk if the ray travels outside the current one
                    if (workingChunk == null || !workingChunk.getPos().equals(new ChunkPos(pos)))
                    {   workingChunk = getChunk(level, pos);
                    }
                    if (workingChunk == null) continue;

                    state = workingChunk.getBlockState(pos);
                    stateCache.put(pos.asLong(), state);
                }


                // If the block isn't air, then we hit something
                if (!state.isAir() && --maxHits <= 0)
                {   break;
                }

                rayTracer.accept(state, pos);
            }
        }
    }

    /**
     * Overload for {@link #forBlocksInRay(Vec3, Vec3, Level, ChunkAccess, Long2ObjectOpenHashMap, BiConsumer, int)} with less bloated params
     */
    public static void forBlocksInRay(Vec3 from, Vec3 to, Level level, BiConsumer<BlockState, BlockPos> rayTracer, int maxHits)
    {   forBlocksInRay(from, to, level, getChunk(level, new BlockPos(from)), new Long2ObjectOpenHashMap<>(), rayTracer, maxHits);
    }

    public static BlockPos raycastBlock(Vec3 from, Vec3 rotation, double distance, Level level)
    {
        Vec3 to = from.add(rotation.normalize().scale(distance));
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        // Don't bother if the ray has no length
        if (!from.equals(to))
        {
            Vec3 ray = to.subtract(from);
            Vec3 normalRay = ray.normalize();

            // Iterate over every block-long segment of the ray
            for (int i = 0; i < ray.length(); i++)
            {
                // Get the position of the current segment
                Vec3 vec = from.add(normalRay.scale(i));

                // Skip if the position is the same as the last one
                if (new BlockPos(vec).equals(pos)) continue;
                pos.set(vec.x, vec.y, vec.z);

                // Return the first non-air block in the current block, or continue if there is none
                if (!level.getBlockState(pos).isAir()) return pos;
            }
        }
        return pos;
    }

    public static Entity raycastEntity(Vec3 from, Vec3 to, Level level, Predicate<Entity> filter)
    {
        // Don't bother if the ray has no length
        if (!from.equals(to))
        {
            Vec3 ray = to.subtract(from);
            Vec3 normalRay = ray.normalize();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

            // Iterate over every block-long segment of the ray
            for (int i = 0; i < ray.length(); i++)
            {
                // Get the position of the current segment
                Vec3 vec = from.add(normalRay.scale(i));

                // Skip if the position is the same as the last one
                if (new BlockPos(vec).equals(pos)) continue;
                pos.set(vec.x, vec.y, vec.z);

                // Return the first entity in the current block, or continue if there is none
                List<Entity> entities = getEntitiesOfClass(Entity.class, level, new AABB(pos), filter);
                if (!entities.isEmpty()) return entities.get(0);
            }
        }
        return null;
    }

    public static void spawnParticle(Level level, ParticleOptions particle, double x, double y, double z,
                                     double xSpeed, double ySpeed, double zSpeed)
    {
        if (!level.isClientSide)
        {
            ParticleBatchMessage particles = new ParticleBatchMessage();
            particles.addParticle(particle, new ParticleBatchMessage.ParticlePlacement(x, y, z, xSpeed, ySpeed, zSpeed));
            ColdSweatPacketHandler.INSTANCE.send(PacketDistributor.TRACKING_CHUNK.with(() -> (LevelChunk) getChunk(level, (int) x >> 4, (int) z >> 4)), particles);
        }
        else
        {   level.addParticle(particle, x, y, z, xSpeed, ySpeed, zSpeed);
        }
    }

    public static void spawnParticleBatch(Level level, ParticleOptions particle, AABB boundingBox, double count, double speed)
    {
        Vec3 position = boundingBox.getCenter();
        spawnParticleBatch(level, particle, position.x, position.y, position.z, boundingBox.getXsize() / 2, boundingBox.getYsize() / 2, boundingBox.getZsize() / 2, count, speed);
    }
    public static void spawnParticleBatch(Level level, ParticleOptions particle, double x, double y, double z,
                                          double xSpread, double ySpread, double zSpread, double count, double speed)
    {
        Random rand = new Random();

        if (!level.isClientSide)
        {
            ParticleBatchMessage particles = new ParticleBatchMessage();
            for (int i = 0; i < count; i++)
            {
                Vec3 vec = new Vec3(Math.random() - 0.5, Math.random() - 0.5, Math.random() - 0.5).normalize().scale(speed);
                particles.addParticle(particle, new ParticleBatchMessage.ParticlePlacement(
                        x + xSpread - (rand.nextDouble() * xSpread * 2),
                        y + ySpread - (rand.nextDouble() * ySpread * 2),
                        z + zSpread - (rand.nextDouble() * zSpread * 2), vec.x, vec.y, vec.z));
            }
            ColdSweatPacketHandler.INSTANCE.send(PacketDistributor.DIMENSION.with(level::dimension), particles);
        }
        else
        {
            for (int i = 0; i < count; i++)
            {
                Vec3 vec = new Vec3(Math.random() - 0.5, Math.random() - 0.5, Math.random() - 0.5).normalize().scale(speed);
                level.addParticle(particle,
                        x + xSpread - rand.nextDouble() * (xSpread * 2),
                        y + ySpread - rand.nextDouble() * (ySpread * 2),
                        z + zSpread - rand.nextDouble() * (zSpread * 2), vec.x, vec.y, vec.z);
            }
        }
    }

    public static ItemEntity dropItem(Level level, BlockPos pos, ItemStack stack)
    {   return dropItem(level, pos, stack, 6000);
    }

    public static ItemEntity dropItem(Level level, BlockPos pos, ItemStack stack, int lifeTime)
    {
        Random rand = new Random();
        ItemEntity item = new ItemEntity(level, pos.getX(), pos.getY(), pos.getZ(), stack);

        item.setDeltaMovement(item.getDeltaMovement().add(((rand.nextFloat() - rand.nextFloat()) * 0.1F), (rand.nextFloat() * 0.05F), ((rand.nextFloat() - rand.nextFloat()) * 0.1F)));
        Field age = ObfuscationReflectionHelper.findField(ItemEntity.class, "f_31985_");
        age.setAccessible(true);
        try
        {   age.set(item, 6000 - lifeTime);
        }
        catch (Exception e)
        {   e.printStackTrace();
        }
        return item;
    }

    /**
     * Drops an item with random velocity from the entity's position
     * @return The dropped item entity
     */
    public static ItemEntity entityDropItem(Entity entity, ItemStack stack)
    {   return entityDropItem(entity, stack, 6000);
    }

    /**
     * Drops an item with random velocity from the entity's position
     * @param lifeTime The despawn time of the item, in ticks
     * @return The dropped item entity
     */
    public static ItemEntity entityDropItem(Entity entity, ItemStack stack, int lifeTime)
    {
        Random rand = new Random();
        ItemEntity item = entity.spawnAtLocation(stack, entity.getBbHeight());
        if (item != null)
        {   item.setDeltaMovement(item.getDeltaMovement().add(((rand.nextFloat() - rand.nextFloat()) * 0.1F), (rand.nextFloat() * 0.05F), ((rand.nextFloat() - rand.nextFloat()) * 0.1F)));
            item.lifespan = lifeTime;
        }
        return item;
    }

    /**
     * @return The closest Vec3, contained in the entity's bounding box, to the given pos.
     */
    public static Vec3 getClosestPointOnEntity(LivingEntity entity, Vec3 pos)
    {
        double playerRadius = entity.getBbWidth() / 2;
        return new Vec3(CSMath.clamp(pos.x, entity.getX() - playerRadius, entity.getX() + playerRadius),
                        CSMath.clamp(pos.y, entity.getY(), entity.getY() + entity.getBbHeight()),
                        CSMath.clamp(pos.z, entity.getZ() - playerRadius, entity.getZ() + playerRadius));
    }

    public static List<Entity> getEntities(Level level, AABB aabb, Predicate<? super Entity> predicate)
    {
        List<Entity> entities = level.getEntities((Entity) null, aabb, predicate);
        for (AABB shipyardAABB : worldToSublevel(level, aabb))
        {   entities.addAll(level.getEntities((Entity) null, shipyardAABB, predicate));
        }
        return entities.stream().distinct().toList();
    }

    public static <T extends Entity> List<T> getEntitiesOfClass(Class<T> clazz, Level level, AABB aabb, Predicate<? super Entity> predicate)
    {
        List<T> entities = level.getEntitiesOfClass(clazz, aabb, predicate);
        for (AABB shipyardAABB : worldToSublevel(level, aabb))
        {   entities.addAll(level.getEntitiesOfClass(clazz, shipyardAABB, predicate));
        }
        return entities.stream().distinct().toList();
    }

    /**
     * Merges the entity's server-side persistent data into the client-side persistent data
     * @param destination The player to send the data to. If null, sends to all tracking entities
     */
    public static void syncEntityForgeData(Entity entity, ServerPlayer destination)
    {
        ColdSweatPacketHandler.INSTANCE.send(destination != null ? PacketDistributor.PLAYER.with(() -> destination)
                                                                 : PacketDistributor.TRACKING_ENTITY.with(() -> entity),
                                             new SyncForgeDataMessage(entity));
    }

    /**
     * Manually sends a block entity's update tag to tracking clients
     */
    public static void syncBlockEntityData(BlockEntity be)
    {
        if (be.getLevel() == null || be.getLevel().isClientSide) return;

        ChunkAccess ichunk = getChunk(be.getLevel(), be.getBlockPos());
        if (ichunk instanceof LevelChunk chunk)
        {   ColdSweatPacketHandler.INSTANCE.send(PacketDistributor.TRACKING_CHUNK.with(() -> chunk), new BlockDataUpdateMessage(be));
        }
    }

    /**
     * Allows the server world to be accessed if you only have a generic "Level" object<br>
     * ONLY USE ON THE SERVER THREAD
     * @return The server world
     */
    public static ServerLevel getServerLevel(Level level)
    {   return ServerLifecycleHooks.getCurrentServer().getLevel(level.dimension());
    }

    /**
     * Gets the server instance<br>
     * ONLY USE ON THE SERVER THREAD
     * @return The server instance
     */
    public static MinecraftServer getServer()
    {   return ServerLifecycleHooks.getCurrentServer();
    }

    /**
     * Gets the min and max temperature of the biome.
     * @return A pair of the min and max temperature of the biome
     */
    public static Pair<Double, Double> getBiomeTemperatureRange(LevelAccessor level, Holder<Biome> biome)
    {   return getBiomeTemperatureRange(level.registryAccess(), biome);
    }

    /**
     * Gets the min and max temperature of the biome.
     * @return A pair of the min and max temperature of the biome
     */
    public static Pair<Double, Double> getBiomeTemperatureRange(RegistryAccess registryAccess, Holder<Biome> biome)
    {
        double variance = 1 / Math.max(1, 2 + biome.value().getDownfall() * 2);
        double baseTemp = biome.value().getBaseTemperature();

        Pair<Double, Double> biomeTemp = Optional.ofNullable(ConfigSettings.BIOME_TEMPS.get(registryAccess).get(biome))
                                                 .filter(data -> !data.isDisabled())
                                                 .map(data -> Pair.of(data.getMinTemp(), data.getMaxTemp()))
                                                 .orElse(Pair.of(baseTemp - variance, baseTemp + variance));
        Pair<Double, Double> configOffset = Optional.ofNullable(ConfigSettings.BIOME_OFFSETS.get(registryAccess).get(biome))
                                                    .filter(data -> !data.isDisabled())
                                                    .map(data -> Pair.of(data.getMinTemp(), data.getMaxTemp()))
                                                    .orElse(Pair.of(0d, 0d));
        return CSMath.addPairs(Pair.of(biomeTemp.getFirst(), biomeTemp.getSecond()),
                               Pair.of(configOffset.getFirst(), configOffset.getSecond()));
    }

    /**
     * Gets the temperature of the biome at the specified position, including time of day.
     * @return The temperature of the biome at the specified position
     */
    public static double getBiomeTemperature(LevelAccessor level, Holder<Biome> biome)
    {
        Pair<Double, Double> temps = getBiomeTemperatureRange(level, biome);
        return CSMath.blend(temps.getFirst(), temps.getSecond(), getTimeMultiplier(level), -1, 1);
    }

    public static double getTimeMultiplier(LevelAccessor level)
    {
        if (level.dimensionType().hasCeiling())
        {   return 0;
        }

        final long dayLength = 24000L;
        long time = level.dimensionType().hasFixedTime()
                    ? CSMath.<OptionalLong>getField(level.dimensionType(), "f_63854_").getAsLong()
                    : level.dayTime();
        time = Math.floorMod(time, dayLength);
        long hottestTime = ConfigSettings.HOTTEST_TIME.get();
        long coldestTime = ConfigSettings.COLDEST_TIME.get();

        if (hottestTime == coldestTime)
        {   return 0;
        }

        long coolingLength = Math.floorMod(coldestTime - hottestTime, dayLength);
        long warmingLength = dayLength - coolingLength;

        long fromHottest = Math.floorMod(time - hottestTime, dayLength);

        double angle;
        if (fromHottest <= coolingLength)
        {   double progress = fromHottest / (double) coolingLength;
            angle = progress * Math.PI;
        }
        else
        {   long fromColdest = fromHottest - coolingLength;
            double progress = fromColdest / (double) warmingLength;
            angle = Math.PI + progress * Math.PI;
        }

        return Math.cos(angle);
    }

    public static double getWaterTemperatureDelta(Level level, BlockPos pos)
    {
        pos = sublevelToWorld(level, pos);
        Holder<Biome> biome = level.getBiome(pos);
        double biomeTemp = getBiomeTemperature(level, biome);
        double defaultWaterTemp = getDefaultWaterTemp(biomeTemp);
        BiomeTempData biomeTempData = ConfigSettings.BIOME_TEMPS.get(level.registryAccess()).get(biome);
        // No config for this biome
        if (biomeTempData == null)
        {   return defaultWaterTemp - biomeTemp;
        }
        // Use configured water temp for biome
        Optional<Double> waterTempOpt = biomeTempData.getWaterTemp();
        double waterTemp;
        if (biomeTempData.isOffset())
        {   waterTemp = waterTempOpt.orElse(0d) + defaultWaterTemp;
        }
        else waterTemp = waterTempOpt.orElse(defaultWaterTemp);
        return waterTemp - biomeTemp;
    }

    public static double getDefaultWaterTemp(double biomeTemp)
    {
        double offset;
        if (biomeTemp > 2) offset = -0.25;
        else if (biomeTemp < -0.5) offset = -0.5;
        else offset = -(Math.pow(biomeTemp - 2, 4) / 156) - 0.25;

        return biomeTemp + offset;
    }

    public static double getFreezingPoint(Level level, BlockPos pos)
    {
        pos = sublevelToWorld(level, pos);
        Holder<Biome> biome = level.getBiome(pos);
        double biomeTemp = CSMath.averagePair(getBiomeTemperatureRange(level, biome));
        double defaultFreezingPoint = CSMath.blend(0, 0.4, biomeTemp, 1, 0);
        BiomeTempData biomeTempData = ConfigSettings.BIOME_TEMPS.get(level.registryAccess()).get(biome);
        // No config for this biome
        if (biomeTempData == null)
        {   return defaultFreezingPoint;
        }
        // Use configured freezing point for biome
        Optional<Double> freezingPoint = biomeTempData.getFreezingPoint();
        if (biomeTempData.isOffset())
        {   return freezingPoint.orElse(0d) + defaultFreezingPoint;
        }
        else return freezingPoint.orElse(defaultFreezingPoint);
    }

    /**
     * Returns a cached world temperature value for the position. Returns a "rough" value with reduced positional accuracy (within 8 blocks).<br>
     * Cached values are kept and reused for at most 10 seconds.<br>
     * <br>
     * <b>Flags:</b><br>
     * 1 = Sensitive (generates a fresh value if the cache is > 5 seconds old; 10 seconds otherwise)<br>
     * 2 = Force Update (always generate fresh value; the new value will be cached)<br>
     */
    public static double getRoughTemperatureAt(Level level, BlockPos pos, int flags)
    {
        pos = sublevelToWorld(level, pos);
        boolean sensitive = (flags & 1) != 0;
        boolean forceUpdate = (flags & 2) != 0;

        Map<BlockPos, TempSnapshot> snapshots = TEMPERATURE_CACHE.computeIfAbsent(level, lvl -> new HashMap<>());
        int tickSpeedMultiplier = 1 + level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING) / 20;

        BlockPos segment = new BlockPos((pos.getX() >> 3) << 3,
                                        (pos.getY() >> 3) << 3,
                                        (pos.getZ() >> 3) << 3);

        // Use cached value if not forced update
        if (!forceUpdate)
        {
            int interval = sensitive ? 200 : 1000;
            TempSnapshot snapshot = snapshots.get(segment);
            if (snapshot != null)
            {
                long gameTime = level.getGameTime();
                if (gameTime - snapshot.timestamp < interval / tickSpeedMultiplier)
                {   return snapshot.temperature();
                }
            }
        }

        /* Get temperature based on dummy entity */
        // Init dummy at this location
        DummyEntity dummy = getDummyEntity(level);
        dummy.setPos(CSMath.getCenterPos(pos));
        // Get modifiers
        List<TempModifier> modifiers = new ArrayList<>(Temperature.getModifiers(dummy, Temperature.Trait.WORLD));

        // Get & store temperature
        double tempAt = Temperature.apply(0, dummy, Temperature.Trait.WORLD, modifiers, true);
        tempAt = applyHearthInsulation(level, pos, dummy, tempAt);
        snapshots.put(segment, new TempSnapshot(level.getGameTime(), tempAt));

        return tempAt;
    }

    public static double getRoughTemperatureAt(Level level, BlockPos pos)
    {   return getRoughTemperatureAt(level, pos, 0);
    }

    /**
     * Gets the "raw" temperature for a block, ignoring distance and occlusion
     */
    public static double getBlockTemperature(Level level, BlockState block)
    {
        Collection<BlockTemp> blockTemps = BlockTempRegistry.getBlockTempsFor(block);
        for (BlockTemp blockTemp : blockTemps)
        {
            if (blockTemp.isValid(level, BlockPos.ZERO, block))
            {   return blockTemp.getTemperature(level, null, block, BlockPos.ZERO, 0);
            }
        }
        return 0;
    }

    public static double getTemperatureAt(Level level, BlockPos pos)
    {
        pos = sublevelToWorld(level, pos);
        DummyPlayer dummy = getDummyPlayer(level);
        // Move the dummy to the position being tested
        dummy.setPos(CSMath.getCenterPos(pos));
        List<TempModifier> modifiers = new ArrayList<>(Temperature.getModifiers(dummy, Temperature.Trait.WORLD));

        double temp = Temperature.apply(0, dummy, Temperature.Trait.WORLD, modifiers, true);
        return applyHearthInsulation(level, pos, dummy, temp);
    }

    public static DummyPlayer getDummyPlayer(Level level)
    {
        // There is one "dummy" entity per world, which TempModifiers are applied to
        DummyPlayer dummy = DUMMY_PLAYERS.get(level);
        // If this level has no dummy, make a new one
        if (dummy == null)
        {
            WorldHelper.DUMMY_PLAYERS.put(level, dummy = new DummyPlayer(level));
            // Use default player modifiers to determine the temperature
            Map<Temperature.Trait, List<TempModifier>> defaultModifiers = EntityTempManager.gatherTempModifiers(dummy);
            defaultModifiers.get(Temperature.Trait.WORLD).forEach(mod -> mod.tickRate(1));
            Temperature.getModifiers(dummy).putAll(defaultModifiers);
        }
        return dummy;
    }

    public static DummyEntity getDummyEntity(Level level)
    {
        // There is one "dummy" entity per world, which TempModifiers are applied to
        DummyEntity dummy = DUMMY_ENTITIES.get(level);
        // If this level has no dummy, make a new one
        if (dummy == null)
        {
            WorldHelper.DUMMY_ENTITIES.put(level, dummy = new DummyEntity(level));
            // Use default player modifiers to determine the temperature
            Map<Temperature.Trait, List<TempModifier>> defaultModifiers = EntityTempManager.gatherTempModifiers(dummy);
            defaultModifiers.get(Temperature.Trait.WORLD).forEach(mod -> mod.tickRate(1));
            Temperature.getModifiers(dummy).putAll(defaultModifiers);
        }
        return dummy;
    }

    public Map<Level, DummyPlayer> getDummyPlayers()
    {   return DUMMY_PLAYERS;
    }

    public Map<Level, DummyEntity> getDummyEntities()
    {   return DUMMY_ENTITIES;
    }

    public Map<Level, Map<BlockPos, TempSnapshot>> getWorldTempCache()
    {   return TEMPERATURE_CACHE;
    }

    public static boolean allAdjacentBlocksMatch(BlockPos pos, Predicate<BlockPos> predicate)
    {
        BlockPos.MutableBlockPos pos2 = pos.mutable();
        for (int i = 0; i < Direction.values().length; i++)
        {
            BlockPos offset = pos2.setWithOffset(pos, Direction.values()[i]);
            if (!predicate.test(offset)) return false;
        }
        return true;
    }

    public static BlockState waterlog(BlockState state, Level level, BlockPos pos)
    {
        boolean waterAt = level.getFluidState(pos).is(Fluids.WATER);
        return state.setValue(BlockStateProperties.WATERLOGGED, waterAt);
    }

    public static boolean shouldFreeze(LevelAccessor levelReader, BlockPos pos, boolean mustBeAtEdge)
    {
        if (pos.getY() >= levelReader.getMinBuildHeight() && pos.getY() < levelReader.getMaxBuildHeight()
        && levelReader instanceof ServerLevel serverLevel)
        {
            Lazy<Boolean> freezingTemp = Lazy.of(() ->
            {   double temp = getRoughTemperatureAt(serverLevel, pos);
                double threshold = getFreezingPoint(serverLevel, pos);
                return temp <= threshold;
            });

            if (!mustBeAtEdge)
            {   return freezingTemp.get();
            }
            return !surroundedByFluid(levelReader, pos, Fluids.WATER) && freezingTemp.get();
        }
        return false;
    }

    public static boolean shouldMelt(LevelAccessor levelReader, BlockPos pos, boolean mustBeAtEdge)
    {
        if (pos.getY() >= levelReader.getMinBuildHeight() && pos.getY() < levelReader.getMaxBuildHeight()
        && levelReader instanceof ServerLevel serverLevel)
        {
            if (mustBeAtEdge && surroundedByBlock(levelReader, pos, Blocks.ICE))
            {   return false;
            }
            double temp = getRoughTemperatureAt(serverLevel, pos);
            double threshold = getFreezingPoint(serverLevel, pos);
            return temp > threshold;
        }
        return false;
    }

    public static boolean surroundedByBlock(LevelAccessor level, BlockPos pos, Block block)
    {
        BlockPos.MutableBlockPos pos2 = pos.mutable();
        return level.getBlockState(pos2.setWithOffset(pos, Direction.NORTH)).is(block)
            && level.getBlockState(pos2.setWithOffset(pos, Direction.SOUTH)).is(block)
            && level.getBlockState(pos2.setWithOffset(pos, Direction.EAST)).is(block)
            && level.getBlockState(pos2.setWithOffset(pos, Direction.WEST)).is(block);
    }

    public static boolean surroundedByFluid(LevelAccessor level, BlockPos pos, Fluid fluid)
    {
        BlockPos.MutableBlockPos pos2 = pos.mutable();
        return level.getBlockState(pos2.setWithOffset(pos, Direction.NORTH)).getFluidState().getType().isSame(fluid)
            && level.getBlockState(pos2.setWithOffset(pos, Direction.SOUTH)).getFluidState().getType().isSame(fluid)
            && level.getBlockState(pos2.setWithOffset(pos, Direction.EAST)).getFluidState().getType().isSame(fluid)
            && level.getBlockState(pos2.setWithOffset(pos, Direction.WEST)).getFluidState().getType().isSame(fluid);
    }

    public static boolean nextToSoulFire(LevelAccessor level, BlockPos pos)
    {
        BlockPos.MutableBlockPos pos2 = pos.mutable();
        for (int x = -1; x <= 1; x++)
        for (int y =  0; y <= 1; y++)
        for (int z = -1; z <= 1; z++)
        {
            BlockState state = level.getBlockState(pos2.setWithOffset(pos, x, y, z));
            if (state.is(ModBlockTags.SOUL_FIRE) && (!state.is(BlockTags.CAMPFIRES) || state.getValue(CampfireBlock.LIT)))
            {   return true;
            }
        }
        return false;
    }

    /**
     * @param chunkRadius The radius of chunks to check for hearths.
     * @return A list of all hearths that can affect the given position.
     */
    public static List<HearthBlockEntity> getHearthsAffectingPos(Level level, BlockPos pos, int chunkRadius)
    {
        HearthSnapshot snapshot = HEARTH_CACHE.computeIfAbsent(level, lvl -> new HashMap<>()).get(pos);
        if (snapshot != null && level.getGameTime() - snapshot.timestamp < 20)
        {   return snapshot.hearths();
        }
        pos = sublevelToWorld(level, pos);

        List<HearthBlockEntity> hearths = new ArrayList<>();
        ChunkPos chunkPos = new ChunkPos(pos);

        for (int x = -chunkRadius; x <= chunkRadius; x++)
        for (int z = -chunkRadius; z <= chunkRadius; z++)
        {
            ChunkAccess chunk = getChunk(level, chunkPos.x + x, chunkPos.z + z);
            if (chunk == null) continue;

            for (BlockPos bePos : chunk.getBlockEntitiesPos())
            {
                BlockEntity be = chunk.getBlockEntity(bePos);
                // Null entries are positions the hearth failed to spread to
                if (be instanceof HearthBlockEntity hearth && hearth.getPathLookup().get(pos) != null)
                {   hearths.add(hearth);
                }
            }
        }
        snapshot = new HearthSnapshot(level.getGameTime(), hearths);
        HEARTH_CACHE.get(level).put(pos, snapshot);
        return hearths;
    }

    /**
     * Applies the insulation that nearby hearths would give a default entity at this position
     * @param temp The temperature at this position, excluding hearth insulation
     */
    public static double applyHearthInsulation(Level level, BlockPos pos, LivingEntity dummy, double temp)
    {
        double minTemp = ConfigSettings.MIN_TEMP.get();
        double maxTemp = ConfigSettings.MAX_TEMP.get();
        int cooling = 0;
        int heating = 0;
        for (HearthBlockEntity hearth : getHearthsAffectingPos(level, pos, 2))
        {
            if (hearth.isRemoved() || hearth.getLevel() != level) continue;

            HearthBlockEntity.Insulation insulation = hearth.getInsulationFor(temp, minTemp, maxTemp);
            cooling = Math.max(cooling, insulation.cooling());
            heating = Math.max(heating, insulation.heating());
        }
        List<TempModifier> modifiers = new ArrayList<>(2);
        if (cooling > 0)
        {   modifiers.add(new FrigidnessTempModifier(cooling));
        }
        if (heating > 0)
        {   modifiers.add(new WarmthTempModifier(heating));
        }
        return Temperature.apply(temp, dummy, Temperature.Trait.WORLD, modifiers, true);
    }

    public static List<BlockPos> getPositionsInAABB(AABB bb)
    {
        List<BlockPos> positions = new ArrayList<>();
        int minX = (int) Math.floor(bb.minX);
        int minY = (int) Math.floor(bb.minY);
        int minZ = (int) Math.floor(bb.minZ);
        int maxX = (int) Math.ceil(bb.maxX);
        int maxY = (int) Math.ceil(bb.maxY);
        int maxZ = (int) Math.ceil(bb.maxZ);

        for (int x = minX; x < maxX; x++)
        for (int y = minY; y < maxY; y++)
        for (int z = minZ; z < maxZ; z++)
        {   positions.add(new BlockPos(x, y, z));
        }
        return positions;
    }

    public static CompoundTag getFullData(BlockEntity blockEntity)
    {
        long time = System.currentTimeMillis();
        Pair<CompoundTag, Long> pair = BLOCK_ENTITY_DATA_CACHE.get(blockEntity);
        if (pair != null && time - pair.getSecond() < 1000)
        {   return pair.getFirst();
        }
        else
        {   CompoundTag nbt = blockEntity.saveWithoutMetadata();
            BLOCK_ENTITY_DATA_CACHE.put(blockEntity, Pair.of(nbt, time));
            return nbt;
        }
    }

    public record TempSnapshot(long timestamp, double temperature) {}
    public record HearthSnapshot(long timestamp, List<HearthBlockEntity> hearths) {}
}
