package com.momosoftworks.coldsweat.data.codec.configuration;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.momosoftworks.coldsweat.api.temperature.block_temp.BlockTemp;
import com.momosoftworks.coldsweat.api.temperature.block_temp.SimpleBlockTemp;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.data.ModRegistries;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.data.codec.requirement.*;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.data.codec.util.RegistryList;
import com.momosoftworks.coldsweat.data.codec.util.TomlCodec;
import com.momosoftworks.coldsweat.data.codec.util.ValueGetter;
import com.momosoftworks.coldsweat.util.serialization.ConfigHelper;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.IForgeRegistryEntry;

import javax.annotation.Nullable;
import java.util.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class BlockTempData extends ConfigData implements IForgeRegistryEntry<BlockTempData>
{
    final NegatableList<BlockRequirement> block;
    final ValueGetter<Double> temperature;
    final double range;
    final double maxEffect;
    final boolean fade;
    final WorldTempRequirement maxTemp;
    final WorldTempRequirement minTemp;
    final Temperature.Units units;
    final NegatableList<LocationRequirement> location;
    final NegatableList<EntityRequirement> entity;
    final boolean logarithmic;
    final Optional<TagKey<BlockTempData>> effectGroup;
    // Only exists on the server
    @Nullable
    private BlockTemp blockTemp = null;

    public BlockTempData(NegatableList<BlockRequirement> block, ValueGetter<Double> temperature, double range,
                         double maxEffect, boolean fade, WorldTempRequirement maxTemp, WorldTempRequirement minTemp,
                         Temperature.Units units, NegatableList<LocationRequirement> location,
                         NegatableList<EntityRequirement> entity, boolean logarithmic, Optional<TagKey<BlockTempData>> effectGroup, NegatableList<String> requiredMods)
    {
        super(requiredMods);
        this.block = block;
        this.temperature = temperature;
        this.range = range;
        this.maxEffect = maxEffect;
        this.fade = fade;
        this.maxTemp = maxTemp;
        this.minTemp = minTemp;
        this.units = units;
        this.location = location;
        this.entity = entity;
        this.logarithmic = logarithmic;
        this.effectGroup = effectGroup;
    }

    public BlockTempData(NegatableList<BlockRequirement> block, ValueGetter<Double> temperature, double range,
                         double maxEffect, boolean fade, WorldTempRequirement maxTemp, WorldTempRequirement minTemp,
                         Temperature.Units units, NegatableList<LocationRequirement> location,
                         NegatableList<EntityRequirement> entity, boolean logarithmic, Optional<TagKey<BlockTempData>> effectGroup)
    {
        this(block, temperature, range, maxEffect, fade, maxTemp, minTemp, units, location, entity, logarithmic, effectGroup, new NegatableList<>());
    }

    /**
     * Creates a BlockTempData from a Java BlockTemp.<br>
     * <br>
     * !! The resulting BlockTempData <b>WILL NOT</b> have a temperature, as it is defined solely in the BlockTemp's getTemperature() method.
     */
    public BlockTempData(BlockTemp blockTemp)
    {   this(blockTemp, new NegatableList<>(blockTemp.getAffectedBlocks().stream().map(Either::<TagKey<Block>, Block>right).toList()), new NegatableList<>(), 0);
    }

    /**
     * @param blocks The blocks that the BlockTemp affects, which can include tags
     * @param temperature The temperature in MC units, or 0 if it isn't fixed
     */
    public BlockTempData(BlockTemp blockTemp, NegatableList<Either<TagKey<Block>, Block>> blocks, NegatableList<LocationRequirement> location, double temperature)
    {
        this(new NegatableList<>(new BlockRequirement(blocks, blockTemp instanceof SimpleBlockTemp simple ? simple.getStateRequirement() : BlockRequirement.StateRequirement.NONE,
                                                         NbtRequirement.NONE, List.of(), Optional.empty())),
             ValueGetter.constant(temperature), blockTemp.range(), blockTemp.maxEffect(),
             blockTemp.fade(), new WorldTempRequirement(blockTemp.maxTemperature()), new WorldTempRequirement(blockTemp.minTemperature()), Temperature.Units.MC,
             location, new NegatableList<>(), blockTemp.logarithmic(), Optional.empty());
        this.blockTemp = blockTemp;
    }

    public static final Codec<BlockTempData> CODEC = createCodec(RecordCodecBuilder.create(instance -> instance.group(
            NegatableList.codec(BlockRequirement.CODEC).fieldOf("block").forGetter(BlockTempData::block),
            ValueGetter.fieldCodec("temperature", ExtraCodecs.DOUBLE, 0.0).forGetter(BlockTempData::temperature),
            ExtraCodecs.DOUBLE.optionalFieldOf("range", Double.POSITIVE_INFINITY).forGetter(BlockTempData::range),
            ExtraCodecs.DOUBLE.optionalFieldOf("max_effect", Double.POSITIVE_INFINITY).forGetter(BlockTempData::maxEffect),
            Codec.BOOL.optionalFieldOf("fade", true).forGetter(BlockTempData::fade),
            WorldTempRequirement.CODEC.optionalFieldOf("max_temp", WorldTempRequirement.INFINITY).forGetter(BlockTempData::maxTemp),
            WorldTempRequirement.CODEC.optionalFieldOf("min_temp", WorldTempRequirement.NEGATIVE_INFINITY).forGetter(BlockTempData::minTemp),
            Temperature.Units.CODEC.optionalFieldOf("units", Temperature.Units.MC).forGetter(BlockTempData::units),
            NegatableList.codec(LocationRequirement.CODEC).optionalFieldOf("location", new NegatableList<>()).forGetter(BlockTempData::location),
            NegatableList.codec(EntityRequirement.getCodec()).optionalFieldOf("entity", new NegatableList<>()).forGetter(BlockTempData::entity),
            Codec.BOOL.optionalFieldOf("logarithmic", false).forGetter(BlockTempData::logarithmic),
            ExtraCodecs.deferred(() -> TagKey.codec(ModRegistries.BLOCK_TEMP_DATA.key())).optionalFieldOf("effect_group").forGetter(BlockTempData::effectGroup)
    ).apply(instance, BlockTempData::new)));

    /**
     * Format: {@code ["block_id", temperature, range, *units, *maxEffect, *"predicates", *"{nbt}", *tempLimit, *logarithmic]}<br>
     * The limit is a maximum for positive temperatures, and a minimum for negative ones.
     */
    public static final Codec<BlockTempData> TOML_CODEC = TomlCodec.create(instance -> instance.group(
            TomlCodec.element(ConfigHelper.BLOCK_LIST_CODEC, "block_id").forGetter(data -> RegistryList.merge(data.block(), BlockRequirement::ids)),
            TomlCodec.element(ValueGetter.codec(ExtraCodecs.DOUBLE, 0.0), "temperature").forGetter(BlockTempData::temperature),
            TomlCodec.element(ExtraCodecs.DOUBLE, "range").forGetter(BlockTempData::range),
            TomlCodec.optionalElement(Temperature.Units.CODEC, "units", Temperature.Units.MC).forGetter(BlockTempData::units),
            TomlCodec.optionalElement(ExtraCodecs.DOUBLE, "max_effect", Double.POSITIVE_INFINITY).forGetter(BlockTempData::maxEffect),
            TomlCodec.optionalElement(BlockRequirement.StateRequirement.TOML_CODEC, "predicates", Map.of()).forGetter(data -> data.block().first().map(block -> block.state().toPredicates()).orElse(Map.of())),
            TomlCodec.optionalElement(NbtRequirement.TOML_CODEC, "nbt", NbtRequirement.NONE).forGetter(data -> data.block().first().map(BlockRequirement::nbt).orElse(NbtRequirement.NONE)),
            TomlCodec.optionalElement(ExtraCodecs.DOUBLE, "temp_limit").forGetter(data ->
            {
                WorldTempRequirement limit = data.temperature().constantSign() < 0 ? data.minTemp() : data.maxTemp();
                return limit.temperature().left().filter(value -> data.temperature().constantSign() != 0 && !value.isInfinite());
            }),
            TomlCodec.optionalElement(Codec.BOOL, "logarithmic", false).forGetter(BlockTempData::logarithmic)
    ).apply(instance, (blocks, temperature, range, units, maxEffect, predicates, nbt, tempLimit, logarithmic) ->
    {
        // Predicates use the properties of the first block
        Block block = RegistryHelper.mapForgeRegistryTagList(ForgeRegistries.BLOCKS, blocks.entries()).stream().findFirst().orElse(null);
        BlockRequirement requirement = new BlockRequirement(blocks, BlockRequirement.StateRequirement.parse(predicates, block), nbt, List.of(), Optional.empty());
        double maxTemp = tempLimit.filter(limit -> temperature.constantSign() > 0).orElse(Double.POSITIVE_INFINITY);
        double minTemp = tempLimit.filter(limit -> temperature.constantSign() < 0).orElse(Double.NEGATIVE_INFINITY);
        return new BlockTempData(new NegatableList<>(requirement), temperature, range, maxEffect, true,
                                 new WorldTempRequirement(maxTemp), new WorldTempRequirement(minTemp),
                                 units, new NegatableList<>(), new NegatableList<>(), logarithmic, Optional.empty());
    }));

    public NegatableList<BlockRequirement> block()
    {   return block;
    }
    public ValueGetter<Double> temperature()
    {   return temperature;
    }
    public double range()
    {   return range;
    }
    public double maxEffect()
    {   return maxEffect;
    }
    public boolean fade()
    {   return fade;
    }
    public WorldTempRequirement maxTemp()
    {   return maxTemp;
    }
    public WorldTempRequirement minTemp()
    {   return minTemp;
    }
    public Temperature.Units units()
    {   return units;
    }
    public NegatableList<LocationRequirement> location()
    {   return location;
    }
    public NegatableList<EntityRequirement> entity()
    {   return entity;
    }
    public boolean logarithmic()
    {   return logarithmic;
    }
    public Optional<TagKey<BlockTempData>> effectGroup()
    {   return effectGroup;
    }

    public double getTemperature(BlockEntity blockEntity, BlockState state, Entity entity)
    {
        Map<String, Object> params = new HashMap<>(){{
            if (blockEntity != null) put("block", blockEntity);
            put("state", state);
            put("entity", entity);
        }};
        return Temperature.convert(temperature.get(params), units, Temperature.Units.MC, false);
    }
    public double getMaxEffect()
    {   return Temperature.convert(maxEffect, units, Temperature.Units.MC, false);
    }
    public double getMaxTemp()
    {   return maxTemp.get(this.units);
    }
    public double getMinTemp()
    {   return minTemp.get(this.units);
    }

    /**
     * @return The BlockTemp that this represents, if it is from code. This isn't known by the client
     */
    public Optional<BlockTemp> blockTemp()
    {   return Optional.ofNullable(blockTemp);
    }

    @Override
    public void copyMetadata(ConfigData other)
    {   super.copyMetadata(other);
        this.blockTemp = ((BlockTempData) other).blockTemp;
    }

    @Override
    public Codec<BlockTempData> getCodec()
    {   return CODEC;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        BlockTempData that = (BlockTempData) obj;
        return super.equals(obj)
            && temperature.equals(that.temperature)
            && Double.compare(that.range, range) == 0
            && Double.compare(that.maxEffect, maxEffect) == 0
            && maxTemp.equals(that.maxTemp)
            && minTemp.equals(that.minTemp)
            && fade == that.fade
            && block.equals(that.block);
    }

    @Override
    public BlockTempData setRegistryName(ResourceLocation name)
    {
        return this;
    }

    @Override
    public ResourceLocation getRegistryName()
    {
        return null;
    }

    @Override
    public Class<BlockTempData> getRegistryType()
    {
        return BlockTempData.class;
    }
}
