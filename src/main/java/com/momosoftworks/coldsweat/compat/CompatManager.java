package com.momosoftworks.coldsweat.compat;

import blusunrize.immersiveengineering.api.tool.ExternalHeaterHandler;
import com.blackgear.cavesandcliffs.common.entity.GoatEntity;
import com.blackgear.cavesandcliffs.core.registries.entity.CCBEntityTypes;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.event.core.init.FetchSeasonsModsEvent;
import com.momosoftworks.coldsweat.common.event.ProcessEquipmentInsulation;
import com.momosoftworks.coldsweat.common.blockentity.HearthBlockEntity;
import com.momosoftworks.coldsweat.common.capability.handler.ShearableFurManager;
import com.momosoftworks.coldsweat.common.item.ThermometerItem;
import com.momosoftworks.coldsweat.compat.curios.EquipableCurio;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.core.init.BlockInit;
import com.momosoftworks.coldsweat.util.registries.ModBlocks;
import com.momosoftworks.coldsweat.util.registries.ModItems;
import com.simibubi.create.content.contraptions.base.IRotate;
import com.simibubi.create.content.contraptions.components.fan.IAirCurrentSource;
import com.simibubi.create.content.contraptions.components.structureMovement.BlockMovementChecks;
import com.simibubi.create.content.contraptions.fluids.pipes.EncasedPipeBlock;
import com.simibubi.create.content.contraptions.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.contraptions.fluids.pipes.GlassFluidPipeBlock;
import com.simibubi.create.content.contraptions.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.foundation.ponder.PonderRegistry;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Direction;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.vector.Vector3d;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.moddiscovery.ModFileInfo;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.joml.Matrix4dc;
import org.joml.primitives.AABBd;
import org.valkyrienskies.core.api.Ship;
import org.valkyrienskies.core.game.ChunkClaim;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.util.VectorConversionsMCKt;
import sereneseasons.season.SeasonHooks;
import top.theillusivec4.curios.api.CuriosCapability;
import top.theillusivec4.curios.api.event.CurioChangeEvent;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.common.capability.CurioItemCapability;
import top.theillusivec4.curios.common.capability.ItemizedCurioCapability;

import java.util.*;
import java.util.stream.Collectors;

@Mod.EventBusSubscriber
public class CompatManager
{
    private static final boolean BOP_LOADED = modLoaded("biomesoplenty");
    private static final boolean SERENE_SEASONS_LOADED = modLoaded("sereneseasons");
    private static final boolean CURIOS_LOADED = modLoaded("curios");
    private static final boolean SPIRIT_LOADED = modLoaded("spirit");
    private static final boolean BYG_LOADED = modLoaded("byg");
    private static final boolean CREATE_LOADED = modLoaded("create", "v0.3.2");
    private static final boolean ATMOSPHERIC_LOADED = modLoaded("atmospheric");
    private static final boolean ENVIRONMENTAL_LOADED = modLoaded("environmental");
    private static final boolean TERRALITH_LOADED = modLoaded("terralith");
    private static final boolean WEATHER_LOADED = modLoaded("weather2");
    private static final boolean WYTHERS_LOADED = modLoaded("wwoo");
    private static final boolean BETTER_WEATHER_LOADED = modLoaded("betterweather");
    private static final boolean CAVES_AND_CLIFFS_LOADED = modLoaded("cavesandcliffs");
    private static final boolean TOOLTIPS_LOADED = modLoaded("legendarytooltips");
    private static final boolean PRIMAL_WINTER_LOADED = modLoaded("primalwinter");
    private static final boolean THIRST_LOADED = modLoaded("thirst", "1.16.5-1.3.8");
    private static final boolean ICEBERG_LOADED = modLoaded("iceberg");
    private static final boolean SPOILED_LOADED = modLoaded("spoiled");
    private static final boolean SUPPLEMENTARIES_LOADED = modLoaded("supplementaries");
    private static final boolean VALKYRIEN_SKIES_LOADED = modLoaded("valkyrienskies");
    private static final boolean TOUGH_AS_NAILS_LOADED = modLoaded("toughasnails");
    private static final boolean TWILIGHT_FOREST_LOADED = modLoaded("twilightforest");
    private static final boolean AETHER_LOADED = modLoaded("aether");
    private static final boolean IMMERSIVE_ENGINEERING_LOADED = modLoaded("immersiveengineering");

    private static final List<String> SEASONS_MODS = new ArrayList<>();

    public static boolean modLoaded(String modID, String minVersion, String maxVersion)
    {
        List<String> disabledMods = ConfigSettings.DISABLED_MOD_COMPAT.get();
        if (disabledMods.contains(modID))
        {   return false;
        }
        ModFileInfo mod = FMLLoader.getLoadingModList().getModFileById(modID);
        if (mod == null)
        {   return false;
        }
        ArtifactVersion version = mod.getMods().get(0).getVersion();

        if (!minVersion.isEmpty() && version.compareTo(new DefaultArtifactVersion(minVersion)) < 0)
        {
            ColdSweat.LOGGER.error("Cold Sweat requires {} {} or higher for compat to be enabled! (found {})", modID, minVersion, version);
            return false;
        }
        if (!maxVersion.isEmpty() && version.compareTo(new DefaultArtifactVersion(maxVersion)) > 0)
        {
            ColdSweat.LOGGER.error("Cold Sweat requires {} {} or lower for compat to be enabled! (found {})", modID, maxVersion, version);
            return false;
        }
        else return true;
    }

    public static boolean modLoaded(String modID, String minVersion)
    {   return modLoaded(modID, minVersion, "");
    }

    public static boolean modLoaded(String modID)
    {   return modLoaded(modID, "");
    }

    private static List<String> fetchSeasonsMods()
    {
        if (SEASONS_MODS.isEmpty())
        {
            FetchSeasonsModsEvent event = new FetchSeasonsModsEvent();
            if (SERENE_SEASONS_LOADED)
            {   event.addSeasonsMod("sereneseasons");
            }
            MinecraftForge.EVENT_BUS.post(event);
            SEASONS_MODS.addAll(event.getSeasonsMods());
        }
        return SEASONS_MODS;
    }

    public static List<String> getSeasonsMods()
    {   return fetchSeasonsMods();
    }

    public static boolean isBiomesOPlentyLoaded()
    {   return BOP_LOADED;
    }
    public static boolean isSereneSeasonsLoaded()
    {   return SERENE_SEASONS_LOADED;
    }
    public static boolean isCuriosLoaded()
    {   return CURIOS_LOADED;
    }
    public static boolean isSpiritLoaded()
    {   return SPIRIT_LOADED;
    }
    public static boolean isBiomesYoullGoLoaded()
    {   return BYG_LOADED;
    }
    public static boolean isCreateLoaded()
    {   return CREATE_LOADED;
    }
    public static boolean isAtmosphericLoaded()
    {   return ATMOSPHERIC_LOADED;
    }
    public static boolean isEnvironmentalLoaded()
    {   return ENVIRONMENTAL_LOADED;
    }
    public static boolean isTerralithLoaded()
    {   return TERRALITH_LOADED;
    }
    public static boolean isWeather2Loaded()
    {   return WEATHER_LOADED;
    }
    public static boolean isWythersLoaded()
    {   return WYTHERS_LOADED;
    }
    public static boolean isBetterWeatherLoaded()
    {   return BETTER_WEATHER_LOADED;
    }
    public static boolean isCavesAndCliffsLoaded()
    {   return CAVES_AND_CLIFFS_LOADED;
    }
    public static boolean isLegendaryTooltipsLoaded()
    {   return TOOLTIPS_LOADED;
    }
    public static boolean isPrimalWinterLoaded()
    {   return PRIMAL_WINTER_LOADED;
    }
    public static boolean isThirstLoaded()
    {   return THIRST_LOADED;
    }
    public static boolean isIcebergLoaded()
    {   return ICEBERG_LOADED;
    }
    public static boolean isSpoiledLoaded()
    {   return SPOILED_LOADED;
    }
    public static boolean isSupplementariesLoaded()
    {   return SUPPLEMENTARIES_LOADED;
    }
    public static boolean isValkyrienSkiesLoaded()
    {   return VALKYRIEN_SKIES_LOADED;
    }
    /**
     * @return True if any loaded mod implements "sublevels" (movable block structures, i.e. Valkyrien Skies ships)
     */
    public static boolean isSublevelCompatLoaded()
    {   return VALKYRIEN_SKIES_LOADED;
    }
    public static boolean isToughAsNailsLoaded()
    {   return TOUGH_AS_NAILS_LOADED;
    }
    public static boolean isTwilightForestLoaded()
    {   return TWILIGHT_FOREST_LOADED;
    }
    public static boolean isAetherLoaded()
    {   return AETHER_LOADED;
    }
    public static boolean isImmersiveEngineeringLoaded()
    {   return IMMERSIVE_ENGINEERING_LOADED;
    }

    public static abstract class Curios
    {
        public static boolean hasCurio(PlayerEntity player, Item curio)
        {   return CURIOS_LOADED && getCurios(player).stream().map(ItemStack::getItem).anyMatch(item -> item == curio);
        }

        public static List<ItemStack> getCurios(LivingEntity entity)
        {
            if (!CURIOS_LOADED) return new ArrayList<>();
            return entity.getCapability(CuriosCapability.INVENTORY)
                         .map(handler -> handler.getCurios().values()).map(handlers -> handlers.stream()
                     .map(ICurioStacksHandler::getStacks)
                         .map(stacks ->
                         {
                             List<ItemStack> list = new ArrayList<>();
                             for (int i = 0; i < stacks.getSlots(); i++)
                             {   list.add(stacks.getStackInSlot(i));
                             }
                             return list;
                         }).flatMap(List::stream).collect(Collectors.toList())).orElse(new ArrayList<>());
        }
    }

    public static abstract class Create
    {
        public static boolean isFluidPipe(BlockState state)
        {
            return CompatManager.isCreateLoaded()
                && (state.getBlock() instanceof FluidPipeBlock
                 || state.getBlock() instanceof GlassFluidPipeBlock
                 || state.getBlock() instanceof EncasedPipeBlock);
        }

        /**
         * @return The heat of the active Create heater (i.e. a fueled blaze burner) at this position, or 0 if there isn't one
         */
        public static int getHeaterLevel(World level, BlockPos pos)
        {
            if (!CompatManager.isCreateLoaded()) return 0;
            BlazeBurnerBlock.HeatLevel heat = BlazeBurnerBlock.getHeatLevelOf(level.getBlockState(pos));
            return heat == BlazeBurnerBlock.HeatLevel.SEETHING ? 2
                 : heat.isAtLeast(BlazeBurnerBlock.HeatLevel.FADING) ? 1
                 : 0;
        }

        /**
         * @return The strength of the Create fan blowing into this position from the given side, or 0 if there isn't one
         */
        public static int getFanLevel(World level, BlockPos pos, Direction side)
        {
            if (!CompatManager.isCreateLoaded()) return 0;
            TileEntity te = level.getBlockEntity(pos.relative(side));
            if (!(te instanceof IAirCurrentSource)) return 0;
            IAirCurrentSource fan = (IAirCurrentSource) te;
            if (fan.getAirFlowDirection() != side.getOpposite()) return 0;
            IRotate.SpeedLevel speed = IRotate.SpeedLevel.of(fan.getSpeed());
            return speed == IRotate.SpeedLevel.FAST ? 2
                 : speed == IRotate.SpeedLevel.MEDIUM ? 1
                 : 0;
        }
    }

    public static abstract class SereneSeasons
    {
        public static boolean isColdEnoughToSnow(World level, BlockPos pos)
        {
            return SERENE_SEASONS_LOADED && SeasonHooks.getBiomeTemperature(level, level.getBiome(pos), pos) < 0.15f;
        }
    }

    public static abstract class Valkyrien
    {
        public static boolean isInShipyard(World level, BlockPos pos)
        {
            int chunkX = pos.getX() >> 4;
            int chunkZ = pos.getZ() >> 4;
            chunkX = ChunkClaim.Companion.getClaimXIndex(chunkX);
            chunkZ = ChunkClaim.Companion.getClaimZIndex(chunkZ);
            return (-7000 <= chunkX && chunkX < 7001) & (3000 <= chunkZ && chunkZ < 7001);
        }

        public static Vector3d translateToShipCoords(Vector3d pos, Ship ship)
        {
            if (ship != null)
            {
                org.joml.Vector3d posVec = VectorConversionsMCKt.toJOML(pos);
                ship.getWorldToShip().transformPosition(posVec);
                return VectorConversionsMCKt.toMinecraft(posVec);
            }
            return pos;
        }

        public static AxisAlignedBB transformShipToWorld(World level, AxisAlignedBB aabb)
        {
            AABBd aabbd = VectorConversionsMCKt.toJOML(aabb);
            Ship ship = VSGameUtilsKt.getShipManagingPos(level, VectorConversionsMCKt.toJOML(aabb.getCenter()));
            if (ship == null) return aabb;
            aabbd = aabbd.transform(ship.getShipToWorld());
            return VectorConversionsMCKt.toMinecraft(aabbd);
        }
        public static Collection<AxisAlignedBB> transformWorldToShip(World level, AxisAlignedBB aabb)
        {
            Iterable<Ship> ships = VSGameUtilsKt.getShipsIntersecting(level, aabb);
            if (!ships.iterator().hasNext()) return new HashSet<>();
            Set<AxisAlignedBB> subAABBs = new HashSet<>();
            ships.forEach(ship ->
            {
                AABBd aabbd = VectorConversionsMCKt.toJOML(aabb);
                Matrix4dc worldToShip = ship.getWorldToShip();
                aabbd = aabbd.transform(worldToShip);
                subAABBs.add(VectorConversionsMCKt.toMinecraft(aabbd));
            });
            return Collections.unmodifiableSet(subAABBs);
        }

        public static BlockPos transformShipToWorld(World level, BlockPos pos)
        {
            Ship ship = VSGameUtilsKt.getShipManagingPos(level, pos);
            if (ship == null) return pos;
            org.joml.Vector3d translated = new org.joml.Vector3d(pos.getX(), pos.getY(), pos.getZ());
            translated = ship.getShipToWorld().transformPosition(translated);
            return new BlockPos(VectorConversionsMCKt.toMinecraft(translated));
        }
        public static BlockPos transformWorldToShip(World level, BlockPos pos)
        {
            Iterable<Ship> ships = VSGameUtilsKt.getShipsIntersecting(level, new AxisAlignedBB(pos));
            if (!ships.iterator().hasNext()) return pos;
            Ship ship = ships.iterator().next();
            if (ship == null) return pos;
            org.joml.Vector3d translated = new org.joml.Vector3d(pos.getX(), pos.getY(), pos.getZ());
            translated = ship.getWorldToShip().transformPosition(translated);
            return new BlockPos(VectorConversionsMCKt.toMinecraft(translated));
        }
    }

    public static boolean isGoat(Entity entity)
    {   return isCavesAndCliffsLoaded() && entity instanceof GoatEntity;
    }

    public static AnimalEntity createGoatFrom(com.momosoftworks.coldsweat.common.entity.GoatEntity goat)
    {
        if (isCavesAndCliffsLoaded())
        {
            return new Object()
                {
                public AnimalEntity create()
                {
                    GoatEntity entity = new GoatEntity(CCBEntityTypes.GOAT.get(), goat.level);
                    entity.copyPosition(goat);
                    entity.yHeadRot = goat.yHeadRot;
                    entity.yBodyRot = goat.yBodyRot;
                    entity.setHealth(goat.getHealth());
                    entity.setBaby(goat.isBaby());
                    entity.setAge(goat.getAge());
                    if (goat.hasCustomName())
                    {   entity.setCustomName(goat.getCustomName());
                        entity.setCustomNameVisible(goat.isCustomNameVisible());
                    }
                    entity.setDeltaMovement(goat.getDeltaMovement());
                        entity.setAbsorptionAmount(goat.getAbsorptionAmount());
                    entity.setAirSupply(goat.getAirSupply());
                    entity.setRemainingFireTicks(goat.getRemainingFireTicks());
                    entity.setNoGravity(goat.isNoGravity());
                    entity.setInvulnerable(goat.isInvulnerable());
                    entity.setSilent(goat.isSilent());
                    entity.setInvisible(goat.isInvisible());
                    entity.setNoAi(goat.isNoAi());
                    entity.setLeftHanded(goat.isLeftHanded());
                    if (goat.isPersistenceRequired())
                    {   entity.setPersistenceRequired();
                    }
                    entity.setGlowing(goat.isGlowing());
                    entity.setInLoveTime(goat.getInLoveTime());
                    entity.setLastHurtByMob(goat.getLastHurtByMob());
                    entity.setLastHurtMob(goat.getLastHurtMob());
                    if (goat.isLeashed())
                    {   entity.setLeashedTo(goat.getLeashHolder(), true);
                    }
                    entity.getPersistentData().merge(goat.getPersistentData());
                    entity.setScreaming(goat.isScreaming());
                    entity.getAttributes().load(goat.getAttributes().save());
                    ShearableFurManager.getFurCap(entity).ifPresent(cap ->
                    {
                        ShearableFurManager.getFurCap(goat).ifPresent(goatCap ->
                        {   cap.deserializeNBT(goatCap.serializeNBT());
                        });
                    });
                    return entity;
                }
            }.create();
        }
        return null;
    }

    public static abstract class ImmersiveEngineering
    {
        public static final int ENERGY_PER_FUEL = 256;

        public static void registerHeatableAdapter(HearthBlockEntity hearthLike)
        {
            ExternalHeaterHandler.registerHeatableAdapter(hearthLike.getClass(), new ExternalHeaterHandler.HeatableAdapter<HearthBlockEntity>()
            {
                @Override
                public int doHeatTick(HearthBlockEntity hearth, int energyAvailable, boolean redstone)
                {
                    if (hearth.getFuel(HearthBlockEntity.FuelType.HOT).get() < hearth.getMaxFuel())
                    {
                        if (energyAvailable >= ENERGY_PER_FUEL)
                        {
                            hearth.addHotFuel(1, true);
                            return ENERGY_PER_FUEL;
                        }
                    }
                    return 0;
                }
            });
        }
    }

    /* Compat Events */

    public static void registerEventHandlers()
    {
        if (CURIOS_LOADED)
        {
            MinecraftForge.EVENT_BUS.register(new Object()
            {
                @SubscribeEvent
                public void onCurioChange(CurioChangeEvent event)
                {   ProcessEquipmentInsulation.updateOnEquipmentChange(event.getEntityLiving());
                }
            });

            MinecraftForge.EVENT_BUS.register(new Object()
            {
                @SubscribeEvent
                public void registerEquipableCurios(AttachCapabilitiesEvent<ItemStack> event)
                {
                    ItemStack item = event.getObject();
                    if (!(item.getItem() instanceof ThermometerItem)) return;

                    EquipableCurio itemCurio = new EquipableCurio();
                    ItemizedCurioCapability itemizedCapability = new ItemizedCurioCapability(itemCurio, item);
                    event.addCapability(CuriosCapability.ID_ITEM, CurioItemCapability.createProvider(itemizedCapability));
                }
            });
        }
    }

    @Mod.EventBusSubscriber(modid = ColdSweat.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ModEvents
    {
        @SubscribeEvent
        public static void addThirstDrinks(FMLCommonSetupEvent event)
        {
            if (isCreateLoaded())
            {
                new Object()
                {
                    public void registerThings()
                    {
                        // Register top/bottom halves of hearth as being connected
                        BlockMovementChecks.registerAttachedCheck((state, world, pos, direction) ->
                        {
                            if (state.getBlock() == ModBlocks.HEARTH_BOTTOM)
                            {   return BlockMovementChecks.CheckResult.of(direction == Direction.UP);
                            }
                            if (state.getBlock() == ModBlocks.HEARTH_TOP)
                            {   return BlockMovementChecks.CheckResult.of(direction == Direction.DOWN);
                            }
                            return BlockMovementChecks.CheckResult.PASS;
                        });
                    }
                }.registerThings();
            }
        }
    }
}
