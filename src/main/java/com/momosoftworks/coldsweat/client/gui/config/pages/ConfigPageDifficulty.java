package com.momosoftworks.coldsweat.client.gui.config.pages;

import java.util.stream.Collectors;
import net.minecraft.util.text.TranslationTextComponent;
import com.mojang.blaze3d.matrix.MatrixStack;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.gui.config.AbstractConfigPage;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.widget.Widget;
import net.minecraft.client.audio.SoundHandler;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.audio.SimpleSound;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.text.*;

import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.text.DecimalFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static com.momosoftworks.coldsweat.config.ConfigSettings.Difficulty.*;

public class ConfigPageDifficulty extends AbstractConfigPage
{
    private static final String BLUE = TextFormatting.BLUE.toString();
    private static final String RED = TextFormatting.RED.toString();
    private static final String YEL = TextFormatting.YELLOW.toString();
    private static final String CLEAR = TextFormatting.RESET.toString();
    private static final String BOLD = TextFormatting.BOLD.toString();
    private static final String U_LINE = TextFormatting.UNDERLINE.toString();

    private static final List<TextComponent> SUPER_EASY_DESCRIPTION = generateDescription(SUPER_EASY);
    private static final List<TextComponent> EASY_DESCRIPTION = generateDescription(EASY);
    private static final List<TextComponent> NORMAL_DESCRIPTION = generateDescription(NORMAL);
    private static final List<TextComponent> HARD_DESCRIPTION = generateDescription(HARD);
    private static final List<TextComponent> CUSTOM_DESCRIPTION = Collections.singletonList(
                    new TranslationTextComponent("cold_sweat.config.difficulty.description.custom"));

    static final ResourceLocation CONFIG_BUTTONS_LOCATION = new ResourceLocation("cold_sweat:textures/gui/screen/config_gui.png");

    private static final int LINE_HEIGHT = 14;

    private final boolean canEdit = hasPermission(true);
    private ConfigSettings.Difficulty difficulty = ConfigSettings.DIFFICULTY.get();

    public ConfigPageDifficulty(Screen parentScreen)
    {   super(parentScreen);
    }

    @Nullable
    @Override
    public ITextComponent leftSectionTitle()
    {   return null;
    }

    @Nullable
    @Override
    public ITextComponent rightSectionTitle()
    {   return null;
    }

    @Override
    protected ITextComponent getBottomButtonText()
    {   return canEdit ? new TranslationTextComponent("cold_sweat.config.save") : super.getBottomButtonText();
    }

    @Override
    protected void onDonePressed()
    {
        if (canEdit)
        {   ConfigSettings.DIFFICULTY.set(difficulty);
            difficulty.load();
        }
        super.onDonePressed();
    }

    public static List<TextComponent> getListFor(ConfigSettings.Difficulty difficulty)
    {
        switch (difficulty)
        {   case SUPER_EASY : return SUPER_EASY_DESCRIPTION;
            case EASY   : return EASY_DESCRIPTION;
            case NORMAL : return NORMAL_DESCRIPTION;
            case HARD   : return HARD_DESCRIPTION;
            default : return CUSTOM_DESCRIPTION;
        }
    }

    private static List<TextComponent> generateDescription(ConfigSettings.Difficulty difficulty)
    {
        return Arrays.asList(
                new TranslationTextComponent("cold_sweat.config.difficulty.description.min_temp", getTemperatureString(difficulty.getSetting(ColdSweat.createKey("min_temp")), BLUE)),
                new TranslationTextComponent("cold_sweat.config.difficulty.description.max_temp", getTemperatureString(difficulty.getSetting(ColdSweat.createKey("max_temp")), RED)),
                new StringTextComponent(getRateComponent(difficulty).getString()),
                new StringTextComponent(new TranslationTextComponent("cold_sweat.config.difficulty.description.world_temp_"
                                                                  + (difficulty.getSetting(ColdSweat.createKey("require_thermometer")) ? "off" : "on"), BOLD + U_LINE, CLEAR).getString()),
                new StringTextComponent(new TranslationTextComponent("cold_sweat.config.difficulty.description.potions_"
                                                                  + (difficulty.getSetting(ColdSweat.createKey("ice_resistance_enabled")) ? "on" : "off"), BOLD + U_LINE, CLEAR).getString()));
    }

    private static String getTemperatureString(double temp, String color)
    {
        DecimalFormat df = new DecimalFormat("#.##");
        return color + df.format(Temperature.convert(temp, Temperature.Units.MC, Temperature.Units.F, true)) + CLEAR + " \u00B0F / "
             + color + df.format(Temperature.convert(temp, Temperature.Units.MC, Temperature.Units.C, true)) + CLEAR + " \u00B0C";
    }

    private static TextComponent getRateComponent(ConfigSettings.Difficulty difficulty)
    {
        double rate = difficulty.getSetting(ColdSweat.createKey("temp_rate"));
        String key = rate < 1  ? "cold_sweat.config.difficulty.description.rate.decrease"
                   : rate == 1 ? "cold_sweat.config.difficulty.description.rate.normal"
                   : "cold_sweat.config.difficulty.description.rate.increase";

        return rate == 1 ? new TranslationTextComponent(key)
                         : new TranslationTextComponent(key, YEL + (Math.abs(1 - rate) * 100) + "%" + CLEAR);
    }

    public static int getDifficultyColor(ConfigSettings.Difficulty difficulty)
    {
        switch (difficulty)
        {   case SUPER_EASY : return 16777215;
            case EASY   : return 16768882;
            case NORMAL : return 16755024;
            case HARD   : return 16731202;
            default : return 10631158;
        }
    }

    @Override
    protected void init()
    {
        super.init();

        // Difficulty name
        this.addElement("difficulty_name", Side.LEFT, 16, (graphics, x, y, width, height, mouseX, mouseY, partialTick) ->
                graphics.drawCenteredString(font, getFormattedName(difficulty), x + width / 2, y + 4, getDifficultyColor(difficulty)));

        // Slider
        DifficultySlider slider = new DifficultySlider(0, 2);
        slider.active = canEdit;
        this.addElement("difficulty", Side.LEFT, 28, canEdit, Arrays.asList(slider))
            .onResize(width -> slider.x = (width - DifficultySlider.WIDTH) / 2);

        // Description
        this.addElement("difficulty_description", Side.LEFT, NORMAL_DESCRIPTION.size() * LINE_HEIGHT + 12, (graphics, x, y, width, height, mouseX, mouseY, partialTick) ->
        {
            List<String> lines = getListFor(difficulty).stream().map(line -> "\u2022 " + line.getString()).collect(Collectors.toList());
            int textWidth = lines.stream().mapToInt(font::width).max().orElse(0);
            int textX = x + (width - textWidth) / 2;
            int textY = y + 6;
            graphics.renderTooltipBackground(textX, textY, textWidth, lines.size() * LINE_HEIGHT - 4, 0);
            for (int i = 0; i < lines.size(); i++)
            {   graphics.drawString(font, lines.get(i), textX, textY + 1 + i * LINE_HEIGHT, 0xFFFFFF, true);
            }
        });
    }

    private class DifficultySlider extends Widget
    {
        static final int WIDTH = 156;

        DifficultySlider(int x, int y)
        {   super(x, y, WIDTH, 16, new TranslationTextComponent("cold_sweat.config.difficulty.name"));
        }

        @Override
        public void renderButton(MatrixStack poseStack, int mouseX, int mouseY, float partialTick)
        {
            GuiGraphics graphics = new GuiGraphics(poseStack);
            boolean highlighted = this.active && this.isHovered();
            // Bar
            graphics.blit(CONFIG_BUTTONS_LOCATION, this.x + 2, this.y + 5, 12, highlighted ? 134 : 128, 152, 6);
            // Head
            graphics.blit(CONFIG_BUTTONS_LOCATION, this.x + difficulty.ordinal() * 37, this.y, highlighted ? 0 : 6, 128, 6, 16);
        }

        @Override
        public void onClick(double mouseX, double mouseY)
        {   this.setDifficulty((int) Math.round(CSMath.blend(0, 4, mouseX, this.x + 2, this.x + 154)));
        }

        @Override
        protected void onDrag(double mouseX, double mouseY, double dragX, double dragY)
        {   this.onClick(mouseX, mouseY);
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers)
        {
            if (keyCode != GLFW.GLFW_KEY_LEFT && keyCode != GLFW.GLFW_KEY_RIGHT) return false;
            this.setDifficulty(CSMath.clamp(difficulty.ordinal() + (keyCode == GLFW.GLFW_KEY_LEFT ? -1 : 1), 0, 4));
            return true;
        }

        private void setDifficulty(int index)
        {
            ConfigSettings.Difficulty newDifficulty = ConfigSettings.Difficulty.values()[index];
            if (newDifficulty != difficulty)
            {   Minecraft.getInstance().getSoundManager().play(SimpleSound.forUI(new SoundEvent(new ResourceLocation("minecraft:block.note_block.hat")), 1.8f, 0.5f));
            }
            difficulty = newDifficulty;
        }

        @Override
        public void playDownSound(SoundHandler soundManager) {}
    }
}
