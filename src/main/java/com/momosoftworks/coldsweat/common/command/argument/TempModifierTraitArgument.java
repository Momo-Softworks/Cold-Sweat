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

public class TempModifierTraitArgument extends StringRepresentableArgument<Temperature.Trait>
{
    private static final Codec<Temperature.Trait> MODIFIERS_CODEC = ExtraCodecs.enumIgnoreCase(EntityTempManager.VALID_MODIFIER_TRAITS);

    private static final TempModifierTraitArgument INSTANCE = new TempModifierTraitArgument();
    public static final SerializableArgument.Type<TempModifierTraitArgument> TYPE = SerializableArgument.singletonType(INSTANCE);

    private TempModifierTraitArgument()
    {   super(MODIFIERS_CODEC, () -> EntityTempManager.VALID_MODIFIER_TRAITS);
    }

    public static ArgumentType<Temperature.Trait> modifier()
    {   return INSTANCE.toBrigadier();
    }

    public static Temperature.Trait getModifier(CommandContext<CommandSourceStack> context, String argument)
    {   return context.getArgument(argument, Temperature.Trait.class);
    }

    protected String convertId(String Id)
    {   return Id.toLowerCase(Locale.ROOT);
    }

    @Override
    public SerializableArgument.Type<TempModifierTraitArgument> type()
    {   return TYPE;
    }
}
