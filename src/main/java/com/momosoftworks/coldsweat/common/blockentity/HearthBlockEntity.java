package com.momosoftworks.coldsweat.common.blockentity;

import net.minecraft.core.HolderGetter;
import net.minecraft.network.RegistryFriendlyByteBuf;
import java.util.Optional;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import com.momosoftworks.coldsweat.util.item.ItemStackHelper;
import com.mojang.datafixers.util.Pair;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.event.vanilla.BlockStateChangedEvent;
import com.momosoftworks.coldsweat.api.registry.SpreadRuleRegistry;
import com.momosoftworks.coldsweat.api.spread_rule.SpreadContext;
import com.momosoftworks.coldsweat.api.spread_rule.SpreadRule;
import com.momosoftworks.coldsweat.api.temperature.modifier.ThermalSourceTempModifier;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.event.HearthDebugRenderer;
import com.momosoftworks.coldsweat.common.block.HearthBottomBlock;
import com.momosoftworks.coldsweat.common.block.SmokestackBlock;
import com.momosoftworks.coldsweat.common.capability.handler.EntityTempManager;
import com.momosoftworks.coldsweat.common.container.HearthContainer;
import com.momosoftworks.coldsweat.common.event.HearthSaveDataHandler;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.core.init.*;
import com.momosoftworks.coldsweat.core.network.message.HearthResetMessage;
import com.momosoftworks.coldsweat.data.codec.configuration.FuelData;
import com.momosoftworks.coldsweat.data.tag.ModFluidTags;
import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import com.momosoftworks.coldsweat.util.entity.DummyPlayer;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import com.momosoftworks.coldsweat.util.world.SpreadPath;
import com.momosoftworks.coldsweat.util.world.WorldHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.StreamSupport;

public class HearthBlockEntity extends RandomizableContainerBlockEntity implements WorldlyContainer
{
    // List of SpreadPaths, which determine where the Hearth is affecting and how it spreads through/around blocks
    List<SpreadPath> paths = new ArrayList<>(this.getMaxPaths());
    // Maps every occupied position to its live SpreadPath
    Map<BlockPos, SpreadPath> pathLookup = new HashMap<>(this.getMaxPaths());
    Map<BlockPos2D, SkylightCheck> seeSkyMap = new HashMap<>(this.getMaxPaths());

    List<MobEffectInstance> effects = new ArrayList<>();

    AtomicInteger coldFuel = new AtomicInteger();
    AtomicInteger hotFuel = new AtomicInteger();
    FuelFluidHandler fuelFluidHandler = new FuelFluidHandler();

    NonNullList<ItemStack> items = NonNullList.withSize(this.getContainerSize(), ItemStack.EMPTY);
    Pair<BlockPos, Identifier> levelPos = Pair.of(null, null);
    int x = 0;
    int y = 0;
    int z = 0;

    int lastHotFuel = 0;
    int lastColdFuel = 0;
    boolean isCoolingOn = false;
    boolean isHeatingOn = false;
    boolean usingHotFuel = false;
    boolean usingColdFuel = false;
    int warmupAmount = 0;

    boolean isEntityNearby = false;
    List<LivingEntity> entities = new ArrayList<>();
    int rebuildCooldown = 0;
    Set<BlockPos> queuedUpdates = new LinkedHashSet<>();
    public int ticksExisted = 0;

    boolean registeredLocation = false;

    boolean showParticles = true;
    int frozenPaths = 0;
    boolean spreading = true;
    int spreadIndex = 0;
    int partitionSize = 100;

    boolean hasSmokestack = false;
    Map<BlockPos, Direction> pipeEnds = new HashMap<>();

    static final Direction[] DIRECTIONS = Direction.values();

    static Method TICK_DOWN_EFFECT;
    static
    {
        try
        {   TICK_DOWN_EFFECT = ObfuscationReflectionHelper.findMethod(MobEffectInstance.class, "tickDownDuration");
            TICK_DOWN_EFFECT.setAccessible(true);
        }
        catch (Exception ignored) {}
    }

    public HearthBlockEntity(BlockEntityType type, BlockPos pos, BlockState state)
    {   super(type, pos, state);
        NeoForge.EVENT_BUS.addListener(this::onBlockUpdate);
    }

    public HearthBlockEntity(BlockPos pos, BlockState state)
    {   this(ModBlockEntities.HEARTH.get(), pos, state);
    }

    @SubscribeEvent
    public void onBlockUpdate(BlockStateChangedEvent event)
    {
        BlockPos pos = event.getPosition();
        Level level = event.getLevel();
        BlockState oldState = event.getOldState();
        BlockState newState = event.getNewState();
        if (oldState == null || newState == null) return;

        if (level == this.level
        && (this.seeSkyMap.containsKey(new BlockPos2D(pos.getX(), pos.getZ())) || pos.distSqr(this.getBlockPos()) < Math.pow(this.getMaxRange() + 1, 2))
        && !oldState.getCollisionShape(level, pos).equals(newState.getCollisionShape(level, pos)))
        {   this.sendBlockUpdate(pos);
        }
    }

    /**
     * Range of the Hearth starting from an exit point
     */
    public int getSpreadRange()
    {   return ConfigSettings.HEARTH_RANGE.get();
    }

    /**
     * Range of the Hearth starting from the Hearth's position
     */
    public int getMaxRange()
    {   return ConfigSettings.HEARTH_MAX_RANGE.get();
    }

    /**
     * The maximum volume of blocks the Hearth can spread to
     */
    public int getMaxPaths()
    {   return ConfigSettings.HEARTH_MAX_VOLUME.get();
    }

    /**
     * The maximum fuel the Hearth can hold
     */
    public int getMaxFuel()
    {   return 1000;
    }

    /**
     * The "warm-up" time for the Hearth to reach maximum insulation
     */
    public int getWarmupTime()
    {   return ConfigSettings.HEARTH_WARM_UP_TIME.get();
    }

    public int getWarmupAmount()
    {   return warmupAmount;
    }

    public int getInsulationLevel()
    {   if (this.getWarmupTime() <= 0) return this.getMaxInsulationLevel();
        return (int) CSMath.blend(1, this.getMaxInsulationLevel(), this.getWarmupAmount(), 0, this.getWarmupTime());
    }

    /**
     * @param temp The entity's temperature, excluding hearth insulation
     * @return The insulation this hearth would give to an entity at the given temperature
     */
    public Insulation getInsulationFor(double temp, double minTemp, double maxTemp)
    {
        int level = this.getInsulationLevel();
        if (!this.isSmartEnabled())
        {   return new Insulation(this.usingColdFuel ? level : 0, this.usingHotFuel ? level : 0);
        }
        return new Insulation(temp > maxTemp && this.getColdFuel() > 0 ? level : 0,
                              temp < minTemp && this.getHotFuel() > 0 ? level : 0);
    }

    protected Insulation getInsulationFor(LivingEntity entity)
    {
        return EntityTempManager.getTemperatureCap(entity).map(cap ->
        {
            double min = cap.getTrait(Temperature.Trait.FREEZING_POINT);
            double max = cap.getTrait(Temperature.Trait.BURNING_POINT);
            double temp = cap.getTrait(Temperature.Trait.WORLD);
            // Use the temperature from before hearth insulation was applied
            if (CSMath.betweenInclusive(temp, min, max))
            {
                Optional<ThermalSourceTempModifier> existingMod = Temperature.getModifier(entity, Temperature.Trait.WORLD, ThermalSourceTempModifier.class);
                if (existingMod.isPresent())
                {
                    double lastInput = existingMod.get().getLastInput(Temperature.Trait.WORLD);
                    double lastOutput = existingMod.get().getLastOutput(Temperature.Trait.WORLD);
                    if (!(lastInput == lastOutput && lastInput == 0))
                    {   temp = lastInput;
                    }
                }
            }
            return this.getInsulationFor(temp, min, max);
        }).orElse(Insulation.NONE);
    }

    /**
     * The maximum strength of the Warmth or Chill effect that the hearth can give
     */
    public int getMaxInsulationLevel()
    {   return ConfigSettings.HEARTH_MAX_INSULATION.get();
    }

    /**
     * This must be true for the hearth to calculate spreading
     */
    public boolean hasSmokestack()
    {   return true;
    }

    public boolean isSmartEnabled()
    {   return ConfigSettings.SMART_HEARTH.get();
    }

    public int getFuelDrainInterval()
    {   return ConfigSettings.HEARTH_FUEL_INTERVAL.get();
    }

    public boolean supportsHeating()
    {   return true;
    }
    public List<Direction> getHeatingSides()
    {   return Arrays.asList(Direction.EAST, Direction.SOUTH);
    }
    public boolean isHeatingSide(Direction side)
    {
        if (side == null) return false;
        Direction facing = this.getBlockState().getValue(HearthBottomBlock.FACING);
        Direction rotatedSide = CSMath.rotationToNorth(facing).rotate(side);
        return this.getHeatingSides().contains(rotatedSide);
    }

    public boolean supportsCooling()
    {   return true;
    }
    public List<Direction> getCoolingSides()
    {   return Arrays.asList(Direction.WEST, Direction.DOWN);
    }
    public boolean isCoolingSide(Direction side)
    {
        if (side == null) return false;
        Direction facing = this.getBlockState().getValue(HearthBottomBlock.FACING);
        Direction rotatedSide = CSMath.rotationToNorth(facing).rotate(side);
        return this.getCoolingSides().contains(rotatedSide);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container." + ColdSweat.MOD_ID + ".hearth");
    }

    @Override
    public Component getDisplayName()
    {   return this.getCustomName() != null ? this.getCustomName() : this.getDefaultName();
    }

    @Override
    protected NonNullList<ItemStack> getItems()
    {   return this.items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> itemsIn)
    {   this.items = itemsIn;
    }

    public static <T extends BlockEntity> void tickSelf(Level level, BlockPos pos, BlockState state, T te)
    {
        if (te instanceof HearthBlockEntity hearth)
        {   hearth.tick(level, pos);
        }
    }

    public void tick(Level level, BlockPos pos)
    {
        // Init the hearth upon first tick
        if (this.ticksExisted == 0)
        {   this.init();
        }

        // Easy access to clientside testList::stream
        boolean isClient = level.isClientSide();

        this.ticksExisted++;

        if (rebuildCooldown > 0) rebuildCooldown--;

        if (this.ticksExisted % 200 == 0)
        {   this.ensurePathSynchronization();
        }

        // Locate nearby entities
        if (this.level != null && this.ticksExisted % 20 == 0)
        {
            this.isEntityNearby = false;
            entities.clear();
            AABB searchArea = new AABB(WorldHelper.sublevelToWorld(level, pos)).inflate(this.getMaxRange());

            for (Entity entity : WorldHelper.getEntities(this.level, searchArea, EntityTempManager::isTemperatureEnabled))
            {
                if (entity instanceof LivingEntity living)
                {   this.entities.add(living);
                    this.isEntityNearby = true;
                }
            }
        }

        // Tick down the time for each effect
        this.tickPotionEffects();

        if (this.rebuildCooldown <= 0 && !this.queuedUpdates.isEmpty())
        {
            this.rebuildCooldown = 100;
            for (BlockPos updatedPos : this.queuedUpdates)
            {
                seeSkyMap.remove(new BlockPos2D(updatedPos.getX(), updatedPos.getZ()));

                SpreadPath path = this.pathLookup.get(updatedPos);
                if (path != null)
                {   // removePath/removePaths wake up whatever's adjacent to every freed position
                    this.removePaths(path.getChildrenRecursive());
                    this.removePath(path);
                }
                else
                {   // Not currently live — wake up whatever's adjacent so it reconsiders spreading here
                    this.wakeNeighbors(updatedPos);
                }
            }
            this.queuedUpdates.clear();
            if (isClient)
            {   // Pipes might have been added or removed
                this.traversePipes();
                HearthDebugRenderer.updatePaths(this);
            }
        }

        if (this.getColdFuel() > 0 || this.getHotFuel() > 0)
        {
            // Gradually increases insulation amount
            if (warmupAmount < this.getWarmupTime())
            {   warmupAmount++;
            }

            if ((this.usingColdFuel || this.usingHotFuel || (this.isSmartEnabled() && this.isEntityNearby)))
            {
                // Determine whether particles are enabled
                if (this.ticksExisted % 20 == 0)
                {
                    showParticles = isClient
                            && Minecraft.getInstance().options.particles().get() == ParticleStatus.ALL
                            && !HearthSaveDataHandler.DISABLED_HEARTHS.contains(levelPos);
                }

                if (paths.isEmpty())
                {   this.traversePipes();
                }

                // Mark as not spreading if all paths are frozen
                this.spreading = this.frozenPaths < paths.size();

                int pathCount = paths.size();
                // Spread to new blocks
                // Only tick paths every 20 ticks for hearths with one or fewer paths (prevents hearths that can't spread causing undue lag)
                if (this.spreading && (this.hasSmokestack && this.paths.size() > 1 || this.ticksExisted % 20 == 0))
                {   this.tickPaths();
                }
                if (isClient && spreading && paths.size() != pathCount)
                {   HearthDebugRenderer.updatePaths(this);
                    this.traversePipes();
                }

                // Give insulation to players
                if (!isClient && this.ticksExisted % 20 == 0)
                {
                    if (this.isSmartEnabled())
                    {   this.clearFuelUsage();
                    }
                    // Provide insulation to players & calculate fuel usage
                    for (int i = 0; i < entities.size(); i++)
                    {
                        LivingEntity entity = entities.get(i);
                        if (entity == null || entity instanceof DummyPlayer) continue;
                        BlockPos entityPos = WorldHelper.worldToSublevel(this.level, entity.blockPosition());
                        // Check if entity is in valid position & insulate
                        if (this.areaContainsEntity(entity) && !WorldHelper.canSeeSky(level, entityPos, 64))
                        {   this.insulateEntity(entity);
                        }
                    }
                }

                // Drain fuel
                if (!isClient)
                {   this.tickDrainFuel();
                }

                // Spawn air particles
                if (level.isClientSide())
                {   this.spawnRandomAirParticles();
                }
            }
        }
        // Periodically check for fuel input
        if (this.ticksExisted % 40 == 0)
        {   this.checkForFuel();
        }
        // Ensure correct block state
        if (!isClient)
        {   this.checkForStateChange();
        }
        // Update fuel
        if (!isClient && this.isFuelChanged())
        {   this.updateFuelState();
        }
        // Particles
        if (isClient)
        {   this.tickParticles();
        }
    }

    protected void ensureHasPaths()
    {
        if (this.paths.isEmpty())
        {   SpreadPath startPath = new SpreadPath(this.getBlockPos().above(1), Direction.UP);
            this.addPath(startPath);
        }
    }

    protected <T extends Comparable<T>> void ensureState(Property<T> property, T value)
    {
        BlockState state = this.getBlockState();
        if (state.hasProperty(property) && state.getValue(property) != value)
        {   this.level.setBlock(this.getBlockPos(), state.setValue(property, value), 2);
        }
    }

    public void checkForStateChange()
    {
        // Update state
        if (this.getBlockState().is(ModBlocks.HEARTH_BOTTOM))
        {
            this.ensureState(HearthBottomBlock.SMART, this.isSmartEnabled());
            this.ensureState(HearthBottomBlock.LIT, this.isUsingHotFuel());
            this.ensureState(HearthBottomBlock.FROSTED, this.getColdFuel() > 0);
            this.ensureState(HearthBottomBlock.HEATING, this.isHeatingOn);
            this.ensureState(HearthBottomBlock.COOLING, this.isCoolingOn);
        }
    }

    ChunkAccess workingChunk = null;
    SimpleChunkPos workingChunkPos = null;

    protected void tickPaths()
    {
        this.partitionSize = this.spreading ? CSMath.clamp(this.paths.size() / 3, 100, 1000)
                                             : CSMath.clamp(this.paths.size() / 20, 10, 100);

        // paths.size() can shrink below spreadIndex (e.g. after a large prune), which would otherwise
        // make the loop below never enter its body again, permanently stalling all spreading
        if (this.spreadIndex >= paths.size())
        {   this.spreadIndex = 0;
        }
        int index = this.spreadIndex;
        for (; this.spreadIndex < Math.min(paths.size(), index + partitionSize); this.spreadIndex++)
        {
            // This operation is really fast because it's an ArrayList
            SpreadPath spreadPath = paths.get(this.spreadIndex);
            // Don't try to spread if the path is frozen
            if (spreadPath.frozen)
            {   continue;
            }

            BlockPos pathPos = spreadPath.pos;
            int spX = spreadPath.x;
            int spY = spreadPath.y;
            int spZ = spreadPath.z;

            /*
             Try to spread to new blocks
             */

            if (this.paths.size() < this.getMaxPaths() && spreadPath.withinDistance(spreadPath.origin, this.getSpreadRange())
            && CSMath.withinCubeDistance(spreadPath.pos, this.getBlockPos(), this.getMaxRange()))
            {
                /*
                 Spreading algorithm
                 */
                BlockState state = this.getBlockStateAt(pathPos);

                // Build a map of what positions can see the sky
                BlockPos2D flatPos = new BlockPos2D(spX, spZ);
                SkylightCheck skylightCheck = seeSkyMap.get(flatPos);
                boolean canSeeSky;
                // Recomputes the cached check if the new path is lower than the skylight check and canSeeSky is true (there might be a roof at this lower position)
                // Or the new path is higher than the skylight check and canSeeSky is false (this higher position might be above the roof)
                if (skylightCheck == null || (skylightCheck.y < spY != skylightCheck.canSeeSky()))
                {   seeSkyMap.put(flatPos, new SkylightCheck(spY, canSeeSky = WorldHelper.canSeeSky(level, pathPos.above(), 64)));
                }
                else
                {   canSeeSky = skylightCheck.canSeeSky();
                }

                if (!canSeeSky || SpreadRuleRegistry.get(state).isTransferMedium())
                {
                    // Try to spread in every direction from the current position
                    for (int d = 0; d < DIRECTIONS.length; d++)
                    {
                        Direction direction = DIRECTIONS[d];

                        // Don't try to spread backwards
                        Direction pathDir = spreadPath.direction;
                        if (direction == pathDir.getOpposite()) continue;

                        BlockPos tryPos = pathPos.relative(direction);

                        // Check if this position isn't already occupied, and if it's spread-able
                        if (!pathLookup.containsKey(tryPos))
                        {
                            BlockState toState = this.getBlockStateAt(tryPos);
                            SpreadContext ctx = new SpreadContext(level, pathPos, state, tryPos, toState, spreadPath.direction, direction);

                            boolean toTransferMedium = SpreadRuleRegistry.get(toState).isTransferMedium();

                            // Add the new path to the list if air can enter the block from this side
                            if (SpreadRuleRegistry.get(state).canSpreadTo(ctx)
                            && (toTransferMedium || WorldHelper.getSpreadResult(level, toState, tryPos, direction, direction) != WorldHelper.SpreadResult.ENTRY_BLOCKED))
                            {   SpreadPath newPath = spreadPath.spreadTo(direction);
                                if (toTransferMedium)
                                {   newPath.setOrigin(newPath.pos);
                                }
                                this.addPath(newPath);
                            }
                        }
                    }
                }
                // Remove this path if it has skylight access
                else
                {   pathLookup.remove(pathPos);
                    int last = paths.size() - 1;
                    if (this.spreadIndex < last) paths.set(this.spreadIndex, paths.get(last));
                    paths.remove(last);
                    spreadIndex--;
                    continue;
                }
            }
            // Track frozen paths to know when the Hearth is done spreading
            spreadPath.frozen = true;
            this.frozenPaths++;
        }
    }

    protected void spawnRandomAirParticles()
    {
        if (this.level != null && this.level.isClientSide() && showParticles
        && !(Minecraft.getInstance().getDebugOverlay().showDebugScreen() && ConfigSettings.HEARTH_DEBUG.get()))
        {
            if (this.paths.isEmpty()) return;
            RandomSource random = this.level.getRandom();
            int count = Math.max(1, this.paths.size() / 100);
            for (int i = 0; i < count; i++)
            {
                SpreadPath path = this.paths.get(random.nextInt(this.paths.size()));
                if (path.pos.equals(this.getBlockPos().above())) continue;
                this.spawnAirParticle(path.x, path.y, path.z, random);
            }
        }
    }

    public void checkInputSignal()
    {
        if (!this.level.isClientSide() && !this.isSmartEnabled())
        {
            // Get signals
            boolean wasHeatingOn = this.isHeatingOn;
            boolean wasCoolingOn = this.isCoolingOn;
            this.isHeatingOn = this.hasHeatingSignal();
            this.isCoolingOn = this.hasCoolingSignal();
            // Calculate fuel usage
            this.usingColdFuel = this.hasSmokestack && this.isCoolingOn && this.getColdFuel() > 0;
            this.usingHotFuel = this.hasSmokestack && this.isHeatingOn && this.getHotFuel() > 0;
            // Update signals for client
            this.syncInputSignal(wasHeatingOn, wasCoolingOn);
        }
    }

    protected boolean hasCoolingSignal()
    {
        Direction facing = this.getBlockState().getValue(HearthBottomBlock.FACING);
        for (Direction side : this.getCoolingSides())
        {
            Direction rotatedSide = CSMath.rotationFromNorth(facing).rotate(side);
            if (this.level.hasSignal(this.getBlockPos().relative(rotatedSide), rotatedSide))
            {   return true;
            }
        }
        return false;
    }

    protected boolean hasHeatingSignal()
    {
        Direction facing = this.getBlockState().getValue(HearthBottomBlock.FACING);
        for (Direction side : this.getHeatingSides())
        {
            Direction rotatedSide = CSMath.rotationFromNorth(facing).rotate(side);
            if (this.level.hasSignal(this.getBlockPos().relative(rotatedSide), rotatedSide))
            {   return true;
            }
        }
        return false;
    }

    protected void syncInputSignal(boolean wasHeatingOn, boolean wasCoolingOn)
    {
        // Update signals for client
        if (this.level instanceof ServerLevel serverLevel && (wasHeatingOn != this.isHeatingOn || wasCoolingOn != this.isCoolingOn))
        {
            serverLevel.getChunkSource().blockChanged(this.getBlockPos());
        }
    }

    @Override
    public void setChanged()
    {
        super.setChanged();
        this.checkForItems();
    }

    /**
     * Called when the contents of any slot change
     */
    public void checkForItems()
    {   this.checkForFuel();
    }

    public void checkForFuel()
    {
        BlockPos pos = this.getBlockPos();
        ItemStack fuelStack = this.getItems().get(0);
        if (!fuelStack.isEmpty())
        {   // Potion items
            List<MobEffectInstance> itemEffects = CSMath.getIfNotNull(fuelStack.get(DataComponents.POTION_CONTENTS),
                                                                      potions -> StreamSupport.stream(potions.getAllEffects().spliterator(), true).toList(),
                                                                      new ArrayList<>());
            if (ConfigSettings.HEARTH_POTIONS_ENABLED.get()
            && !itemEffects.isEmpty() && !itemEffects.equals(effects)
            && itemEffects.stream().noneMatch(eff -> ConfigSettings.HEARTH_POTION_BLACKLIST.get(this.level.registryAccess()).contains(eff.getEffect())))
            {
                if (fuelStack.getItem() instanceof PotionItem)
                {   this.getItems().set(0, Items.GLASS_BOTTLE.getDefaultInstance());
                }
                else if (!ItemStackHelper.hasCraftingRemainder(fuelStack) || fuelStack.getCount() > 1)
                {   fuelStack.shrink(1);
                }
                else
                {   this.getItems().set(0, ItemStackHelper.getCraftingRemainder(fuelStack));
                }

                level.playSound(null, pos.getX(), pos.getY(), pos.getZ(), SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1, 1);
                effects.clear();
                // Convert to NBT and back again to create new instances of the effects (otherwise we would be ticking down the global instances)
                effects.addAll(itemEffects.stream().map(MobEffectInstance::new).toList());
                WorldHelper.syncBlockEntityData(this);
            }
            else if (fuelStack.is(Items.MILK_BUCKET) && !effects.isEmpty())
            {
                this.getItems().set(0, ItemStackHelper.getCraftingRemainder(fuelStack));
                level.playSound(null, pos.getX(), pos.getY(), pos.getZ(), SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1, 1);
                effects.clear();
                WorldHelper.syncBlockEntityData(this);
            }
            // Normal fuel items
            else
            {
                int itemFuel = getItemFuel(fuelStack);
                if (itemFuel != 0)
                {   this.storeFuel(fuelStack, itemFuel);
                }
            }
        }
    }

    protected boolean isFuelChanged()
    {
        return this.getColdFuel() != lastColdFuel || this.getHotFuel() != lastHotFuel;
    }

    protected void storeFuel(ItemStack stack, int amount)
    {
        int fuel = amount > 0 ? this.getHotFuel() : this.getColdFuel();
        if (fuel < this.getMaxFuel() - Math.abs(amount) * 0.75)
        {
            if (!ItemStackHelper.hasCraftingRemainder(stack) || stack.getCount() > 1)
            {   int consumeCount = Math.min((int) Math.floor((this.getMaxFuel() - fuel) / (double) Math.abs(amount)), stack.getCount());
                stack.shrink(consumeCount);
                addFuel(amount * consumeCount);
            }
            else
            {   this.setItem(0, ItemStackHelper.getCraftingRemainder(stack));
                addFuel(amount);
            }
        }
    }

    protected void drainFuel()
    {
        if (this.isUsingColdFuel())
        {   this.drainColdFuel(1, true);
        }
        if (this.isUsingHotFuel())
        {   this.drainHotFuel(1, true);
        }
    }

    protected void tickDrainFuel()
    {
        int fuelInterval = this.getFuelDrainInterval();
        if (fuelInterval > 0 && this.ticksExisted % fuelInterval == 0)
        {   this.drainFuel();
        }
    }

    protected void clearFuelUsage()
    {
        if (this.level == null || !this.level.isClientSide())
        {
            this.usingColdFuel = false;
            this.usingHotFuel = false;
        }
    }

    boolean insulateEntity(LivingEntity entity)
    {
        for (int i = 0; i < this.effects.size(); i++)
        {
            MobEffectInstance effect = this.effects.get(i);
            entity.addEffect(new MobEffectInstance(effect.getEffect(),
                                                   effect.getEffect() == MobEffects.NIGHT_VISION ? 399 : 119,
                                                   effect.getAmplifier(), effect.isAmbient(), effect.isVisible(), effect.showIcon()));
        }

        Insulation insulation = this.getInsulationFor(entity);
        if (insulation.cooling() > 0)
        {   entity.addEffect(new MobEffectInstance(ModEffects.FRIGIDNESS, 60, insulation.cooling() - 1, false, false, true));
        }
        if (insulation.heating() > 0)
        {   entity.addEffect(new MobEffectInstance(ModEffects.WARMTH, 60, insulation.heating() - 1, false, false, true));
        }
        // Smart hearths only use fuel types that are needed
        if (this.isSmartEnabled())
        {   this.usingColdFuel |= insulation.cooling() > 0;
            this.usingHotFuel |= insulation.heating() > 0;
        }
        return insulation.cooling() > 0 || insulation.heating() > 0;
    }

    protected void traversePipes()
    {
        if (this.hasSmokestack && this.level != null)
        {   this.pipeEnds.clear();
            this.ensureHasPaths();
            SpreadPath startPath = this.getPaths().get(0);
            traversePipesRecursive(startPath, this.getBlockStateAt(startPath.pos), new HashSet<>());
        }
    }

    protected void traversePipesRecursive(SpreadPath currentPath, BlockState state, Set<BlockPos> visited)
    {
        visited.add(currentPath.pos);
        SpreadRule fromRule = SpreadRuleRegistry.get(state);

        for (int d = 0; d < DIRECTIONS.length; d++)
        {
            Direction direction = DIRECTIONS[d];
            if (direction == currentPath.direction.getOpposite()) continue;

            BlockPos tryPos = currentPath.pos.relative(direction);
            if (visited.contains(tryPos) || !CSMath.withinCubeDistance(this.getBlockPos(), tryPos, this.getMaxRange())) continue;

            BlockState otherState = this.getBlockStateAt(tryPos);
            SpreadRule toRule = SpreadRuleRegistry.get(otherState);
            SpreadContext ctx = new SpreadContext(level, currentPath.pos, state, tryPos, otherState, currentPath.direction, direction);

            if (toRule.isTransferMedium() && fromRule.canSpreadTo(ctx))
            {   SpreadPath tryPath = currentPath.spreadTo(tryPos, direction);
                tryPath.setOrigin(tryPath.pos);
                traversePipesRecursive(tryPath, otherState, visited);
                this.addPath(tryPath);
            }
            else if (!WorldHelper.isSpreadBlocked(level, otherState, tryPos, direction, direction)
            && fromRule.canSpreadTo(ctx))
            {   this.pipeEnds.put(tryPos, direction.getOpposite());
            }
        }
    }

    protected void init()
    {
        this.registerLocation();
        this.checkForSmokestack();
        this.checkInputSignal();
        this.checkForItems();
        this.level.getLightEngine().checkBlock(this.getBlockPos());
    }

    @Override
    public void setRemoved()
    {   super.setRemoved();
        this.cleanup();
    }

    private void registerLocation()
    {
        if (!this.registeredLocation)
        {   levelPos = Pair.of(this.getBlockPos(), level.dimension().identifier());
            HearthSaveDataHandler.HEARTH_POSITIONS.add(levelPos);
            this.x = this.getBlockPos().getX();
            this.y = this.getBlockPos().getY();
            this.z = this.getBlockPos().getZ();
            this.registeredLocation = true;
        }
    }

    private void unregisterLocation()
    {
        if (this.registeredLocation)
        {   HearthSaveDataHandler.HEARTH_POSITIONS.remove(levelPos);
            this.registeredLocation = false;
        }
    }

    protected void tickPotionEffects()
    {
        if (!effects.isEmpty())
        {
            effects.removeIf(effect ->
            {
                try
                {   TICK_DOWN_EFFECT.invoke(effect);
                    if (effect.getDuration() <=0) return true;
                }
                catch (Exception ignored) {}
                return false;
            });
        }
    }

    public boolean areaContainsEntity(Entity entity)
    {
        AABB entityBB = entity.getBoundingBox().inflate(-0.1);
        if (entityBB.getSize() <= 1)
        {   entityBB = entityBB.inflate(0.5);
        }
        List<BlockPos> entityPositions = WorldHelper.getPositionsInAABB(entityBB);
        // Valkyrien & Sable compat; translates player's world coords to contraption space
        if (WorldHelper.isInSublevel(this.level, this.getBlockPos()))
        {   entityPositions = entityPositions.stream().map(p -> WorldHelper.worldToSublevel(level, p)).toList();
        }
        return this.areaContainsPos(entityPositions);
    }

    public boolean areaContainsPos(List<BlockPos> positions)
    {
        if (positions.isEmpty()) return false;
        for (int i = 0; i < positions.size(); i++)
        {
            BlockPos pos = positions.get(i);
            if (pathLookup.get(pos) != null)
            {   return true;
            }
        }
        return false;
    }

    public void resetPaths()
    {   // Reset cooldown
        this.rebuildCooldown = 100;

        // Clear paths & lookup
        this.paths.clear();
        this.pathLookup.clear();
        this.seeSkyMap.clear();
        this.pipeEnds.clear();

        // Un-freeze paths so areas can be re-checked
        this.frozenPaths = 0;
        this.spreading = true;

        // Tell client to reset paths too
        this.sendResetPacket();
        if (this.level.isClientSide())
        {   HearthDebugRenderer.updatePaths(this);
        }

        this.queuedUpdates.clear();
    }

    protected void ensurePathSynchronization()
    {
        int trackedLiveCount = 0;
        for (SpreadPath path : this.pathLookup.values())
        {   if (path != null)
        {   trackedLiveCount++;
        }
        }

        Map<BlockPos, SpreadPath> rebuilt = new HashMap<>(this.paths.size());
        int actualFrozen = 0;
        for (SpreadPath path : this.paths)
        {   rebuilt.put(path.pos, path);
            if (path.frozen)
            {   actualFrozen++;
            }
        }

        this.pathLookup = rebuilt;
        this.frozenPaths = actualFrozen;
    }

    public List<MobEffectInstance> getEffects()
    {   return effects;
    }

    public int getItemFuel(ItemStack item)
    {
        FuelData fuelData = ConfigHelper.getFirstOrNull(ConfigSettings.HEARTH_FUEL, item.getItem(), data -> data.test(item));
        return CSMath.getIfNotNull(fuelData, data -> data.fuel(item), 0);
    }

    public AtomicInteger getFuel(FuelType fuelType)
    {   return fuelType == FuelType.HOT ? this.hotFuel : this.coldFuel;
    }

    public int getHotFuel()
    {   return this.hotFuel.get();
    }

    public int getColdFuel()
    {   return this.coldFuel.get();
    }

    public boolean isUsingColdFuel()
    {   return this.usingColdFuel;
    }

    public boolean isUsingHotFuel()
    {   return this.usingHotFuel;
    }

    public FuelFluidHandler getFuelHandler()
    {   return this.fuelFluidHandler;
    }

    protected void addFuel(FuelType fuelType, int amount, boolean update)
    {
        AtomicInteger fuel = this.getFuel(fuelType);
        int oldAmount = fuel.get();
        fuel.set(CSMath.clamp(fuel.get() + amount, 0, this.getMaxFuel()));
        // Update
        if (oldAmount != fuel.get() && update)
        {   this.onFuelChanged(fuelType);
        }
    }

    protected void drainFuel(FuelType fuelType, int amount, boolean update)
    {
        AtomicInteger fuel = this.getFuel(fuelType);
        int oldAmount = fuel.get();
        fuel.set(CSMath.clamp(fuel.get() - amount, 0, this.getMaxFuel()));
        // Update
        if (oldAmount != fuel.get() && update)
        {   this.onFuelChanged(fuelType);
        }
    }

    protected void setFuel(FuelType fuelType, int amount, boolean update)
    {
        AtomicInteger fuel = this.getFuel(fuelType);
        int oldAmount = fuel.get();
        fuel.set(CSMath.clamp(amount, 0, this.getMaxFuel()));
        // Update
        if (oldAmount != amount && update)
        {   this.onFuelChanged(fuelType);
        }
    }

    protected void onFuelChanged(FuelType fuelType)
    {
        boolean nowEmpty = this.getFuel(fuelType).get() == 0;
        if (nowEmpty && this.level != null)
        {   this.level.playSound(null, this.getBlockPos(), this.getFuelDepleteSound(), SoundSource.BLOCKS, 1, (float) Math.random() * 0.2f + 0.9f);
        }
        this.updateFuelState();
        this.checkInputSignal();
    }

    public void addHotFuel(int amount, boolean update)
    {   this.addFuel(FuelType.HOT, amount, update);
    }
    public void addColdFuel(int amount, boolean update)
    {   this.addFuel(FuelType.COLD, amount, update);
    }

    public void drainHotFuel(int amount, boolean update)
    {   this.drainFuel(FuelType.HOT, amount, update);
    }
    public void drainColdFuel(int amount, boolean update)
    {   this.drainFuel(FuelType.COLD, amount, update);
    }

    public void setHotFuel(int amount, boolean update)
    {   this.setFuel(FuelType.HOT, amount, update);
    }
    public void setColdFuel(int amount, boolean update)
    {   this.setFuel(FuelType.COLD, amount, update);
    }

    /**
     * Negative numbers are cold, positive numbers are hot
     */
    public void addFuel(int amount)
    {   if (amount > 0)
        {   this.addHotFuel(amount, true);
        }
        else if (amount < 0)
        {   this.addColdFuel(Math.abs(amount), true);
        }
    }

    public void updateFuelState()
    {
        if (level != null && !level.isClientSide())
        {   WorldHelper.syncBlockEntityData(this);
            this.lastColdFuel = this.getColdFuel();
            this.lastHotFuel = this.getHotFuel();
        }
    }

    protected SoundEvent getFuelDepleteSound()
    {   return ModSounds.HEARTH_DEPLETE.value();
    }

    public boolean checkForSmokestack()
    {
        if (level == null) return false;

        BlockState aboveState = this.getBlockStateAt(this.getBlockPos().above());
        boolean hadSmokestack = this.hasSmokestack;
        this.hasSmokestack = aboveState.getBlock() instanceof SmokestackBlock;
        // A smokestack has been added
        if (this.hasSmokestack && !hadSmokestack)
        {   this.registerLocation();
            if (this.level.isClientSide())
            {   ClientOnlyHelper.addHearthPosition(this.getBlockPos());
            }
            this.getBlockState().updateNeighbourShapes(this.level, this.getBlockPos(), 3);
        }
        // A smokestack has been removed
        else if (!this.hasSmokestack && hadSmokestack)
        {
            this.resetPaths();
            this.unregisterLocation();
            if (this.level.isClientSide())
            {   ClientOnlyHelper.removeHearthPosition(this.getBlockPos());
            }
        }
        return this.hasSmokestack;
    }

    protected void tickParticles()
    {
        ParticleStatus status = Minecraft.getInstance().options.particles().get();
        if (!this.hasSmokestack() || status == ParticleStatus.MINIMAL) return;

        RandomSource rand = this.level.getRandom();
        for (Map.Entry<BlockPos, Direction> entry : this.pipeEnds.entrySet())
        {
            BlockPos pos = entry.getKey();
            Direction face = entry.getValue();
            if (this.usingColdFuel)
            {
                if (rand.nextDouble() < CSMath.blend(0, 0.2, this.getColdFuel(), 0, this.getMaxFuel()))
                {   double d0 = pos.getX() + 0.5 + face.getStepX() * 0.35;
                    double d1 = pos.getY() + 0.5 + face.getStepY() * 0.35;
                    double d2 = pos.getZ() + 0.5 + face.getStepZ() * 0.35;
                    double d3 = (rand.nextDouble() - 0.5) / 4;
                    double d4 = (rand.nextDouble() - 0.5) / 4;
                    double d5 = (rand.nextDouble() - 0.5) / 4;
                    level.addParticle(ModParticleTypes.SMOKESTACK_COLD.get(), d0 + d3, d1 + d4, d2 + d5, 0.0D, 0.04D, 0.0D);
                }
            }
            if (this.usingHotFuel)
            {
                if (rand.nextDouble() < CSMath.blend(0, 0.2, this.getHotFuel(), 0, this.getMaxFuel()))
                {   double d0 = pos.getX() + 0.5 + face.getStepX() * 0.35;
                    double d1 = pos.getY() + 0.5 + face.getStepY() * 0.35;
                    double d2 = pos.getZ() + 0.5 + face.getStepZ() * 0.35;
                    double d3 = (rand.nextDouble() - 0.5) / 4;
                    double d4 = (rand.nextDouble() - 0.5) / 4;
                    double d5 = (rand.nextDouble() - 0.5) / 4;
                    SimpleParticleType particle = ModParticleTypes.SMOKESTACK_WARM.get();
                    level.addParticle(particle, d0 + d3, d1 + d4, d2 + d5, 0.0D, 0.0D, 0.0D);
                }
            }
        }
    }

    @Nullable
    public ParticleOptions getAirParticle()
    {
        List<ParticleOptions> options = new ArrayList<>();
        if (this.usingColdFuel)
        {   options.add(ModParticleTypes.COLD_AIR.get());
        }
        if (this.usingHotFuel)
        {   options.add(ModParticleTypes.WARM_AIR.get());
        }
        if (options.isEmpty()) return null;
        return options.get(this.level.getRandom().nextInt(options.size()));
    }

    public void spawnAirParticle(int x, int y, int z, RandomSource rand)
    {
        ParticleStatus status = Minecraft.getInstance().options.particles().get();
        if (status != ParticleStatus.ALL)
        {   return;
        }
        double particleChance = CSMath.blend(0.2f, 0.04f, this.pathLookup.size(), 0, this.getMaxPaths());
        if (rand.nextFloat() > particleChance) return;

        float xr = rand.nextFloat();
        float yr = rand.nextFloat();
        float zr = rand.nextFloat();
        float xm = rand.nextFloat() / 20 - 0.025f;
        float zm = rand.nextFloat() / 20 - 0.025f;

        ParticleOptions particle = this.getAirParticle();
        if (particle == null) return;
        level.addParticle(particle, false, false, x + xr, y + yr, z + zr, xm, 0, zm);
    }

    @Override
    public int getContainerSize()
    {   return 1;
    }

    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer)
    {   buffer.writeBlockPos(this.getBlockPos());
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory playerInv)
    {   return new HearthContainer(id, playerInv, this);
    }

    @Override
    public void loadAdditional(ValueInput input)
    {   super.loadAdditional(input);
        this.items = NonNullList.withSize(this.getContainerSize(), ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, this.items);
        this.loadEffects(input);
        if (!this.loadFuelOld(input)) // Legacy handler for old FluidStack fuel storage
        {   this.coldFuel.set(input.getIntOr("ColdFuel", 0));
            this.hotFuel.set(input.getIntOr("HotFuel", 0));
        }
        this.warmupAmount = input.getIntOr("InsulationLevel", 0);
    }

    private boolean loadFuelOld(ValueInput input)
    {
        Optional<FluidStack> oldColdFuel = input.getInt("ColdFuel").isPresent() ? Optional.empty() : input.read("ColdFuel", FluidStack.OPTIONAL_CODEC);
        Optional<FluidStack> oldHotFuel = input.getInt("HotFuel").isPresent() ? Optional.empty() : input.read("HotFuel", FluidStack.OPTIONAL_CODEC);
        if (oldColdFuel.isPresent() || oldHotFuel.isPresent())
        {   this.coldFuel.set(oldColdFuel.map(FluidStack::getAmount).orElse(0));
            this.hotFuel.set(oldHotFuel.map(FluidStack::getAmount).orElse(0));
            return true;
        }
        return false;
    }

    @Override
    public void saveAdditional(ValueOutput output)
    {   super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, this.items);
        saveEffects(output);
        output.putInt("ColdFuel", this.getColdFuel());
        output.putInt("HotFuel", this.getHotFuel());
        output.putInt("InsulationLevel", this.warmupAmount);
    }

    void saveEffects(ValueOutput output)
    {
        if (!this.effects.isEmpty())
        {   output.store("Effects", MobEffectInstance.CODEC.listOf(), this.effects);
        }
    }

    void loadEffects(ValueInput input)
    {   this.effects.clear();
        input.read("Effects", MobEffectInstance.CODEC.listOf()).ifPresent(this.effects::addAll);
    }

    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registries)
    {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        output.putInt("HotFuel",  this.getHotFuel());
        output.putInt("ColdFuel", this.getColdFuel());
        output.putBoolean("ShouldUseColdFuel", this.usingColdFuel);
        output.putBoolean("ShouldUseHotFuel", this.usingHotFuel);
        output.putInt("InsulationLevel", warmupAmount);
        output.putBoolean("IsCooling", this.isCoolingOn);
        output.putBoolean("IsHeating", this.isHeatingOn);
        output.putBoolean("HasSmokestack", this.hasSmokestack);
        this.saveEffects(output);

        return output.buildResult();
    }

    @Override
    public void handleUpdateTag(ValueInput input)
    {   this.setHotFuel(input.getIntOr("HotFuel", 0), false);
        this.setColdFuel(input.getIntOr("ColdFuel", 0), false);
        this.usingColdFuel = input.getBooleanOr("ShouldUseColdFuel", false);
        this.usingHotFuel = input.getBooleanOr("ShouldUseHotFuel", false);
        this.warmupAmount = input.getIntOr("InsulationLevel", 0);
        this.isCoolingOn = input.getBooleanOr("IsCooling", false);
        this.isHeatingOn = input.getBooleanOr("IsHeating", false);
        this.hasSmokestack = input.getBooleanOr("HasSmokestack", false);
        this.loadEffects(input);
    }

    @Override
    public void onDataPacket(Connection net, ValueInput input)
    {   this.handleUpdateTag(input);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket()
    {   return ClientboundBlockEntityDataPacket.create(this);
    }

    public void addPath(SpreadPath path)
    {
        if (pathLookup.putIfAbsent(path.pos, path) == null)
        {   paths.add(path);
        }
    }

    public void addPaths(Collection<SpreadPath> newPaths)
    {   paths.addAll(newPaths);
    }

    public void removePath(SpreadPath path)
    {   pathLookup.remove(path.pos);
        paths.remove(path);
        if (path.frozen)
        {   this.frozenPaths--;
        }
        this.wakeNeighbors(path.pos);
    }

    public void removePaths(Collection<SpreadPath> removePaths)
    {
        Set<SpreadPath> toRemove = removePaths instanceof Set<SpreadPath> set ? set : new HashSet<>(removePaths);
        for (SpreadPath path : toRemove)
        {   pathLookup.remove(path.pos);
            if (path.frozen) this.frozenPaths--;
        }
        paths.removeAll(toRemove); // now O(n + m) instead of O(n*m)
        for (SpreadPath path : toRemove)
        {   this.wakeNeighbors(path.pos);
        }
    }

    protected void wakeNeighbors(BlockPos pos)
    {
        for (Direction dir : DIRECTIONS)
        {
            BlockPos neighborPos = pos.relative(dir);
            SpreadPath neighbor = this.pathLookup.get(neighborPos);
            if (neighbor != null && neighbor.frozen)
            {   neighbor.frozen = false;
                this.frozenPaths--;
            }
        }
    }

    public void sendResetPacket()
    {
        if (level instanceof ServerLevel serverLevel)
        {   PacketDistributor.sendToPlayersTrackingChunk(serverLevel, new ChunkPos(x >> 4, z >> 4), new HearthResetMessage(this.getBlockPos()));
        }
    }

    public void sendBlockUpdate(BlockPos pos)
    {   this.queuedUpdates.add(pos);
    }

    protected void cleanup()
    {
        HearthSaveDataHandler.HEARTH_POSITIONS.remove(Pair.of(this.getBlockPos(), this.getLevel().dimension().identifier()));
        NeoForge.EVENT_BUS.unregister(this);
        if (this.level.isClientSide())
        {   ClientOnlyHelper.removeHearthPosition(this.getBlockPos());
        }
    }

    public Map<BlockPos, SpreadPath> getPathLookup()
    {   return this.pathLookup;
    }

    public List<SpreadPath> getPaths()
    {   return this.paths;
    }

    public boolean isSpreading()
    {   return this.spreading;
    }

    public boolean isCoolingOn()
    {   return this.isCoolingOn;
    }

    public boolean isHeatingOn()
    {   return this.isHeatingOn;
    }

    public void setCooling(boolean isPowered)
    {   this.isCoolingOn = isPowered;
    }

    public void setHeating(boolean isPowered)
    {   this.isHeatingOn = isPowered;
    }

    public Map<BlockPos, Direction> getPipeEnds()
    {   return this.pipeEnds;
    }

    @Override
    public int[] getSlotsForFace(Direction side)
    {   return new int[]{0};
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction pDirection)
    {   return getItemFuel(stack) != 0;
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction direction)
    {   return true;
    }

    public enum FuelType
    {
        COLD(0),
        HOT(1);

        private final int tankIndex;

        FuelType(int tankIndex)
        {   this.tankIndex = tankIndex;
        }

        public int getTankIndex()
        {   return tankIndex;
        }

        public Fluid getFluid()
        {   return this == COLD ? ModFluids.SLUSH.value() : Fluids.LAVA;
        }

        public TagKey<Fluid> getValidFluidTag()
        {   return this == COLD ? ModFluidTags.COLD : ModFluidTags.HOT;
        }

        public static FuelType byIndex(int index)
        {
            for (FuelType type : values())
            {
                if (type.getTankIndex() == index)
                {   return type;
                }
            }
            return null;
        }

        public static boolean isValidFluid(Fluid fluid)
        {
            for (FuelType fuelType : values())
            {   if (fluid.defaultFluidState().is(fuelType.getValidFluidTag())) return true;
            }
            return false;
        }
    }

    public class FuelFluidHandler extends SnapshotJournal<int[]> implements ResourceHandler<FluidResource>
    {
        @Override
        public int size()
        {   return 2;
        }

        @Override
        public FluidResource getResource(int index)
        {
            FuelType fuelType = FuelType.byIndex(index);
            if (fuelType == null || HearthBlockEntity.this.getFuel(fuelType).get() == 0) return FluidResource.EMPTY;
            return FluidResource.of(fuelType.getFluid());
        }

        @Override
        public long getAmountAsLong(int index)
        {
            FuelType fuelType = FuelType.byIndex(index);
            return fuelType == null ? 0 : HearthBlockEntity.this.getFuel(fuelType).get();
        }

        @Override
        public long getCapacityAsLong(int index, FluidResource resource)
        {   return HearthBlockEntity.this.getMaxFuel();
        }

        @Override
        public boolean isValid(int index, FluidResource resource)
        {
            FuelType fuelType = FuelType.byIndex(index);
            return fuelType != null && !resource.isEmpty() && resource.getFluid().defaultFluidState().is(fuelType.getValidFluidTag());
        }

        @Override
        public int insert(int index, FluidResource resource, int amount, TransactionContext transaction)
        {
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (!this.isValid(index, resource)) return 0;
            FuelType fuelType = FuelType.byIndex(index);

            int space = HearthBlockEntity.this.getMaxFuel() - HearthBlockEntity.this.getFuel(fuelType).get();
            int fillAmount = Math.min(space, amount);
            if (fillAmount <= 0) return 0;

            this.updateSnapshots(transaction);
            HearthBlockEntity.this.addFuel(fuelType, fillAmount, false);
            return fillAmount;
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext transaction)
        {   return 0;
        }

        @Override
        protected int[] createSnapshot()
        {   return new int[] { HearthBlockEntity.this.getColdFuel(), HearthBlockEntity.this.getHotFuel() };
        }

        @Override
        protected void revertToSnapshot(int[] snapshot)
        {
            HearthBlockEntity.this.setColdFuel(snapshot[0], false);
            HearthBlockEntity.this.setHotFuel(snapshot[1], false);
        }

        @Override
        protected void onRootCommit(int[] originalState)
        {
            if (originalState[0] != HearthBlockEntity.this.getColdFuel())
            {   HearthBlockEntity.this.onFuelChanged(FuelType.COLD);
            }
            if (originalState[1] != HearthBlockEntity.this.getHotFuel())
            {   HearthBlockEntity.this.onFuelChanged(FuelType.HOT);
            }
        }
    }

    protected BlockState getBlockStateAt(BlockPos pos)
    {
        SimpleChunkPos chunkPos = new SimpleChunkPos(pos);
        if (workingChunk == null || workingChunkPos == null || !workingChunkPos.equals(chunkPos))
        {   workingChunk = WorldHelper.getChunk(level, pos);
            workingChunkPos = chunkPos;
        }
        if (workingChunk == null) return level.getBlockState(pos); // Fallback if chunk is still null
        return workingChunk.getBlockState(pos);
    }

    protected record SimpleChunkPos(int x, int z)
    {
        public SimpleChunkPos(BlockPos pos)
        {   this(pos.getX() >> 4, pos.getZ() >> 4);
        }
    }
    protected record BlockPos2D(int x, int z) {}
    protected record SkylightCheck(int y, boolean canSeeSky) {}

    /**
     * Strengths of the Frigidness and Warmth effects given by a hearth
     */
    public record Insulation(int cooling, int heating)
    {   public static final Insulation NONE = new Insulation(0, 0);
    }
}