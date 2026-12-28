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
import com.momosoftworks.coldsweat.compat.CompatManager;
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
import com.momosoftworks.coldsweat.util.math.CSMath;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.item.ItemEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.particles.IParticleData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.state.properties.BlockStateProperties;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.shapes.ISelectionContext;
import net.minecraft.util.math.shapes.VoxelShape;
import net.minecraft.util.math.shapes.VoxelShapes;
import net.minecraft.util.math.vector.Vector3d;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.GameRules;
import net.minecraft.world.IWorld;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.IChunk;
import net.minecraft.world.gen.Heightmap;
import net.minecraft.world.gen.feature.structure.Structure;
import net.minecraft.world.gen.feature.structure.StructureManager;
import net.minecraft.world.gen.feature.structure.StructureStart;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.common.util.Lazy;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.network.PacketDistributor;
import net.minecraftforge.fml.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Mod.EventBusSubscriber
public abstract class WorldHelper
{
    static Map<World, DummyPlayer> DUMMY_PLAYERS = new ConcurrentHashMap<>();
    static Map<World, DummyEntity> DUMMY_ENTITIES = new ConcurrentHashMap<>();
    static Map<World, Map<BlockPos, TempSnapshot>> TEMPERATURE_CACHE = new ConcurrentHashMap<>();
    static Map<World, Map<BlockPos, HearthSnapshot>> HEARTH_CACHE = new ConcurrentHashMap<>();

    private static final Map<TileEntity, Pair<CompoundNBT, Long>> BLOCK_ENTITY_DATA_CACHE = new MapMaker().weakKeys().makeMap();

    @SubscribeEvent
    public static void clearCachesOnUnload(WorldEvent.Unload event)
    {
        IWorld level = event.getWorld();
        DUMMY_PLAYERS.remove(level);
        DUMMY_ENTITIES.remove(level);
        TEMPERATURE_CACHE.remove(level);
        HEARTH_CACHE.remove(level);
        EntityTempManager.CAP_CACHE.removeIf(entity -> entity.level == level);
        ShearableFurManager.CAP_CACHE.removeIf(entity -> entity.level == level);
    }

    public static int getHeight(BlockPos pos, World level, Heightmap.Type heightmap)
    {
        int minHeight = 0;
        int maxHeight = level.getMaxBuildHeight();
        int seaLevel = level.getSeaLevel();
        // If chunk isn't loaded, return sea level
        if (!level.isLoaded(pos)) return seaLevel;

        IChunk chunk = getChunk(level, pos);
        if (chunk == null) return seaLevel;

        if (level.isClientSide())
        {
            int y = level.getMaxBuildHeight();
            BlockPos.Mutable mutable = pos.mutable();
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

    public static int getHeight(BlockPos pos, World level)
    {   return getHeight(pos, level, Heightmap.Type.MOTION_BLOCKING);
    }

    public static int getAverageHeight(BlockPos pos, World level, Heightmap.Type... heightmaps)
    {
        int totalHeight = 0;
        for (Heightmap.Type heightmap : heightmaps)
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

    public static boolean isInSublevel(World level, BlockPos pos)
    {
        if (CompatManager.isValkyrienSkiesLoaded())
        {   return CompatManager.Valkyrien.isInShipyard(level, pos);
        }
        return false;
    }

    /**
     * Gets the real position of the BlockPos, in world space, if it's part of a dynamic object
     */
    public static BlockPos sublevelToWorld(World level, BlockPos pos)
    {
        if (CompatManager.isValkyrienSkiesLoaded())
        {   return CompatManager.Valkyrien.transformShipToWorld(level, pos);
        }
        return pos;
    }
    public static BlockPos worldToSublevel(World level, BlockPos pos)
    {
        if (CompatManager.isValkyrienSkiesLoaded())
        {   return CompatManager.Valkyrien.transformWorldToShip(level, pos);
        }
        return pos;
    }

    /**
     * Gets the real position of the AABB, in world space, if it's part of a dynamic object
     */
    public static AxisAlignedBB sublevelToWorld(World level, AxisAlignedBB aabb)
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
    public static Collection<AxisAlignedBB> worldToSublevel(World level, AxisAlignedBB aabb)
    {
        Set<AxisAlignedBB> sublevelAreas = new HashSet<>();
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
    public static boolean canSeeSky(World level, BlockPos pos, int maxDistance)
    {
        IChunk chunk = getChunk(level, pos);
        if (chunk == null) return true;

        int maxY = Math.min(pos.getY() + maxDistance, level.getMaxBuildHeight());
        BlockPos.Mutable scanPos = pos.mutable();
        // Skip sublevel checking if no sublevels intersect the search area
        boolean intersectsSublevels = !worldToSublevel(level, new AxisAlignedBB(pos.getX(), pos.getY(), pos.getZ(), pos.getX(), maxY, pos.getZ())).isEmpty();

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
                VoxelShape shape = state.getShape(level, scanPos, ISelectionContext.empty());
                if (shape.equals(VoxelShapes.block()) || isFullSide(shape, Direction.UP))
                {   return false;
                }
            }
        }
        return true;
    }

    public static boolean isSpreadBlocked(IWorld level, BlockState state, BlockPos pos, Direction fromDir, Direction toDir)
    {   return getSpreadResult(level, state, pos, fromDir, toDir) != SpreadResult.SUCCESS;
    }

    /**
     * Checks if air can pass through the given block.
     * @param fromDir The direction the air is moving when it enters the block
     * @param toDir The direction the air is moving when it exits the block
     * @return Which side of the block stops the air, if any. Solid blocks always block entry.
     */
    public static SpreadResult getSpreadResult(IWorld level, BlockState state, BlockPos pos, Direction fromDir, Direction toDir)
    {
        Block block = state.getBlock();

        if (state.isAir() || ConfigSettings.THERMAL_SOURCE_SPREAD_WHITELIST.get().contains(block))
        {   return SpreadResult.SUCCESS;
        }
        if (ConfigSettings.THERMAL_SOURCE_SPREAD_BLACKLIST.get().contains(block)) return SpreadResult.ENTRY_BLOCKED;

        VoxelShape shape = state.getCollisionShape(level, pos, ISelectionContext.empty());
        if (shape.equals(VoxelShapes.block()) || isFullFace(shape, fromDir.getOpposite())) return SpreadResult.ENTRY_BLOCKED;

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
    public static IChunk getChunk(IWorld level, BlockPos pos)
    {   return getChunk(level, pos.getX() >> 4, pos.getZ() >> 4);
    }

    @Nullable
    public static IChunk getChunk(IWorld level, ChunkPos pos)
    {   return getChunk(level, pos.x, pos.z);
    }

    @Nullable
    public static IChunk getChunk(IWorld level, int chunkX, int chunkZ)
    {   return level.getChunkSource().getChunkNow(chunkX, chunkZ);
    }

    public static ChunkSection getChunkSection(IChunk chunk, int y)
    {   ChunkSection[] sections = chunk.getSections();

        return sections[CSMath.clamp(y >> 4, 0, sections.length - 1)];
    }

    public static Optional<Structure<?>> getStructureAt(World level, BlockPos pos)
    {
        pos = sublevelToWorld(level, pos);
        if (!(level instanceof ServerWorld) || !level.isLoaded(pos)) return Optional.empty();

        ServerWorld serverLevel = ((ServerWorld) level);
        StructureManager structureManager = serverLevel.structureFeatureManager();
        for (Map.Entry<Structure<?>, LongSet> entry : level.getChunk(pos).getAllReferences().entrySet())
        {
            Structure<?> structure = entry.getKey();
            StructureStart<?> start = structureManager.getStructureAt(pos, true, structure);
            if (start.isValid())
            {   return Optional.of(structure);
            }
        }
        return Optional.empty();
    }

    /**
     * Plays a sound for all tracking clients that follows the source entity around.<br>
     * Why this isn't in Vanilla Minecraft is beyond me
     * @param sound The SoundEvent to play
     * @param entity The entity to attach the sound to (all tracking entities will hear the sound)
     * @param volume The volume of the sound
     * @param pitch The pitch of the sound
     */
    public static void playEntitySound(SoundEvent sound, Entity entity, SoundCategory source, float volume, float pitch)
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
        IChunk chunk = WorldHelper.getChunk(entity.level, pos);
        if (chunk == null) return false;

        return entity.isInWater() || chunk.getBlockState(pos).getBlock() == Blocks.BUBBLE_COLUMN;
    }

    public static boolean isRainingAt(World level, BlockPos pos)
    {
        pos = sublevelToWorld(level, pos);
        return level.isRaining() && level.getBiomeManager().getBiome(pos).getPrecipitation() == Biome.RainType.RAIN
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
    public static void forBlocksInRay(Vector3d from, Vector3d to, World level, IChunk chunk, Long2ObjectOpenHashMap<BlockState> stateCache,
                                      BiConsumer<BlockState, BlockPos> rayTracer, int maxHits)
    {
        // Don't bother if the ray has no length
        if (!from.equals(to))
        {
            Vector3d ray = to.subtract(from);
            Vector3d normalRay = ray.normalize();
            BlockPos.Mutable pos = new BlockPos(from).mutable();
            IChunk workingChunk = chunk;

            // Iterate over every block-long segment of the ray
            for (int i = 0; i < ray.length(); i++)
            {
                // Get the position of the current segment
                Vector3d vec = from.add(normalRay.scale(i));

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
     * Overload for {@link #forBlocksInRay(Vector3d, Vector3d, World, IChunk, Long2ObjectOpenHashMap, BiConsumer, int)} with less bloated params
     */
    public static void forBlocksInRay(Vector3d from, Vector3d to, World level, BiConsumer<BlockState, BlockPos> rayTracer, int maxHits)
    {   forBlocksInRay(from, to, level, getChunk(level, new BlockPos(from)), new Long2ObjectOpenHashMap<>(), rayTracer, maxHits);
    }

    public static Entity raycastEntity(Vector3d from, Vector3d to, World level, Predicate<Entity> filter)
    {
        // Don't bother if the ray has no length
        if (!from.equals(to))
        {
            Vector3d ray = to.subtract(from);
            Vector3d normalRay = ray.normalize();
            BlockPos.Mutable pos = new BlockPos(from).mutable();

            // Iterate over every block-long segment of the ray
            for (int i = 0; i < ray.length(); i++)
            {
                // Get the position of the current segment
                Vector3d vec = from.add(normalRay.scale(i));

                // Skip if the position is the same as the last one
                if (new BlockPos(vec).equals(pos)) continue;
                pos.set(vec.x, vec.y, vec.z);

                // Return the first entity in the current block, or continue if there is none
                List<Entity> entities = getEntitiesOfClass(Entity.class, level, new AxisAlignedBB(pos), filter);
                if (!entities.isEmpty()) return entities.get(0);
            }
        }
        return null;
    }

    public static void spawnParticle(World world, IParticleData particle, double x, double y, double z,
                                     double xSpeed, double ySpeed, double zSpeed)
    {
        if (!world.isClientSide)
        {
            ParticleBatchMessage particles = new ParticleBatchMessage();
            particles.addParticle(particle, new ParticleBatchMessage.ParticlePlacement(x, y, z, xSpeed, ySpeed, zSpeed));
            ColdSweatPacketHandler.INSTANCE.send(PacketDistributor.TRACKING_CHUNK.with(() -> (Chunk) getChunk(world, (int) x >> 4, (int) z >> 4)), particles);
        }
        else
        {   world.addParticle(particle, x, y, z, xSpeed, ySpeed, zSpeed);
        }
    }

    public static void spawnParticleBatch(World level, IParticleData particle, AxisAlignedBB boundingBox, double count, double speed)
    {
        Vector3d position = boundingBox.getCenter();
        spawnParticleBatch(level, particle, position.x, position.y, position.z, boundingBox.getXsize() / 2, boundingBox.getYsize() / 2, boundingBox.getZsize() / 2, count, speed);
    }
    public static void spawnParticleBatch(World level, IParticleData particle, double x, double y, double z,
                                          double xSpread, double ySpread, double zSpread, double count, double speed)
    {
        Random rand = new Random();

        if (!level.isClientSide)
        {
            ParticleBatchMessage particles = new ParticleBatchMessage();
            for (int i = 0; i < count; i++)
            {
                Vector3d vec = new Vector3d(Math.random() - 0.5, Math.random() - 0.5, Math.random() - 0.5).normalize().scale(speed);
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
                Vector3d vec = new Vector3d(Math.random() - 0.5, Math.random() - 0.5, Math.random() - 0.5).normalize().scale(speed);
                level.addParticle(particle,
                        x + xSpread - rand.nextDouble() * (xSpread * 2),
                        y + ySpread - rand.nextDouble() * (ySpread * 2),
                        z + zSpread - rand.nextDouble() * (zSpread * 2), vec.x, vec.y, vec.z);
            }
        }
    }

    public static ItemEntity dropItem(World level, BlockPos pos, ItemStack stack)
    {   return dropItem(level, pos, stack, 6000);
    }

    public static ItemEntity dropItem(World level, BlockPos pos, ItemStack stack, int lifeTime)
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
    public static Vector3d getClosestPointOnEntity(LivingEntity entity, Vector3d pos)
    {
        double playerRadius = entity.getBbWidth() / 2;
        return new Vector3d(CSMath.clamp(pos.x, entity.getX() - playerRadius, entity.getX() + playerRadius),
                            CSMath.clamp(pos.y, entity.getY(), entity.getY() + entity.getBbHeight()),
                            CSMath.clamp(pos.z, entity.getZ() - playerRadius, entity.getZ() + playerRadius));
    }

    public static List<Entity> getEntities(World level, AxisAlignedBB aabb, Predicate<? super Entity> predicate)
    {
        List<Entity> entities = level.getEntities((Entity) null, aabb, predicate);
        for (AxisAlignedBB shipyardAABB : worldToSublevel(level, aabb))
        {   entities.addAll(level.getEntities((Entity) null, shipyardAABB, predicate));
        }
        return entities.stream().distinct().collect(Collectors.toList());
    }

    public static <T extends Entity> List<T> getEntitiesOfClass(Class<T> clazz, World level, AxisAlignedBB aabb, Predicate<? super Entity> predicate)
    {
        List<T> entities = level.getEntitiesOfClass(clazz, aabb, predicate);
        for (AxisAlignedBB shipyardAABB : worldToSublevel(level, aabb))
        {   entities.addAll(level.getEntitiesOfClass(clazz, shipyardAABB, predicate));
        }
        return entities.stream().distinct().collect(Collectors.toList());
    }

    /**
     * Merges the entity's server-side persistent data into the client-side persistent data
     * @param destination The player to send the data to. If null, sends to all tracking entities
     */
    public static void syncEntityForgeData(Entity entity, ServerPlayerEntity destination)
    {
        ColdSweatPacketHandler.INSTANCE.send(destination != null ? PacketDistributor.PLAYER.with(() -> destination)
                                                                 : PacketDistributor.TRACKING_ENTITY.with(() -> entity),
                                             new SyncForgeDataMessage(entity));
    }

    /**
     * Manually sends a block entity's update tag to tracking clients
     */
    public static void syncBlockEntityData(TileEntity te)
    {
        if (te.getLevel() == null || te.getLevel().isClientSide) return;

        IChunk ichunk = getChunk(te.getLevel(), te.getBlockPos());
        if (ichunk instanceof Chunk)
        {   ColdSweatPacketHandler.INSTANCE.send(PacketDistributor.TRACKING_CHUNK.with(() -> ((Chunk) ichunk)), new BlockDataUpdateMessage(te));
        }
    }

    /**
     * Allows the server world to be accessed if you only have a generic "Level" object<br>
     * ONLY USE ON THE SERVER THREAD
     * @return The server world
     */
    public static ServerWorld getServerLevel(World level)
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
    public static Pair<Double, Double> getBiomeTemperatureRange(IWorld level, Biome biome)
    {   return getBiomeTemperatureRange(level.registryAccess(), biome);
    }

    /**
     * Gets the min and max temperature of the biome.
     * @return A pair of the min and max temperature of the biome
     */
    public static Pair<Double, Double> getBiomeTemperatureRange(DynamicRegistries registryAccess, Biome biome)
    {
        double variance = 1 / Math.max(1, 2 + biome.getDownfall() * 2);
        double baseTemp = biome.getBaseTemperature();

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
    public static double getBiomeTemperature(IWorld level, Biome biome)
    {
        Pair<Double, Double> temps = getBiomeTemperatureRange(level, biome);
        return CSMath.blend(temps.getFirst(), temps.getSecond(), getTimeMultiplier(level), -1, 1);
    }

    public static double getTimeMultiplier(IWorld level)
    {
        if (level.dimensionType().hasCeiling())
        {   return 0;
        }

        final long dayLength = 24000L;
        long time = level.dimensionType().hasFixedTime()
                    ? CSMath.<OptionalLong>getField(level.dimensionType(), "field_236010_o_").getAsLong()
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

    public static double getWaterTemperatureDelta(World level, BlockPos pos)
    {
        pos = sublevelToWorld(level, pos);
        Biome biome = level.getBiome(pos);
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

    public static double getFreezingPoint(World level, BlockPos pos)
    {
        pos = sublevelToWorld(level, pos);
        Biome biome = level.getBiome(pos);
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
    public static double getRoughTemperatureAt(World level, BlockPos pos, int flags)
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
        Vector3d newPos = CSMath.getCenterPos(pos);
        dummy.setPos(newPos.x, newPos.y, newPos.z);
        // Get modifiers
        List<TempModifier> modifiers = new ArrayList<>(Temperature.getModifiers(dummy, Temperature.Trait.WORLD));

        // Get & store temperature
        double tempAt = Temperature.apply(0, dummy, Temperature.Trait.WORLD, modifiers, true);
        tempAt = applyHearthInsulation(level, pos, dummy, tempAt);
        snapshots.put(segment, new TempSnapshot(level.getGameTime(), tempAt));

        return tempAt;
    }

    public static double getRoughTemperatureAt(World level, BlockPos pos)
    {   return getRoughTemperatureAt(level, pos, 0);
    }

    /**
     * Gets the "raw" temperature for a block, ignoring distance and occlusion
     */
    public static double getBlockTemperature(World level, BlockState block)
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

    public static double getTemperatureAt(World level, BlockPos pos)
    {
        pos = sublevelToWorld(level, pos);
        DummyPlayer dummy = getDummyPlayer(level);
        // Move the dummy to the position being tested
        Vector3d newPos = CSMath.getCenterPos(pos);
        dummy.setPos(newPos.x, newPos.y, newPos.z);
        List<TempModifier> modifiers = new ArrayList<>(Temperature.getModifiers(dummy, Temperature.Trait.WORLD));

        double temp = Temperature.apply(0, dummy, Temperature.Trait.WORLD, modifiers, true);
        return applyHearthInsulation(level, pos, dummy, temp);
    }

    public static DummyPlayer getDummyPlayer(World level)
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

    public static DummyEntity getDummyEntity(World level)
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

    public Map<World, DummyPlayer> getDummyPlayers()
    {   return DUMMY_PLAYERS;
    }

    public Map<World, DummyEntity> getDummyEntities()
    {   return DUMMY_ENTITIES;
    }

    public Map<World, Map<BlockPos, TempSnapshot>> getWorldTempCache()
    {   return TEMPERATURE_CACHE;
    }

    public static boolean allAdjacentBlocksMatch(BlockPos pos, Predicate<BlockPos> predicate)
    {
        BlockPos.Mutable pos2 = pos.mutable();
        for (int i = 0; i < Direction.values().length; i++)
        {
            BlockPos offset = pos2.setWithOffset(pos, Direction.values()[i]);
            if (!predicate.test(offset)) return false;
        }
        return true;
    }

    public static BlockState waterlog(BlockState state, World level, BlockPos pos)
    {
        boolean waterAt = level.getFluidState(pos).getType() == Fluids.WATER;
        return state.setValue(BlockStateProperties.WATERLOGGED, waterAt);
    }

    public static boolean shouldFreeze(IWorld levelReader, BlockPos pos, boolean mustBeAtEdge)
    {
        if (pos.getY() >= 0 && pos.getY() < levelReader.getMaxBuildHeight()
        && levelReader instanceof ServerWorld)
        {
            ServerWorld serverLevel = (ServerWorld) levelReader;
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

    public static boolean shouldMelt(IWorld levelReader, BlockPos pos, boolean mustBeAtEdge)
    {
        if (pos.getY() >= 0 && pos.getY() < levelReader.getMaxBuildHeight()
        && levelReader instanceof ServerWorld)
        {
            ServerWorld serverLevel = (ServerWorld) levelReader;
            if (mustBeAtEdge && surroundedByBlock(levelReader, pos, Blocks.ICE))
            {   return false;
            }
            double temp = getRoughTemperatureAt(serverLevel, pos);
            double threshold = getFreezingPoint(serverLevel, pos);
            return temp > threshold;
        }
        return false;
    }

    public static boolean surroundedByBlock(IWorld level, BlockPos pos, Block block)
    {
        BlockPos.Mutable pos2 = pos.mutable();
        return level.getBlockState(pos2.setWithOffset(pos, Direction.NORTH)).is(block)
            && level.getBlockState(pos2.setWithOffset(pos, Direction.SOUTH)).is(block)
            && level.getBlockState(pos2.setWithOffset(pos, Direction.EAST)).is(block)
            && level.getBlockState(pos2.setWithOffset(pos, Direction.WEST)).is(block);
    }

    public static boolean surroundedByFluid(IWorld level, BlockPos pos, Fluid fluid)
    {
        BlockPos.Mutable pos2 = pos.mutable();
        return level.getBlockState(pos2.setWithOffset(pos, Direction.NORTH)).getFluidState().getType().isSame(fluid)
            && level.getBlockState(pos2.setWithOffset(pos, Direction.SOUTH)).getFluidState().getType().isSame(fluid)
            && level.getBlockState(pos2.setWithOffset(pos, Direction.EAST)).getFluidState().getType().isSame(fluid)
            && level.getBlockState(pos2.setWithOffset(pos, Direction.WEST)).getFluidState().getType().isSame(fluid);
    }

    public static boolean nextToSoulFire(IWorld level, BlockPos pos)
    {
        BlockPos.Mutable pos2 = pos.mutable();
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
    public static List<HearthBlockEntity> getHearthsAffectingPos(World level, BlockPos pos, int chunkRadius)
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
            IChunk ichunk = getChunk(level, chunkPos.x + x, chunkPos.z + z);
            if (!(ichunk instanceof Chunk)) continue;
            Chunk chunk = (Chunk) ichunk;

            for (BlockPos bePos : chunk.getBlockEntitiesPos())
            {
                TileEntity be = chunk.getBlockEntity(bePos);
                // Null entries are positions the hearth failed to spread to
                if (be instanceof HearthBlockEntity && ((HearthBlockEntity)be).getPathLookup().get(pos) != null)
                {   hearths.add(((HearthBlockEntity)be));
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
    public static double applyHearthInsulation(World level, BlockPos pos, LivingEntity dummy, double temp)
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

    public static List<BlockPos> getPositionsInAABB(AxisAlignedBB bb)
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

    public static CompoundNBT getFullData(TileEntity blockEntity)
    {
        long time = System.currentTimeMillis();
        Pair<CompoundNBT, Long> pair = BLOCK_ENTITY_DATA_CACHE.get(blockEntity);
        if (pair != null && time - pair.getSecond() < 1000)
        {   return pair.getFirst();
        }
        else
        {   CompoundNBT nbt = blockEntity.save(new CompoundNBT());
            BLOCK_ENTITY_DATA_CACHE.put(blockEntity, Pair.of(nbt, time));
            return nbt;
        }
    }

    public static class TempSnapshot
    {
        private final long timestamp;
        private final double temperature;

        public TempSnapshot(long timestamp, double temperature)
        {
            this.timestamp = timestamp;
            this.temperature = temperature;
        }

        public long timestamp()
        {   return timestamp;
        }
        public double temperature()
        {   return temperature;
        }

        @Override
        public boolean equals(Object obj)
        {
            if (obj == this) return true;
            if (obj == null) return false;
            return obj.getClass() == TempSnapshot.class
                && ((TempSnapshot) obj).timestamp == this.timestamp
                && ((TempSnapshot) obj).temperature == this.temperature;
        }
    }
    public static class HearthSnapshot
    {
        private final long timestamp;
        private final List<HearthBlockEntity> hearths;

        public HearthSnapshot(long timestamp, List<HearthBlockEntity> hearths)
        {   this.timestamp = timestamp;
            this.hearths = hearths;
        }

        public long timestamp()
        {   return timestamp;
        }
        public List<HearthBlockEntity> hearths()
        {   return hearths;
        }

        @Override
        public boolean equals(Object obj)
        {
            if (obj == this) return true;
            if (obj == null) return false;
            return obj.getClass() == HearthSnapshot.class
                && ((HearthSnapshot) obj).timestamp == this.timestamp
                && ((HearthSnapshot) obj).hearths == this.hearths;
        }
    }
}
