package com.momosoftworks.coldsweat.data.codec.util;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.util.entity.EntityHelper;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.util.world.WorldHelper;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.INBT;
import net.minecraft.nbt.NBTDynamicOps;
import net.minecraft.nbt.NumberNBT;
import net.minecraft.state.Property;
import net.minecraft.tileentity.TileEntity;

import javax.annotation.Nullable;
import java.util.*;
import java.util.function.Function;

public class ValueGetter<T>
{
    private final Type type;
    private final String path;
    private final Function<Map<String, Object>, T> getter;

    public ValueGetter(Type type, String path, Function<Map<String, Object>, T> getter)
    {
        this.type = type;
        this.path = path;
        this.getter = getter;
    }

    public Type type()
    {   return type;
    }
    public String path()
    {   return path;
    }
    public Function<Map<String, Object>, T> getter()
    {   return getter;
    }

    // Represents functions from code, which can't be encoded
    public static final String CUSTOM = "custom";

    public T get(Map<String, Object> sources)
    {   return getter.apply(sources);
    }

    /**
     * Returns the value of this ValueGetter if it is a constant, or throws an exception if it is not.<br>
     */
    public T get()
    {   if (type == Type.CONSTANT) return getter.apply(CSMath.mapOf());
        else throw new IllegalStateException("Cannot get value without sources for non-constant ValueGetter");
    }

    public boolean isConstant()
    {   return type == Type.CONSTANT;
    }

    /**
     * @return The sign of a constant number, or 0 if this is an expression
     */
    public double constantSign()
    {   return isConstant() && get(CSMath.mapOf()) instanceof Number ? Math.signum(((Number) get(CSMath.mapOf())).doubleValue()) : 0;
    }

    public Set<String> parameters()
    {
        switch (type)
        {
            case CONSTANT : return new HashSet<>();
            case GETTER   : return new HashSet(){{
                                add(path.split(":", 2)[0].trim());
                            }};
            case EXPRESSION : return extractSourceNames(path);
        }
        return new HashSet<>();
    }

    public boolean hasParameter(String name)
    {   return parameters().contains(name);
    }

    private static Set<String> extractSourceNames(String expression)
    {
        if (expression == null) return new HashSet<>();
        Set<String> names = new HashSet<>();
        int i = 0;
        while (i < expression.length())
        {
            if (expression.charAt(i) == '{')
            {
                int end = expression.indexOf('}', i);
                if (end == -1) break;
                String[] parts = expression.substring(i + 1, end).split(":", 2);
                if (parts.length == 2) names.add(parts[0].trim());
                i = end + 1;
            }
            else i++;
        }
        return names;
    }

    public static <T> ValueGetter<T> constant(T value)
    {   return new ValueGetter<>(Type.CONSTANT, null, sources -> value);
    }

    public static <T> ValueGetter<T> of(Function<Map<String, Object>, T> getter)
    {   return new ValueGetter<>(Type.EXPRESSION, CUSTOM, getter);
    }

    public static <T> Codec<ValueGetter<T>> codec(Codec<T> valueCodec, T defaultValue)
    {
        return optionalCodec(valueCodec).xmap(
                optGetter -> new ValueGetter<>(optGetter.type, optGetter.path, sources -> optGetter.get(sources).orElse(defaultValue)),
                getter -> new ValueGetter<>(getter.type, getter.path, sources -> Optional.ofNullable(CSMath.orElse(getter.get(sources), defaultValue)))
        );
    }

    public static <T> Codec<ValueGetter<Optional<T>>> optionalCodec(Codec<T> valueCodec)
    {
        return new Codec<ValueGetter<Optional<T>>>()
        {
            @Override
            public <A> DataResult<Pair<ValueGetter<Optional<T>>, A>> decode(DynamicOps<A> ops, A input)
            {
                Optional<String> stringOpt = ops.getStringValue(input).result();
                // Clients know that the value varies, but not what it is
                if (stringOpt.filter(CUSTOM::equals).isPresent())
                {   return DataResult.success(Pair.of(ValueGetter.of(sources -> Optional.empty()), input));
                }
                if (stringOpt.isPresent() && stringOpt.get().contains("{"))
                {
                    String s = stringOpt.get();
                    ValueGetter<Optional<T>> getter = parseStringOptional(s, valueCodec);
                    if (getter != null) return DataResult.success(Pair.of(getter, input));
                    return DataResult.error("Invalid ValueGetter: " + s);
                }
                return valueCodec.decode(ops, input)
                        .map(v -> Pair.of(new ValueGetter<>(Type.CONSTANT, null, sources -> Optional.of(v.getFirst())), input));
            }

            @Override
            public <A> DataResult<A> encode(ValueGetter<Optional<T>> getter, DynamicOps<A> ops, A prefix)
            {
                Type type = getter.type;
                switch (type)
                {
                    case CONSTANT   : return getter.get(new HashMap<>()).map(v -> valueCodec.encode(v, ops, prefix))
                                       .orElseGet(() -> DataResult.error("Empty constant ValueGetter"));
                    case GETTER     : return ops.mergeToPrimitive(prefix, ops.createString("{" + getter.path + "}"));
                    case EXPRESSION : return ops.mergeToPrimitive(prefix, ops.createString(getter.path));
                }
                return DataResult.error("Unknown ValueGetter type: " + type);
            }
        };
    }

    public static <T> MapCodec<ValueGetter<T>> fieldCodec(String field, Codec<T> valueCodec, T defaultValue)
    {   return codec(valueCodec, defaultValue).fieldOf(field);
    }
    public static <T> MapCodec<ValueGetter<T>> optionalFieldCodec(String field, Codec<T> valueCodec, T defaultValue)
    {   return codec(valueCodec, defaultValue).optionalFieldOf(field, ValueGetter.constant(defaultValue));
    }

    private static <T> Optional<T> recode(Codec<T> codec, Number val)
    {   return codec.decode(NBTDynamicOps.INSTANCE, NBTDynamicOps.INSTANCE.createNumeric(val)).result().map(Pair::getFirst);
    }

    private static <T> ValueGetter<T> parseString(String s, Codec<T> codec, T defaultValue)
    {
        if (!s.contains("{")) return null;
        if (isSimpleGetter(s))
        {
            ValueGetter<Optional<T>> opt = simpleGetter(s, codec);
            if (opt == null) return null;
            return new ValueGetter<>(opt.type, opt.path, sources -> opt.get(sources).orElse(defaultValue));
        }
        ValueGetter<T> formula = formulaGetter(s);
        return formula != null ? formula : new ValueGetter<>(Type.CONSTANT, null, sources -> defaultValue);
    }

    private static <T> ValueGetter<Optional<T>> parseStringOptional(String s, Codec<T> codec)
    {
        if (!s.contains("{")) return null;
        if (isSimpleGetter(s)) return simpleGetter(s, codec);
        ValueGetter<Double> formula = formulaGetter(s);
        if (formula == null) return null;
        return new ValueGetter<>(formula.type, formula.path, sources -> recode(codec, formula.get(sources)));
    }

    private static <T> ValueGetter<Optional<T>> simpleGetter(String s, Codec<T> codec)
    {
        String inner = s.substring(1, s.length() - 1);
        String[] parts = inner.split(":", 2);
        if (parts.length != 2) return null;
        String sourceName = parts[0].trim();
        String varPath    = parts[1].trim();
        return new ValueGetter<>(Type.GETTER, inner, sources ->
        {
            Object source = sources.get(sourceName);
            if (source instanceof BlockState)
            {
                BlockState state = (BlockState) source;
                Object value = getStateValue(state, varPath);
                if (value == null) return Optional.empty();
                if (value instanceof Number)
                {   value = recode(codec, (Number) value).orElse(null);
                }
                try
                {
                    T castValue = (T) value;
                    return Optional.ofNullable(castValue);
                }
                catch (ClassCastException e)
                {   return Optional.empty();
                }
            }
            CompoundNBT nbt = getSourceNbt(source);
            if (nbt == null) return Optional.empty();
            return codec.decode(NBTDynamicOps.INSTANCE, findTag(varPath, nbt)).result().map(Pair::getFirst);
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> ValueGetter<T> formulaGetter(String s)
    {
        try
        {
            Expression expr = new ExpressionParser(s).parse();
            return (ValueGetter<T>) (Object) new ValueGetter<Double>(Type.EXPRESSION, s, expr::evaluate);
        }
        catch (IllegalArgumentException ex)
        {
            ColdSweat.LOGGER.error("Invalid ValueGetter formula '{}': {}", s, ex.getMessage());
            return null;
        }
    }

    private static boolean isSimpleGetter(String s)
    {   return s.startsWith("{") && s.endsWith("}") && s.indexOf('{', 1) == -1;
    }

    private static CompoundNBT getSourceNbt(Object source)
    {
        if (source instanceof Entity) return EntityHelper.getFullData(((Entity) source));
        if (source instanceof ItemStack) return ((ItemStack) source).getOrCreateTag();
        if (source instanceof TileEntity) return WorldHelper.getFullData((TileEntity) source);
        if (source instanceof CompoundNBT) return ((CompoundNBT) source);
        return null;
    }

    private static INBT findTag(String path, CompoundNBT tag)
    {
        if (tag == null) return null;
        INBT current = tag;
        for (String part : path.split("\\."))
        {
            if (!(current instanceof CompoundNBT) || !((CompoundNBT) current).contains(part)) return null;
            current = ((CompoundNBT) current).get(part);
        }
        return current;
    }

    @Nullable
    private static Object getStateValue(BlockState state, String property)
    {
        Property<?> prop = state.getBlock().getStateDefinition().getProperty(property);
        return prop != null ? state.getValue(prop) : null;
    }

    private static double getNumber(Object source, String path)
    {
        if (source instanceof BlockState)
        {
            BlockState state = (BlockState) source;
            Object value = getStateValue(state, path);
            return value instanceof Number ? ((Number) value).doubleValue()
                 : Boolean.TRUE.equals(value) ? 1 : 0;
        }
        return tagToDouble(findTag(path, getSourceNbt(source)));
    }

    private static double tagToDouble(INBT tag)
    {
        if (tag == null) return 0.0;
        if (tag instanceof NumberNBT) return ((NumberNBT) tag).getAsDouble();
        try { return Double.parseDouble(tag.getAsString()); }
        catch (NumberFormatException e) { return 0.0; }
    }

    @FunctionalInterface
    private interface Expression
    {
        double evaluate(Map<String, Object> sources);

        static Expression binary(Expression left, Expression right, char op)
        {
            switch (op)
            {
                case '+' : return sources -> left.evaluate(sources) + right.evaluate(sources);
                case '-' : return sources -> left.evaluate(sources) - right.evaluate(sources);
                case '*' : return sources -> left.evaluate(sources) * right.evaluate(sources);
                case '/' : return sources -> left.evaluate(sources) / right.evaluate(sources);
                case '%' : return sources -> left.evaluate(sources) % right.evaluate(sources);
                case '^' : return sources -> Math.pow(left.evaluate(sources), right.evaluate(sources));
                default  : throw new IllegalArgumentException("Unknown operator: " + op);
            }
        }

        static Expression function(String name, List<Expression> args)
        {
            Expression[] argArray = args.toArray(new Expression[0]);
            switch (name)
            {
                case "min" :
                {
                    if (argArray.length < 1) throw new IllegalArgumentException("min() requires at least 1 argument");
                    return sources ->
                    {
                        double result = argArray[0].evaluate(sources);
                        for (int i = 1; i < argArray.length; i++)
                        {   result = Math.min(result, argArray[i].evaluate(sources));
                        }
                        return result;
                    };
                }
                case "max" :
                {
                    if (argArray.length < 1) throw new IllegalArgumentException("max() requires at least 1 argument");
                    return sources ->
                    {
                        double result = argArray[0].evaluate(sources);
                        for (int i = 1; i < argArray.length; i++)
                        {   result = Math.max(result, argArray[i].evaluate(sources));
                        }
                        return result;
                    };
                }
                default : throw new IllegalArgumentException("Unknown function: " + name);
            }
        }
    }

    private static class ExpressionParser
    {
        private final String s;
        private int pos;

        ExpressionParser(String s) { this.s = s; }

        ValueGetter.Expression parse()
        {
            ValueGetter.Expression expr = parseAddSub();
            skipWS();
            if (pos != s.length()) throw new IllegalArgumentException("Unexpected '" + s.charAt(pos) + "' at position " + pos);
            return expr;
        }

        private void skipWS()
        {   while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++;
        }

        private ValueGetter.Expression parseAddSub()
        {
            ValueGetter.Expression left = parseMulDivMod();
            while (true)
            {   skipWS();
                if (pos >= s.length()) break;
                char op = s.charAt(pos);
                if (op != '+' && op != '-') break;
                pos++;
                left = ValueGetter.Expression.binary(left, parseMulDivMod(), op);
            }
            return left;
        }

        private ValueGetter.Expression parseMulDivMod()
        {
            ValueGetter.Expression left = parsePower();
            while (true)
            {   skipWS();
                if (pos >= s.length()) break;
                char op = s.charAt(pos);
                if (op != '*' && op != '/' && op != '%') break;
                pos++;
                left = ValueGetter.Expression.binary(left, parsePower(), op);
            }
            return left;
        }

        private ValueGetter.Expression parsePower()
        {
            ValueGetter.Expression base = parseUnary();
            skipWS();
            if (pos < s.length() && s.charAt(pos) == '^')
            {   pos++;
                return ValueGetter.Expression.binary(base, parsePower(), '^');
            }
            return base;
        }

        private ValueGetter.Expression parseUnary()
        {
            skipWS();
            if (pos < s.length() && s.charAt(pos) == '-')
            {   pos++;
                ValueGetter.Expression inner = parsePrimary();
                return sources -> -inner.evaluate(sources);
            }
            return parsePrimary();
        }

        private ValueGetter.Expression parsePrimary()
        {
            skipWS();
            if (pos >= s.length()) throw new IllegalArgumentException("Unexpected end of expression");
            char c = s.charAt(pos);

            if (c == '{')
            {
                int end = s.indexOf('}', pos);
                if (end == -1) throw new IllegalArgumentException("Unmatched '{' at position " + pos);
                String[] parts = s.substring(pos + 1, end).split(":", 2);
                if (parts.length != 2) throw new IllegalArgumentException("Invalid getter: " + s.substring(pos, end + 1));
                String sourceName = parts[0].trim();
                String nbtPath    = parts[1].trim();
                pos = end + 1;
                return sources -> getNumber(sources.get(sourceName), nbtPath);
            }

            if (Character.isDigit(c) || c == '.')
            {
                int start = pos;
                while (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) pos++;
                double value = Double.parseDouble(s.substring(start, pos));
                return sources -> value;
            }

            if (c == '(')
            {
                pos++;
                ValueGetter.Expression inner = parseAddSub();
                skipWS();
                if (pos >= s.length() || s.charAt(pos) != ')')
                    throw new IllegalArgumentException("Expected closing ')'");
                pos++;
                return inner;
            }

            if (Character.isLetter(c))
            {
                int start = pos;
                while (pos < s.length() && Character.isLetterOrDigit(s.charAt(pos))) pos++;
                String name = s.substring(start, pos).toLowerCase(Locale.ROOT);
                skipWS();
                if (pos >= s.length() || s.charAt(pos) != '(')
                    throw new IllegalArgumentException("Expected '(' after function '" + name + "'");
                pos++;
                List<Expression> args = new ArrayList<>();
                skipWS();
                if (pos < s.length() && s.charAt(pos) != ')')
                {
                    while (true)
                    {
                        args.add(parseAddSub());
                        skipWS();
                        if (pos < s.length() && s.charAt(pos) == ',')
                        {   pos++;
                            continue;
                        }
                        break;
                    }
                }
                if (pos >= s.length() || s.charAt(pos) != ')')
                    throw new IllegalArgumentException("Expected closing ')' for function '" + name + "'");
                pos++;
                return Expression.function(name, args);
            }

            throw new IllegalArgumentException("Unexpected character '" + c + "' at position " + pos);
        }
    }

    @Override
    public boolean equals(Object other)
    {
        if (this == other) return true;
        if (!(other instanceof ValueGetter<?>)) return false;
        ValueGetter<?> that = (ValueGetter<?>) other;
        if (this.type != that.type) return false;
        if (this.type == Type.CONSTANT)
            return Objects.equals(this.get(new HashMap<>()), that.get(new HashMap<>()));
        return Objects.equals(this.path, that.path);
    }

    public enum Type
    {
        CONSTANT("constant"),
        GETTER("getter"),
        EXPRESSION("expression");

        private final String id;
        Type(String id) { this.id = id; }

        public static Type fromString(String string)
        {
            for (Type type : values())
            {   if (type.id.equalsIgnoreCase(string)) return type;
            }
            throw new IllegalArgumentException("Invalid ValueGetter type: " + string);
        }
    }
}
