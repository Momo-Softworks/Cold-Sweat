package com.momosoftworks.coldsweat.data.codec.impl;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.*;
import com.momosoftworks.coldsweat.api.annotation.Internal;
import com.momosoftworks.coldsweat.compat.CompatManager;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;

public abstract class ConfigData
{
    protected UUID id = UUID.randomUUID();
    protected Type configType = Type.JSON;
    protected NegatableList<String> requiredMods;
    protected Holder holder;
    protected Source source = Source.CODE;
    protected String sourceId = "";

    public static final Codec<NegatableList<String>> REQUIRED_MODS_CODEC = NegatableList.listCodec(Codec.STRING, true);
    public static final Codec<UUID> UUID_CODEC = Codec.STRING.xmap(UUID::fromString, UUID::toString);
    public static final Codec<Type> TYPE_CODEC = Type.CODEC;
    public static final Codec<Source> SOURCE_CODEC = ExtraCodecs.enumIgnoreCase(Source.values());

    public ConfigData(NegatableList<String> requiredMods, Type configType, UUID id)
    {   this.requiredMods = requiredMods;
        this.configType = configType;
        this.id = id;
    }

    public ConfigData(NegatableList<String> requiredMods)
    {   this.requiredMods = requiredMods;
    }

    /**
     * @return The codec for this config as it is written in a file
     */
    public abstract <T> Codec<T> getCodec();

    /**
     * Adds the properties that all configs have
     */
    protected static <T extends ConfigData> Codec<T> createCodec(Codec<T> codec)
    {
        return new Codec<>()
        {
            @Override
            public <O> DataResult<O> encode(T input, DynamicOps<O> ops, O prefix)
            {
                DataResult<O> result = codec.encode(input, ops, prefix);
                if (input.requiredMods().isEmpty()) return result;
                return result.flatMap(encoded -> REQUIRED_MODS_CODEC.encodeStart(ops, input.requiredMods())
                                                                    .flatMap(mods -> ops.mergeToMap(encoded, ops.createString("required_mods"), mods)));
            }

            @Override
            public <O> DataResult<Pair<T, O>> decode(DynamicOps<O> ops, O input)
            {
                return codec.decode(ops, input).flatMap(result -> ops.getMap(input).map(map ->
                {   result.getFirst().requiredMods = decodeFromMap("required_mods", ops, map, REQUIRED_MODS_CODEC, new NegatableList<>());
                    return result;
                }));
            }
        };
    }

    /**
     * Adds information that isn't part of the config itself, for sending it to the client
     */
    public static <T extends ConfigData> Codec<T> createStreamCodec(Codec<T> codec)
    {
        return new Codec<>()
        {
            @Override
            public <O> DataResult<O> encode(T input, DynamicOps<O> ops, O prefix)
            {
                RecordBuilder<O> metadata = ops.mapBuilder()
                        .add("config_type", input.configType(), TYPE_CODEC)
                        .add("id", input.uuid(), UUID_CODEC)
                        .add("source", input.source(), SOURCE_CODEC)
                        .add("source_id", input.sourceId(), Codec.STRING);
                input.holder().flatMap(Holder::unwrapKey).ifPresent(key ->
                {
                    metadata.add("registry_name", key.registry(), ResourceLocation.CODEC);
                    metadata.add("registry_key", key.location(), ResourceLocation.CODEC);
                });
                return codec.encode(input, ops, prefix).flatMap(encoded -> metadata.build(ops.empty())
                                                       .flatMap(built -> ops.mergeToMap(encoded, ops.createString("metadata"), built)));
            }

            @Override
            public <O> DataResult<Pair<T, O>> decode(DynamicOps<O> ops, O input)
            {
                return codec.decode(ops, input).flatMap(result -> ops.get(input, "metadata").flatMap(ops::getMap).map(metadata ->
                {
                    T instance = result.getFirst();
                    instance.configType = decodeFromMap("config_type", ops, metadata, TYPE_CODEC, Type.JSON);
                    instance.id = decodeFromMap("id", ops, metadata, UUID_CODEC, null);
                    instance.source = decodeFromMap("source", ops, metadata, SOURCE_CODEC, Source.CODE);
                    instance.sourceId = decodeFromMap("source_id", ops, metadata, Codec.STRING, "");
                    ResourceLocation registry = decodeFromMap("registry_name", ops, metadata, ResourceLocation.CODEC, null);
                    ResourceLocation key = decodeFromMap("registry_key", ops, metadata, ResourceLocation.CODEC, null);
                    // Set decoded object's holder reference if available
                    if (registry != null && key != null && ops instanceof RegistryOps<O> registryOps)
                    {
                        registryOps.<T>registry(ResourceKey.createRegistryKey(registry)).ifPresent(registryGetter ->
                        {
                            ResourceKey<T> registryKey = ResourceKey.create(ResourceKey.createRegistryKey(registry), key);
                            registryGetter.getHolder(registryKey).ifPresent(instance::setHolder);
                        });
                    }
                    return result;
                }));
            }
        };
    }

    private static <T, O> T decodeFromMap(String key, DynamicOps<O> ops, MapLike<O> input, Codec<T> codec, T defaultValue)
    {
        O value = input.get(key);
        if (value == null) return defaultValue;
        return codec.decode(ops, value).result().map(Pair::getFirst).orElse(defaultValue);
    }

    public UUID uuid()
    {
        if (this.id == null)
        {   this.id = UUID.randomUUID();
        }
        return id;
    }

    public Type configType()
    {   return configType;
    }

    public NegatableList<String> requiredMods()
    {   return requiredMods;
    }

    public <T> Optional<Holder<T>> holder()
    {   return Optional.ofNullable((Holder<T>) holder);
    }

    /**
     * @return Where this was defined
     */
    public Source source()
    {   return source;
    }

    /**
     * @return Identifies this within its {@link #source()}:<br>
     * - TOML: the ID of the setting, and the index in its list<br>
     * - JSON: the path of the file, relative to the registry's config folder<br>
     * - DATAPACK: the registry key<br>
     * - CODE: the ID it was registered with, or a hash of its contents if it has none
     */
    public String sourceId()
    {   return sourceId;
    }

    @Internal
    public void setSource(Source source, String sourceId)
    {   this.source = source;
        this.sourceId = sourceId;
    }

    /**
     * Copies the information that isn't part of the config itself
     */
    @Internal
    public void copyMetadata(ConfigData other)
    {   this.configType = other.configType();
        this.id = other.uuid();
        this.setSource(other.source(), other.sourceId());
    }

    @Internal
    public void setId(UUID id)
    {   this.id = id;
    }

    @Internal
    public void setConfigType(Type configType)
    {   this.configType = configType;
    }

    @Internal
    public <T> void setHolder(Holder<T> holder)
    {   this.holder = holder;
    }

    @Override
    public String toString()
    {   return this.getClass().getSimpleName() + this.getCodec().encodeStart(JsonOps.INSTANCE, this).result().map(Object::toString).orElse("");
    }

    public boolean areRequiredModsLoaded()
    {   return requiredMods.test(mod -> mod.equals("minecraft") || CompatManager.modLoaded(mod));
    }

    public <T> boolean is(TagKey<T> tag)
    {
        try
        {   return this.<T>holder().map(h -> h.is(tag)).orElse(false);
        }
        catch (ClassCastException e)
        {   return false;
        }
    }

    @Override
    public boolean equals(Object obj)
    {
        return obj instanceof ConfigData data
                && data.requiredMods().equals(this.requiredMods());
    }

    // Ordered as they appear in the config menu
    public enum Source implements StringRepresentable
    {
        TOML("toml"),
        JSON("json"),
        // Includes datapack entries that are overridden by a file in the config folder
        DATAPACK("datapack"),
        CODE("code");

        private final String name;

        Source(String name)
        {   this.name = name;
        }

        @Override
        public String getSerializedName()
        {   return name;
        }
    }

    public enum Type implements StringRepresentable
    {
        TOML("toml"),
        JSON("json"),
        KUBEJS("kubejs");

        public static final Codec<Type> CODEC = ExtraCodecs.enumIgnoreCase(values());

        private final String name;

        Type(String name)
        {   this.name = name;
        }

        @Override
        public String getSerializedName()
        {   return name;
        }

        @Nullable
        public static Type byName(String name)
        {
            for (Type type : Type.values())
            {
                if (type.getSerializedName().equals(name))
                    return type;
            }
            return null;
        }
    }
}
