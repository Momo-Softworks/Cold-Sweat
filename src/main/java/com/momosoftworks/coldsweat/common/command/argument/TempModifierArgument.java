package com.momosoftworks.coldsweat.common.command.argument;

import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.registry.TempModifierRegistry;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.Identifier;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

public class TempModifierArgument implements SerializableArgument.ContextFree<Identifier>
{
    private static final TempModifierArgument INSTANCE = new TempModifierArgument();
    public static final SerializableArgument.Type<TempModifierArgument> TYPE = SerializableArgument.singletonType(INSTANCE);

    private TempModifierArgument() {}

    public static ArgumentType<Identifier> modifier()
    {   return INSTANCE.toBrigadier();
    }

    public static Identifier getModifier(CommandContext<CommandSourceStack> context, String argument)
    {   return context.getArgument(argument, Identifier.class);
    }

    @Override
    public Identifier parse(StringReader stringReader) throws CommandSyntaxException
    {   Identifier location = Identifier.read(stringReader);
        if (location.getNamespace().equals(Identifier.DEFAULT_NAMESPACE))
        {   location = Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, location.getPath());
        }
        return location;
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder)
    {
        Stream<String> ids = TempModifierRegistry.getEntries().keySet().stream().map(Identifier::toString);
        String input = builder.getRemaining().toLowerCase(Locale.ROOT);
        ids.filter((id) -> id.toLowerCase(Locale.ROOT).contains(input))
           .forEach(builder::suggest);
        return builder.buildFuture();
    }

    @Override
    public SerializableArgument.Type<TempModifierArgument> type()
    {   return TYPE;
    }
}
