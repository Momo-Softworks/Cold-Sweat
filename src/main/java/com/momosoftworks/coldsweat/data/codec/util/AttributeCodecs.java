package com.momosoftworks.coldsweat.data.codec.util;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.entity.ai.attributes.Attribute;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Locale;

public class AttributeCodecs
{
    public static Codec<AttributeModifier.Operation> OPERATION_CODEC = Codec.STRING.comapFlatMap(
            string ->
            {
                switch (string.toLowerCase(Locale.ROOT))
                {
                    case "addition" : case "add" : case "add_value" : return DataResult.success(AttributeModifier.Operation.ADDITION);
                    case "multiply_base" : case "add_multiplied_base" : return DataResult.success(AttributeModifier.Operation.MULTIPLY_BASE);
                    case "multiply_total" : case "add_multiplied_total" : return DataResult.success(AttributeModifier.Operation.MULTIPLY_TOTAL);
                    default : return DataResult.error("Unknown attribute modifier operation: " + string);
                }
            },
            operation -> operation.name().toLowerCase(Locale.ROOT)
    );

    public static Codec<AttributeModifier> MODIFIER_CODEC = RecordCodecBuilder.create(
            instance -> instance.group(
                    Codec.STRING.fieldOf("name").forGetter(AttributeModifier::getName),
                    ExtraCodecs.DOUBLE.fieldOf("amount").forGetter(AttributeModifier::getAmount),
                    OPERATION_CODEC.fieldOf("operation").forGetter(AttributeModifier::getOperation)
            ).apply(instance, AttributeModifier::new)
    );

    public static Codec<Attribute> ATTRIBUTE_CODEC = ResourceLocation.CODEC.comapFlatMap(
            location -> ForgeRegistries.ATTRIBUTES.containsKey(location)
                        ? DataResult.success(ForgeRegistries.ATTRIBUTES.getValue(location))
                        : DataResult.error("Unknown attribute: " + location),
            ForgeRegistries.ATTRIBUTES::getKey
    );
}
