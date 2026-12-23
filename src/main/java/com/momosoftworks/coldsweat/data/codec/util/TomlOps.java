package com.momosoftworks.coldsweat.data.codec.util;

import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.InMemoryFormat;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Stream;

/**
 * Reads and writes values the way they appear in a TOML config: strings, numbers, booleans, {@link List}s, and {@link Config} tables.
 */
public class TomlOps implements DynamicOps<Object>
{
    public static final TomlOps INSTANCE = new TomlOps();

    // TOML has no null
    private static final Object EMPTY = new Object()
    {
        @Override
        public String toString()
        {   return "empty";
        }
    };

    private TomlOps() {}

    @Override
    public Object empty()
    {   return EMPTY;
    }

    @Override
    public <U> U convertTo(DynamicOps<U> outOps, Object input)
    {
        if (input instanceof UnmodifiableConfig) return convertMap(outOps, input);
        if (input instanceof List<?>)            return convertList(outOps, input);
        if (input instanceof String string)      return outOps.createString(string);
        if (input instanceof Boolean bool)       return outOps.createBoolean(bool);
        if (input instanceof Number number)      return outOps.createNumeric(number);
        return outOps.empty();
    }

    @Override
    public DataResult<Number> getNumberValue(Object input)
    {   return input instanceof Number number ? DataResult.success(number) : DataResult.error(() -> "Not a number: " + input);
    }

    /**
     * Whole numbers are written without a decimal
     */
    @Override
    public Object createNumeric(Number number)
    {   return number.doubleValue() == number.intValue() ? (Object) number.intValue() : number;
    }

    @Override
    public DataResult<Boolean> getBooleanValue(Object input)
    {   return input instanceof Boolean bool ? DataResult.success(bool) : DataResult.error(() -> "Not a boolean: " + input);
    }

    @Override
    public Object createBoolean(boolean value)
    {   return value;
    }

    @Override
    public DataResult<String> getStringValue(Object input)
    {   return input instanceof String string ? DataResult.success(string) : DataResult.error(() -> "Not a string: " + input);
    }

    @Override
    public Object createString(String value)
    {   return value;
    }

    @Override
    public DataResult<Stream<Object>> getStream(Object input)
    {   return input instanceof List<?> list ? DataResult.success(list.stream().map(value -> value)) : DataResult.error(() -> "Not a list: " + input);
    }

    @Override
    public Object createList(Stream<Object> input)
    {   return new ArrayList<>(input.toList());
    }

    @Override
    public DataResult<Object> mergeToList(Object list, Object value)
    {   return mergeToList(list, List.of(value));
    }

    @Override
    public DataResult<Object> mergeToList(Object list, List<Object> values)
    {
        if (list != EMPTY && !(list instanceof List<?>))
        {   return DataResult.error(() -> "Not a list: " + list, list);
        }
        List<Object> result = list == EMPTY ? new ArrayList<>() : new ArrayList<>((List<?>) list);
        result.addAll(values);
        return DataResult.success(result);
    }

    @Override
    public DataResult<Stream<Pair<Object, Object>>> getMapValues(Object input)
    {
        if (!(input instanceof UnmodifiableConfig config))
        {   return DataResult.error(() -> "Not a table: " + input);
        }
        return DataResult.success(config.valueMap().entrySet().stream().map(entry -> Pair.of(entry.getKey(), entry.getValue())));
    }

    @Override
    public Object createMap(Stream<Pair<Object, Object>> map)
    {
        Config config = Config.of(LinkedHashMap::new, InMemoryFormat.withUniversalSupport());
        map.forEach(pair -> config.valueMap().put(String.valueOf(pair.getFirst()), pair.getSecond()));
        return config;
    }

    @Override
    public DataResult<Object> mergeToMap(Object map, Object key, Object value)
    {
        if (map != EMPTY && !(map instanceof UnmodifiableConfig))
        {   return DataResult.error(() -> "Not a table: " + map, map);
        }
        if (!(key instanceof String))
        {   return DataResult.error(() -> "Key is not a string: " + key, map);
        }
        Stream<Pair<Object, Object>> existing = map == EMPTY ? Stream.empty() : getMapValues(map).result().orElseThrow();
        return DataResult.success(createMap(Stream.concat(existing, Stream.of(Pair.of(key, value)))));
    }

    @Override
    public Object remove(Object input, String key)
    {
        return getMapValues(input).result()
               .map(values -> createMap(values.filter(pair -> !pair.getFirst().equals(key))))
               .orElse(input);
    }

    @Override
    public String toString()
    {   return "TOML";
    }
}
