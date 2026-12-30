package com.momosoftworks.coldsweat.common.command.argument;

import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.network.codec.ByteBufCodecs;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class NicerEnumArgument<T extends Enum<T>> implements SerializableArgument.ContextFree<T>
{
    public static final SerializableArgument.Type<NicerEnumArgument<?>> TYPE = new SerializableArgument.Type<>(
            Codec.STRING.comapFlatMap(NicerEnumArgument::fromClassName, arg -> arg.enumClass.getName()).fieldOf("enum"),
            ByteBufCodecs.STRING_UTF8.map(name -> fromClassName(name).getOrThrow(), arg -> arg.enumClass.getName()));

    private static final Dynamic2CommandExceptionType INVALID_ENUM = new Dynamic2CommandExceptionType(
            (found, constants) -> Component.translatable("commands.forge.arguments.enum.invalid", constants, found));

    private final Class<T> enumClass;

    private NicerEnumArgument(Class<T> enumClass)
    {   this.enumClass = enumClass;
    }

    public static <T extends Enum<T>> ArgumentType<T> enumArgument(Class<T> enumClass)
    {   return new NicerEnumArgument<>(enumClass).toBrigadier();
    }

    public static <T extends Enum<T>> T getEnum(CommandContext<CommandSourceStack> context, String argument, Class<T> clazz)
    {   return context.getArgument(argument, clazz);
    }

    @Override
    public T parse(final StringReader reader) throws CommandSyntaxException
    {
        String name = reader.readUnquotedString();
        try
        {   return Enum.valueOf(enumClass, name.toUpperCase());
        }
        catch (IllegalArgumentException e)
        {   throw INVALID_ENUM.createWithContext(reader, name, Arrays.toString(Arrays.stream(enumClass.getEnumConstants()).map(Enum::name).toArray()));
        }
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(final CommandContext<? extends SuggestionContext> context, final SuggestionsBuilder builder)
    {   return SuggestionContext.suggest(Stream.of(enumClass.getEnumConstants()).map(en -> en.name().toLowerCase(Locale.ROOT)), builder);
    }

    @Override
    public Collection<String> getExamples()
    {   return Stream.of(enumClass.getEnumConstants()).map(en -> en.name().toLowerCase(Locale.ROOT)).collect(Collectors.toList());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static DataResult<NicerEnumArgument<?>> fromClassName(String name)
    {
        try
        {
            Class<?> clazz = Class.forName(name);
            if (!clazz.isEnum())
            {   return DataResult.error(() -> name + " is not an enum");
            }
            return DataResult.success(new NicerEnumArgument(clazz));
        }
        catch (ClassNotFoundException e)
        {   return DataResult.error(() -> "Unknown enum class: " + name);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public SerializableArgument.Type<NicerEnumArgument<T>> type()
    {   return (SerializableArgument.Type<NicerEnumArgument<T>>) (SerializableArgument.Type<?>) TYPE;
    }
}
