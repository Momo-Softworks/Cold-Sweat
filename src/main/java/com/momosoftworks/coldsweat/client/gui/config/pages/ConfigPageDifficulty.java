package com.momosoftworks.coldsweat.client.gui.config.pages;

import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.client.gui.config.AbstractConfigPage;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.text.DecimalFormat;
import java.util.Collections;
import java.util.List;

import static com.momosoftworks.coldsweat.config.ConfigSettings.Difficulty.*;

public class ConfigPageDifficulty extends AbstractConfigPage
{
    private static final String BLUE = ChatFormatting.BLUE.toString();
    private static final String RED = ChatFormatting.RED.toString();
    private static final String YEL = ChatFormatting.YELLOW.toString();
    private static final String CLEAR = ChatFormatting.RESET.toString();
    private static final String BOLD = ChatFormatting.BOLD.toString();
    private static final String U_LINE = ChatFormatting.UNDERLINE.toString();

    private static final List<Component> SUPER_EASY_DESCRIPTION = generateDescription(SUPER_EASY);
    private static final List<Component> EASY_DESCRIPTION = generateDescription(EASY);
    private static final List<Component> NORMAL_DESCRIPTION = generateDescription(NORMAL);
    private static final List<Component> HARD_DESCRIPTION = generateDescription(HARD);
    private static final List<Component> CUSTOM_DESCRIPTION = Collections.singletonList(
                    Component.translatable("cold_sweat.config.difficulty.description.custom"));

    static final Identifier CONFIG_BUTTONS_LOCATION = Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "textures/gui/screen/config_gui.png");

    private static final int LINE_HEIGHT = 14;

    private final boolean canEdit = hasPermission(true);
    private ConfigSettings.Difficulty difficulty = ConfigSettings.DIFFICULTY.get();

    public ConfigPageDifficulty(Screen parentScreen)
    {   super(parentScreen);
    }

    @Nullable
    @Override
    public Component leftSectionTitle()
    {   return null;
    }

    @Nullable
    @Override
    public Component rightSectionTitle()
    {   return null;
    }

    @Override
    protected Component getBottomButtonText()
    {   return canEdit ? Component.translatable("cold_sweat.config.save") : super.getBottomButtonText();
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

    public static List<Component> getListFor(ConfigSettings.Difficulty difficulty)
    {
        return switch (difficulty)
        {   case SUPER_EASY  -> SUPER_EASY_DESCRIPTION;
            case EASY   -> EASY_DESCRIPTION;
            case NORMAL -> NORMAL_DESCRIPTION;
            case HARD   -> HARD_DESCRIPTION;
            default -> CUSTOM_DESCRIPTION;
        };
    }

    private static List<Component> generateDescription(ConfigSettings.Difficulty difficulty)
    {
        return List.of(
                Component.translatable("cold_sweat.config.difficulty.description.min_temp", getTemperatureString(difficulty.getSetting(ColdSweat.createKey("min_temp")), BLUE)),
                Component.translatable("cold_sweat.config.difficulty.description.max_temp", getTemperatureString(difficulty.getSetting(ColdSweat.createKey("max_temp")), RED)),
                getRateComponent(difficulty),
                Component.translatable("cold_sweat.config.difficulty.description.world_temp_" + (difficulty.getSetting(ColdSweat.createKey("require_thermometer")) ? "off" : "on"), BOLD + U_LINE, CLEAR),
                Component.translatable("cold_sweat.config.difficulty.description.potions_" + (difficulty.getSetting(ColdSweat.createKey("ice_resistance_enabled")) ? "on" : "off"), BOLD + U_LINE, CLEAR));
    }

    private static String getTemperatureString(double temp, String color)
    {
        DecimalFormat df = new DecimalFormat("#.##");
        return color + df.format(Temperature.convert(temp, Temperature.Units.MC, Temperature.Units.F, true)) + CLEAR + " \u00B0F / "
             + color + df.format(Temperature.convert(temp, Temperature.Units.MC, Temperature.Units.C, true)) + CLEAR + " \u00B0C";
    }

    private static Component getRateComponent(ConfigSettings.Difficulty difficulty)
    {
        double rate = difficulty.getSetting(ColdSweat.createKey("temp_rate"));
        String key = rate < 1  ? "cold_sweat.config.difficulty.description.rate.decrease"
                   : rate == 1 ? "cold_sweat.config.difficulty.description.rate.normal"
                   : "cold_sweat.config.difficulty.description.rate.increase";

        return rate == 1 ? Component.translatable(key)
                         : Component.translatable(key, YEL + (Math.abs(1 - rate) * 100) + "%" + CLEAR);
    }

    public static int getDifficultyColor(ConfigSettings.Difficulty difficulty)
    {
        return switch (difficulty)
        {   case SUPER_EASY  -> 16777215;
            case EASY   -> 16768882;
            case NORMAL -> 16755024;
            case HARD   -> 16731202;
            default -> 10631158;
        };
    }

    @Override
    protected void init()
    {
        super.init();

        // Difficulty name
        this.addElement("difficulty_name", Side.LEFT, 16, (graphics, x, y, width, height, mouseX, mouseY, partialTick) ->
                graphics.centeredText(font, getFormattedName(difficulty), x + width / 2, y + 4, ClientOnlyHelper.legacyTextColor(getDifficultyColor(difficulty))));

        // Slider
        DifficultySlider slider = new DifficultySlider(0, 2);
        slider.active = canEdit;
        this.addElement("difficulty", Side.LEFT, 28, canEdit, List.of(slider))
            .onResize(width -> slider.setX((width - DifficultySlider.WIDTH) / 2));

        // Description
        this.addElement("difficulty_description", Side.LEFT, NORMAL_DESCRIPTION.size() * LINE_HEIGHT + 12, (graphics, x, y, width, height, mouseX, mouseY, partialTick) ->
        {
            List<String> lines = getListFor(difficulty).stream().map(line -> "\u2022 " + line.getString()).toList();
            int textWidth = lines.stream().mapToInt(font::width).max().orElse(0);
            int textX = x + (width - textWidth) / 2;
            int textY = y + 6;
            TooltipRenderUtil.extractTooltipBackground(graphics, textX, textY, textWidth, lines.size() * LINE_HEIGHT - 4, null);
            for (int i = 0; i < lines.size(); i++)
            {   graphics.text(font, lines.get(i), textX, textY + 1 + i * LINE_HEIGHT, ClientOnlyHelper.legacyTextColor(0xFFFFFF), true);
            }
        });
    }

    private class DifficultySlider extends AbstractWidget
    {
        static final int WIDTH = 156;

        DifficultySlider(int x, int y)
        {   super(x, y, WIDTH, 16, Component.translatable("cold_sweat.config.difficulty.name"));
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick)
        {
            boolean highlighted = this.active && this.isHoveredOrFocused();
            // Bar
            graphics.blit(RenderPipelines.GUI_TEXTURED, CONFIG_BUTTONS_LOCATION, this.getX() + 2, this.getY() + 5, 12, highlighted ? 134 : 128, 152, 6, 256, 256);
            // Head
            graphics.blit(RenderPipelines.GUI_TEXTURED, CONFIG_BUTTONS_LOCATION, this.getX() + difficulty.ordinal() * 37, this.getY(), highlighted ? 0 : 6, 128, 6, 16, 256, 256);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick)
        {   this.setDifficulty((int) Math.round(CSMath.blend(0, 4, event.x(), this.getX() + 2, this.getX() + 154)));
        }

        @Override
        protected void onDrag(MouseButtonEvent event, double dragX, double dragY)
        {   this.onClick(event, false);
        }

        @Override
        public boolean keyPressed(KeyEvent event)
        {
            if (event.key() != GLFW.GLFW_KEY_LEFT && event.key() != GLFW.GLFW_KEY_RIGHT) return false;
            this.setDifficulty(CSMath.clamp(difficulty.ordinal() + (event.key() == GLFW.GLFW_KEY_LEFT ? -1 : 1), 0, 4));
            return true;
        }

        private void setDifficulty(int index)
        {
            ConfigSettings.Difficulty newDifficulty = ConfigSettings.Difficulty.values()[index];
            if (newDifficulty != difficulty)
            {   Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createFixedRangeEvent(Identifier.parse("minecraft:block.note_block.hat"), 1.8f), 0.5f));
            }
            difficulty = newDifficulty;
        }

        @Override
        public void playDownSound(SoundManager soundManager) {}

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narration)
        {   narration.add(NarratedElementType.TITLE, Component.translatable("cold_sweat.config.difficulty.name").append(": ").append(getFormattedName(difficulty)));
        }
    }
}
