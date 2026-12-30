package com.momosoftworks.coldsweat.common.command.argument;

import net.minecraft.commands.arguments.SerializableArgument;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.serialization.Codec;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.common.capability.handler.EntityTempManager;
import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.StringRepresentableArgument;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

public class TempAttributeTraitArgument extends StringRepresentableArgument<Temperature.Trait>
{
    private static final Codec<Temperature.Trait> TEMPERATURES_CODEC = ExtraCodecs.enumIgnoreCase(EntityTempManager.VALID_ATTRIBUTE_TRAITS);

    private static final TempAttributeTraitArgument INSTANCE = new TempAttributeTraitArgument();
    public static final SerializableArgument.Type<TempAttributeTraitArgument> TYPE = SerializableArgument.singletonType(INSTANCE);

    private TempAttributeTraitArgument()
    {   super(TEMPERATURES_CODEC, () -> EntityTempManager.VALID_ATTRIBUTE_TRAITS);
    }

    public static ArgumentType<Temperature.Trait> attribute()
    {   return INSTANCE.toBrigadier();
    }

    public static Temperature.Trait getAttribute(CommandContext<CommandSourceStack> context, String argument)
    {   return context.getArgument(argument, Temperature.Trait.class);
    }

    protected String convertId(String id)
    {   return id.toLowerCase(Locale.ROOT);
    }

    @Override
    public SerializableArgument.Type<TempAttributeTraitArgument> type()
    {   return TYPE;
    }
}
