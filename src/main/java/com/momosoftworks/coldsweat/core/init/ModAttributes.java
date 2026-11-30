package com.momosoftworks.coldsweat.core.init;

import com.momosoftworks.coldsweat.ColdSweat;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModAttributes
{
    public static final DeferredRegister<Attribute> ATTRIBUTES = DeferredRegister.create(Registries.ATTRIBUTE, ColdSweat.MOD_ID);

    public static final DeferredHolder<Attribute, Attribute> WORLD_TEMPERATURE = ATTRIBUTES.register("world_temperature", () -> new RangedAttribute("attribute.world_temperature", 0.0, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY).setSyncable(true));
    public static final DeferredHolder<Attribute, Attribute> BASE_BODY_TEMPERATURE = ATTRIBUTES.register("base_temperature", () -> new RangedAttribute("attribute.base_temperature", 0.0, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY).setSyncable(true));
    public static final DeferredHolder<Attribute, Attribute> TEMP_RATE = ATTRIBUTES.register("temperature_rate", () -> new RangedAttribute("attribute.temperature_rate", 0.0, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY).setSyncable(true));

    public static final DeferredHolder<Attribute, Attribute> BURNING_POINT = ATTRIBUTES.register("burning_point", () -> new RangedAttribute("attribute.burning_point", 0.0, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY).setSyncable(true));
    public static final DeferredHolder<Attribute, Attribute> FREEZING_POINT = ATTRIBUTES.register("freezing_point", () -> new RangedAttribute("attribute.freezing_point", 0.0, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY).setSyncable(true));
    public static final DeferredHolder<Attribute, Attribute> HEAT_RESISTANCE = ATTRIBUTES.register("heat_resistance", () -> new RangedAttribute("attribute.heat_resistance", 0.0, 0d, 1d).setSyncable(true));
    public static final DeferredHolder<Attribute, Attribute> COLD_RESISTANCE = ATTRIBUTES.register("cold_resistance", () -> new RangedAttribute("attribute.cold_resistance", 0.0, 0d, 1d).setSyncable(true));
    public static final DeferredHolder<Attribute, Attribute> HEAT_DAMPENING = ATTRIBUTES.register("heat_dampening", () -> new RangedAttribute("attribute.heat_dampening", 0.0, Double.NEGATIVE_INFINITY, 1d).setSyncable(true));
    public static final DeferredHolder<Attribute, Attribute> COLD_DAMPENING = ATTRIBUTES.register("cold_dampening", () -> new RangedAttribute("attribute.cold_dampening", 0.0, Double.NEGATIVE_INFINITY, 1d).setSyncable(true));
    public static final DeferredHolder<Attribute, Attribute> HEAT_INSULATION = ATTRIBUTES.register("heat_insulation", () -> new RangedAttribute("attribute.heat_insulation", 0.0, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY).setSyncable(true));
    public static final DeferredHolder<Attribute, Attribute> COLD_INSULATION = ATTRIBUTES.register("cold_insulation", () -> new RangedAttribute("attribute.cold_insulation", 0.0, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY).setSyncable(true));
}
