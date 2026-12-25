package com.momosoftworks.coldsweat.config.enums;

import com.momosoftworks.coldsweat.data.codec.util.ExtraCodecs;
import com.momosoftworks.coldsweat.util.serialization.EnumHelper;
import com.momosoftworks.coldsweat.util.serialization.StringRepresentable;
import com.mojang.serialization.Codec;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TranslationTextComponent;

public enum GraceMode implements StringRepresentable
{
    JOIN_OR_RESPAWN("join_or_respawn", "cold_sweat.config.grace_period.join_or_respawn"),
    JOIN("join", "cold_sweat.config.grace_period.join"),
    OFF("off", "options.off");

    public static final Codec<GraceMode> CODEC = ExtraCodecs.enumIgnoreCase(values());

    private final String name;
    private final String translationKey;

    GraceMode(String name, String translationKey)
    {   this.name = name;
        this.translationKey = translationKey;
    }

    @Override
    public String getSerializedName()
    {   return this.name;
    }

    public ITextComponent getFormattedName()
    {   return new TranslationTextComponent(this.translationKey);
    }

    public static GraceMode byName(String name)
    {   return EnumHelper.byName(values(), name);
    }
}
