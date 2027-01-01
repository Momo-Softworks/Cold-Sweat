package com.momosoftworks.coldsweat.compat.kubejs.util;

import net.minecraft.resources.ResourceLocation;

/**
 * The ID of a config that is added by a script.<br>
 * Can only be made from a string, unlike {@link String} parameters, which also accept numbers. This lets KubeJS tell methods with and without an ID apart
 */
public record ConfigIdJS(ResourceLocation id)
{
    public static ConfigIdJS of(Object id)
    {   return new ConfigIdJS(new ResourceLocation(id.toString()));
    }
}
