package com.momosoftworks.coldsweat.client.gui.config.pages;

import net.minecraft.util.text.TranslationTextComponent;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.gui.config.AbstractConfigPage;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.ITextComponent;

public class ConfigPageGameplay extends AbstractConfigPage
{
    public ConfigPageGameplay(Screen parentScreen)
    {   super(parentScreen);
    }

    @Override
    public ITextComponent leftSectionTitle()
    {   return new TranslationTextComponent("cold_sweat.config.section.temperature_details");
    }

    @Override
    public ITextComponent rightSectionTitle()
    {   return new TranslationTextComponent("cold_sweat.config.section.other");
    }

    @Override
    protected void init()
    {
        super.init();

        Temperature.Units units = ConfigSettings.UNITS.get();

        // Max Temperature
        this.addDecimalInput("max_temp", Side.LEFT, new TranslationTextComponent("cold_sweat.config.max_temperature.name").append(" ").append(units.getFormattedName()),
                value -> ConfigSettings.MAX_TEMP.set(Temperature.convert(value, units, Temperature.Units.MC, true)),
                input -> input.setValue(String.valueOf(Temperature.convert(ConfigSettings.MAX_TEMP.get(), Temperature.Units.MC, units, true))),
                true, false, false, new TranslationTextComponent("cold_sweat.config.max_temperature.desc"));

        // Min Temperature
        this.addDecimalInput("min_temp", Side.LEFT, new TranslationTextComponent("cold_sweat.config.min_temperature.name").append(" ").append(units.getFormattedName()),
                value -> ConfigSettings.MIN_TEMP.set(Temperature.convert(value, units, Temperature.Units.MC, true)),
                input -> input.setValue(String.valueOf(Temperature.convert(ConfigSettings.MIN_TEMP.get(), Temperature.Units.MC, units, true))),
                true, false, false, new TranslationTextComponent("cold_sweat.config.min_temperature.desc"));

        // Temp Damage
        this.addDecimalInput("temp_damage", Side.LEFT, new TranslationTextComponent("cold_sweat.config.temp_damage.name"),
                value -> ConfigSettings.TEMP_DAMAGE.set(value),
                input -> input.setValue(String.valueOf(ConfigSettings.TEMP_DAMAGE.get())),
                true, true, false, new TranslationTextComponent("cold_sweat.config.temp_damage.desc"));

        // Temp Hurt Interval
        this.addDecimalInput("temp_damage_interval", Side.LEFT, new TranslationTextComponent("cold_sweat.config.temp_damage_interval.name"),
                value -> ConfigSettings.TEMPERATURE_HURT_INTERVAL.set(value.intValue()),
                input -> input.setValue(String.valueOf(ConfigSettings.TEMPERATURE_HURT_INTERVAL.get())),
                true, true, false, new TranslationTextComponent("cold_sweat.config.temp_damage_interval.desc"));

        // Rate Multiplier
        this.addDecimalInput("rate", Side.LEFT, new TranslationTextComponent("cold_sweat.config.temperature_rate.name"),
                value -> ConfigSettings.TEMP_RATE.set(Math.max(0, value)),
                input -> input.setValue(String.valueOf(ConfigSettings.TEMP_RATE.get())),
                true, true, false, new TranslationTextComponent("cold_sweat.config.temperature_rate.desc"));

        this.addEmptySpace(Side.LEFT, 0.5);

        // Grace Period Mode
        this.addButton("grace_toggle", Side.LEFT,
                       () -> new TranslationTextComponent("cold_sweat.config.grace_period.name").append(": ").append(ConfigSettings.GRACE_SETTING.get().getFormattedName()),
                       button -> ConfigSettings.GRACE_SETTING.set(getNextCycle(ConfigSettings.GRACE_SETTING.get())),
                       true, false, false, new TranslationTextComponent("cold_sweat.config.grace_period.desc"));

        // Grace Period Length
        this.addDecimalInput("grace_length", Side.LEFT, new TranslationTextComponent("cold_sweat.config.grace_period_length.name"),
                             value -> ConfigSettings.GRACE_LENGTH.set(value.intValue()),
                             input -> input.setValue(ConfigSettings.GRACE_LENGTH.get() + ""),
                             true, false, false, new TranslationTextComponent("cold_sweat.config.grace_period_length.desc_1"),
                             new TranslationTextComponent("cold_sweat.config.grace_period_length.desc_2").withStyle(TextFormatting.DARK_GRAY));

        // Show Grace Effect
        this.addButton("show_grace", Side.LEFT,
                       () -> getToggleButtonText(new TranslationTextComponent("cold_sweat.config.show_grace.name"), ConfigSettings.SHOW_GRACE.get()),
                       button -> ConfigSettings.SHOW_GRACE.set(!ConfigSettings.SHOW_GRACE.get()),
                       true, false, false, new TranslationTextComponent("cold_sweat.config.show_grace.desc"));

        // Misc. Settings
        this.addButton("require_thermometer", Side.RIGHT,
                () -> getToggleButtonText(new TranslationTextComponent("cold_sweat.config.require_thermometer.name"), ConfigSettings.REQUIRE_THERMOMETER.get()),
                button -> ConfigSettings.REQUIRE_THERMOMETER.set(!ConfigSettings.REQUIRE_THERMOMETER.get()),
                true, true, false, new TranslationTextComponent("cold_sweat.config.require_thermometer.desc"));

        this.addButton("use_peaceful", Side.RIGHT,
                () -> getToggleButtonText(new TranslationTextComponent("cold_sweat.config.use_peaceful.name"), ConfigSettings.USE_PEACEFUL_MODE.get()),
                button -> ConfigSettings.USE_PEACEFUL_MODE.set(!ConfigSettings.USE_PEACEFUL_MODE.get()),
                true, true, false, new TranslationTextComponent("cold_sweat.config.use_peaceful.desc"));

        // Check sleep conditions
        this.addButton("check_sleep_conditions", Side.RIGHT,
                       () -> getToggleButtonText(new TranslationTextComponent("cold_sweat.config.check_sleep_conditions.name"), ConfigSettings.CHECK_SLEEP_CONDITIONS.get()),
                       button -> ConfigSettings.CHECK_SLEEP_CONDITIONS.set(!ConfigSettings.CHECK_SLEEP_CONDITIONS.get()),
                       true, false, false, new TranslationTextComponent("cold_sweat.config.check_sleep_conditions.desc"));

        // Modifier Tick Rate
        this.addSliderButton("modifier_tick_rate", Side.RIGHT,
                             () -> getSliderPercentageText(new TranslationTextComponent("cold_sweat.config.modifier_tick_rate.name"), ConfigSettings.MODIFIER_TICK_RATE.get(), 10),
                             0.1, 1,
                             (value, button) -> ConfigSettings.MODIFIER_TICK_RATE.set(value),
                             (button) -> button.setValue(CSMath.blend(0, 1, ConfigSettings.MODIFIER_TICK_RATE.get(), 0.1, 1)),
                             true, false,
                             new TranslationTextComponent("cold_sweat.config.modifier_tick_rate.desc"));

        this.addEmptySpace(Side.RIGHT, 0.5);

        // Smart Hearth
        this.addButton("smart_hearth", Side.RIGHT, () -> getToggleButtonText(new TranslationTextComponent("cold_sweat.config.smart_source.name", new TranslationTextComponent("block.cold_sweat.hearth_bottom").getString()),
                                                                            ConfigSettings.SMART_HEARTH.get()),
                       button -> ConfigSettings.SMART_HEARTH.set(!ConfigSettings.SMART_HEARTH.get()),
                       true, false, false, new TranslationTextComponent("cold_sweat.config.smart_source.desc"));

        // Smart Boiler
        this.addButton("smart_boiler", Side.RIGHT, () -> getToggleButtonText(new TranslationTextComponent("cold_sweat.config.smart_source.name", new TranslationTextComponent("block.cold_sweat.boiler").getString()),
                                                                            ConfigSettings.SMART_BOILER.get()),
                       button -> ConfigSettings.SMART_BOILER.set(!ConfigSettings.SMART_BOILER.get()),
                       true, false, false, new TranslationTextComponent("cold_sweat.config.smart_source.desc"));

        // Smart Icebox
        this.addButton("smart_icebox", Side.RIGHT, () -> getToggleButtonText(new TranslationTextComponent("cold_sweat.config.smart_source.name", new TranslationTextComponent("block.cold_sweat.icebox").getString()),
                                                                            ConfigSettings.SMART_ICEBOX.get()),
                       button -> ConfigSettings.SMART_ICEBOX.set(!ConfigSettings.SMART_ICEBOX.get()),
                       true, false, false, new TranslationTextComponent("cold_sweat.config.smart_source.desc"));
    }
}
