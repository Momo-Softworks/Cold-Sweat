package com.momosoftworks.coldsweat.data.codec.util;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.util.Locale;

public class AttributeCodecs
{
    public static Codec<AttributeModifier.Operation> OPERATION_CODEC = Codec.STRING.comapFlatMap(
            string -> switch (string.toLowerCase(Locale.ROOT))
            {
                case "addition", "add", "add_value" -> DataResult.success(AttributeModifier.Operation.ADD_VALUE);
                case "multiply_base", "add_multiplied_base" -> DataResult.success(AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
                case "multiply_total", "add_multiplied_total" -> DataResult.success(AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
                default -> DataResult.error(() -> "Unknown attribute modifier operation: " + string);
            },
            operation -> operation.name().toLowerCase(Locale.ROOT)
    );

    public static Codec<AttributeModifier> MODIFIER_CODEC = RecordCodecBuilder.create(
            instance -> instance.group(
                    ResourceLocation.CODEC.fieldOf("name").forGetter(AttributeModifier::id),
                    ExtraCodecs.DOUBLE.fieldOf("amount").forGetter(AttributeModifier::amount),
                    OPERATION_CODEC.fieldOf("operation").forGetter(AttributeModifier::operation)
            ).apply(instance, AttributeModifier::new)
    );
}
