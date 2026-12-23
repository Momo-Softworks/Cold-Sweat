package com.momosoftworks.coldsweat.client.gui.config.pages;

import net.minecraft.network.chat.TranslatableComponent;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.event.DrawConfigButton;
import com.momosoftworks.coldsweat.client.event.RegisterItemOverrides;
import com.momosoftworks.coldsweat.client.gui.Overlays;
import com.momosoftworks.coldsweat.client.gui.config.AbstractConfigPage;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.util.registries.ModItems;
import com.momosoftworks.coldsweat.util.serialization.DynamicHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.OptionsScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

public class ConfigPageClient extends AbstractConfigPage
{
    public ConfigPageClient(Screen parentScreen)
    {   super(parentScreen);
    }

    @Override
    public Component leftSectionTitle()
    {   return new TranslatableComponent("cold_sweat.config.section.preference");
    }

    @Override
    public Component rightSectionTitle()
    {   return new TranslatableComponent("cold_sweat.config.section.visual");
    }

    @Override
    protected void init()
    {
        super.init();

        // Units
        this.addButton("units", Side.LEFT, () -> new TranslatableComponent("cold_sweat.config.units.name").append(": ").append(ConfigSettings.UNITS.get().getFullName()),
        button ->
        {
            Player player = Minecraft.getInstance().player;

            Temperature.Units oldUnits = ConfigSettings.UNITS.get();
            ConfigSettings.UNITS.set(ConfigSettings.UNITS.get() == Temperature.Units.C ? Temperature.Units.F : Temperature.Units.C);

            // Update the world temp. gauge when the button is pressed
            if (player != null)
            {   Overlays.setWorldTempInstant(Temperature.convert(Overlays.WORLD_TEMP, oldUnits, ConfigSettings.UNITS.get(), true));
            }
        }, false, false, true, new TranslatableComponent("cold_sweat.config.units.desc"));

        // Temp Offset
        this.addDecimalInput("temp_offset", Side.LEFT, new TranslatableComponent("cold_sweat.config.temp_offset.name"),
                             value -> ConfigSettings.TEMP_OFFSET.set(value.intValue()),
                             input -> input.setValue(String.valueOf(ConfigSettings.TEMP_OFFSET.get())),
                             false, false, true, new TranslatableComponent("cold_sweat.config.temp_offset.desc"));

        // High Contrast
        this.addButton("high_contrast", Side.LEFT, () -> getToggleButtonText(new TranslatableComponent("cold_sweat.config.high_contrast.name"), ConfigSettings.HIGH_CONTRAST.get()),
                button -> ConfigSettings.HIGH_CONTRAST.set(!ConfigSettings.HIGH_CONTRAST.get()),
                false, false, true, new TranslatableComponent("cold_sweat.config.high_contrast.desc"));

        // Config Button Repositioning Screen
        this.addButton("button_position", Side.LEFT, () -> new TranslatableComponent("cold_sweat.config.config_button_pos.name"),
                       button ->
                       {
                           DrawConfigButton.EDIT_MODE = true;
                           this.minecraft.setScreen(new OptionsScreen(this, this.minecraft.options));
                       },
                       false, false, true, new TranslatableComponent("cold_sweat.config.config_button_pos.desc"));

        // Distortion Effects
        this.addButton("distortion_effects", Side.RIGHT, () -> getToggleButtonText(new TranslatableComponent("cold_sweat.config.distortion.name"), ConfigSettings.DISTORTION_EFFECTS.get()),
                button ->
                {   ConfigSettings.DISTORTION_EFFECTS.set(!ConfigSettings.DISTORTION_EFFECTS.get());
                },
                false, false, true, new TranslatableComponent("cold_sweat.config.distortion.desc"));

        // Show Water Effect
        this.addButton("show_water_effect", Side.RIGHT, () -> getEnumButtonText(new TranslatableComponent("cold_sweat.config.show_water_effect.name"), ConfigSettings.WATER_EFFECT_SETTING.get()),
                button -> ConfigSettings.WATER_EFFECT_SETTING.set(getNextCycle(ConfigSettings.WATER_EFFECT_SETTING.get())),
                false, false, true, new TranslatableComponent("cold_sweat.config.show_water_effect.desc"));

        // Animate Soulspring Lamp
        this.addButton("animate_soulspring_lamp", Side.RIGHT,
                       () -> getToggleButtonText(new TranslatableComponent("cold_sweat.config.animate_soulspring_lamp.name"), ConfigSettings.ANIMATED_SOULSPRING_LAMP_MODEL.get()),
                       button ->
                       {
                           DynamicHolder<Boolean> setting = ConfigSettings.ANIMATED_SOULSPRING_LAMP_MODEL;
                           setting.set(!setting.get());
                           if (!setting.get())
                           {    ItemProperties.register(ModItems.SOULSPRING_LAMP, new ResourceLocation(ColdSweat.MOD_ID, "soulspring_state"), RegisterItemOverrides.SOULSPRING_LAMP_PROPERTIES);
                           }
                           else RegisterItemOverrides.unregister(ModItems.SOULSPRING_LAMP);
                       },
                       false, false, true, new TranslatableComponent("cold_sweat.config.animate_soulspring_lamp.desc"));

        // Source Debug
        this.addButton("source_debug", Side.RIGHT, () -> getToggleButtonText(new TranslatableComponent("cold_sweat.config.source_debug.name"), ConfigSettings.HEARTH_DEBUG.get()),
                       button -> ConfigSettings.HEARTH_DEBUG.set(!ConfigSettings.HEARTH_DEBUG.get()),
                       false, false, true, new TranslatableComponent("cold_sweat.config.source_debug.desc"));
    }
}
