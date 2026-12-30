package com.momosoftworks.coldsweat.common.command.argument;

import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import com.mojang.serialization.Codec;
import net.minecraft.network.codec.ByteBufCodecs;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.common.capability.handler.EntityTempManager;
import net.minecraft.commands.CommandSourceStack;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

public class TemperatureTraitArgument implements SerializableArgument.ContextFree<Temperature.Trait>
{
    public static final SerializableArgument.Type<TemperatureTraitArgument> TYPE = new SerializableArgument.Type<>(
            Codec.BOOL.fieldOf("include_body").xmap(TemperatureTraitArgument::new, arg -> arg.includeBody),
            ByteBufCodecs.BOOL.map(TemperatureTraitArgument::new, arg -> arg.includeBody));

    private final boolean includeBody;

    private TemperatureTraitArgument(boolean includeBody)
    {
        this.includeBody = includeBody;
    }

    public static ArgumentType<Temperature.Trait> temperatureGet()
    {   return new TemperatureTraitArgument(true).toBrigadier();
    }

    public static ArgumentType<Temperature.Trait> temperatureSet()
    {   return new TemperatureTraitArgument(false).toBrigadier();
    }

    public static Temperature.Trait getTemperature(CommandContext<CommandSourceStack> context, String argument)
    {   return context.getArgument(argument, Temperature.Trait.class);
    }

    @Override
    public Temperature.Trait parse(StringReader reader)
    {
        String s = reader.readUnquotedString();
        return Temperature.Trait.fromID(s);
    }

    private List<Temperature.Trait> getTraits()
    {
        List<Temperature.Trait> traits = new ArrayList<>(Arrays.asList(EntityTempManager.VALID_TEMPERATURE_TRAITS));
        if (includeBody)
        {
            int coreIndex = traits.indexOf(Temperature.Trait.CORE);
            if (coreIndex != -1)
            {   traits.add(coreIndex + 1, Temperature.Trait.BODY);
            }
        }
        return traits;
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> pContext, SuggestionsBuilder pBuilder)
    {
        return SuggestionContext.suggest(this.getTraits().stream()
                    .map(Temperature.Trait::getSerializedName)
                    .collect(Collectors.toList()), pBuilder);
    }

    @Override
    public Collection<String> getExamples()
    {
        return this.getTraits().stream().map(Temperature.Trait::getSerializedName).limit(2L).collect(Collectors.toList());
    }

    @Override
    public SerializableArgument.Type<TemperatureTraitArgument> type()
    {   return TYPE;
    }
}
