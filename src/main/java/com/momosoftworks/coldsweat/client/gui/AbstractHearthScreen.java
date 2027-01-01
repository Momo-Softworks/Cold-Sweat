package com.momosoftworks.coldsweat.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.matrix.MatrixStack;
import com.mojang.datafixers.util.Pair;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.client.gui.config.AbstractConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.ConfigImageButton;
import com.momosoftworks.coldsweat.client.gui.util.WidgetSprites;
import com.momosoftworks.coldsweat.common.blockentity.HearthBlockEntity;
import com.momosoftworks.coldsweat.common.event.HearthSaveDataHandler;
import com.momosoftworks.coldsweat.core.network.ColdSweatPacketHandler;
import com.momosoftworks.coldsweat.core.network.message.DisableHearthParticlesMessage;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SimpleSound;
import net.minecraft.client.gui.AbstractGui;
import net.minecraft.client.gui.DisplayEffectsScreen;
import net.minecraft.client.gui.widget.button.ImageButton;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.container.Container;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;

@Mod.EventBusSubscriber(Dist.CLIENT)
public abstract class AbstractHearthScreen<T extends Container> extends DisplayEffectsScreen<T>
{
    public static final WidgetSprites PARTICLES_BUTTON_SPRITES = new WidgetSprites(new ResourceLocation(ColdSweat.MOD_ID, "textures/gui/sprites/hearth/particle_button_on.png"),
                                                                                      new ResourceLocation(ColdSweat.MOD_ID, "textures/gui/sprites/hearth/particle_button_off.png"),
                                                                                      new ResourceLocation(ColdSweat.MOD_ID, "textures/gui/sprites/hearth/particle_button_on_focus.png"),
                                                                                      new ResourceLocation(ColdSweat.MOD_ID, "textures/gui/sprites/hearth/particle_button_off_focus.png"));
    public static final WidgetSprites POWER_INDICATOR_SPRITES = new WidgetSprites(new ResourceLocation(ColdSweat.MOD_ID, "textures/gui/sprites/hearth/power_indicator_off.png"),
                                                                                     new ResourceLocation(ColdSweat.MOD_ID, "textures/gui/sprites/hearth/power_indicator_on.png"));
    public static final ResourceLocation HOT_FUEL_GAUGE  = new ResourceLocation(ColdSweat.MOD_ID, "textures/gui/sprites/hearth/fuel_gauge_hot.png");
    public static final ResourceLocation HOT_FUEL_GAUGE_EMPTY = new ResourceLocation(ColdSweat.MOD_ID, "textures/gui/sprites/hearth/fuel_gauge_hot_empty.png");
    public static final ResourceLocation COLD_FUEL_GAUGE = new ResourceLocation(ColdSweat.MOD_ID, "textures/gui/sprites/hearth/fuel_gauge_cold.png");
    public static final ResourceLocation COLD_FUEL_GAUGE_EMPTY = new ResourceLocation(ColdSweat.MOD_ID, "textures/gui/sprites/hearth/fuel_gauge_cold_empty.png");

    ImageButton particleButton = null;
    Pair<BlockPos, ResourceLocation> levelPos = Pair.of(this.getBlockEntity().getBlockPos(), this.getBlockEntity().getLevel().dimension().location());
    boolean hideParticles = HearthSaveDataHandler.DISABLED_HEARTHS.contains(levelPos);
    boolean hideParticlesOld = hideParticles;

    abstract HearthBlockEntity getBlockEntity();

    public AbstractHearthScreen(T screenContainer, PlayerInventory inv, ITextComponent title)
    {   super(screenContainer, inv, title);
    }

    @Override
    public void init()
    {   super.init();
        if (this.getBlockEntity().hasSmokestack())
        {
            particleButton = this.addButton(new ConfigImageButton(leftPos + 160, topPos + 8, 8, 7, PARTICLES_BUTTON_SPRITES, 8, 7, (button) ->
            {
                hideParticles = !hideParticles;
                // If particles are disabled, add the hearth to the list of disabled hearths
                if (hideParticles)
                {
                    HearthSaveDataHandler.DISABLED_HEARTHS.add(levelPos);
                    // Limit the number of disabled hearths to 64
                    if (HearthSaveDataHandler.DISABLED_HEARTHS.size() > 64)
                    {   HearthSaveDataHandler.DISABLED_HEARTHS.remove(HearthSaveDataHandler.DISABLED_HEARTHS.iterator().next());
                    }
                }
                // Otherwise, remove it from the list
                else
                {   HearthSaveDataHandler.DISABLED_HEARTHS.remove(levelPos);
                }

                AbstractConfigPage.setButtonImageX(((ImageButton) button), 176 + (!hideParticles ? 0 : 8));
            })
            {
                @Override
                public boolean mouseClicked(double mouseX, double mouseY, int button)
                {
                    if (this.active && this.visible && this.isValidClickButton(button) && this.clicked(mouseX, mouseY))
                    {
                        Minecraft.getInstance().getSoundManager().play(SimpleSound.forUI(SoundEvents.STONE_BUTTON_CLICK_ON, !hideParticles ? 1.5f : 1.9f, 0.75f));
                        this.onClick(mouseX, mouseY);
                        return true;
                    }
                    return false;
                }

                @Override
                public void renderToolTip(MatrixStack poseStack, int mouseX, int mouseY)
                {   AbstractHearthScreen.this.renderComponentTooltip(poseStack, Arrays.asList(new TranslationTextComponent("cold_sweat.screen.hearth.show_particles")), mouseX, mouseY);
                }

                @Override
                protected boolean isEnabled()
                {   return !hideParticles;
                }
            });
        }
    }

    @Override
    public void render(MatrixStack ps, int mouseX, int mouseY, float partialTicks)
    {
        this.renderBackground(ps);
        super.render(ps, mouseX, mouseY, partialTicks);
        this.renderTooltip(ps, mouseX, mouseY);
    }

    @Override
    public void onClose()
    {   super.onClose();
        if (this.minecraft.player != null && hideParticlesOld != hideParticles)
        {   ColdSweatPacketHandler.INSTANCE.sendToServer(new DisableHearthParticlesMessage(HearthSaveDataHandler.serializeDisabledHearths()));
        }
    }

    @SubscribeEvent
    public static void preventScreenShift(GuiScreenEvent.PotionShiftEvent event)
    {
        if (event.getGui() instanceof AbstractHearthScreen)
        {
            AbstractHearthScreen<?> screen = (AbstractHearthScreen<?>) event.getGui();
            if (screen.getBlockEntity().getEffects().isEmpty())
            {   event.setCanceled(true);
            }
        }
    }

    public static void renderFuelGauge(HearthBlockEntity.FuelType fuelType, MatrixStack poseStack, int x, int y, int fuel, int maxFuel)
    {
        ResourceLocation emptyTexture = fuelType == HearthBlockEntity.FuelType.HOT ? HOT_FUEL_GAUGE_EMPTY : COLD_FUEL_GAUGE_EMPTY;
        ResourceLocation fullTexture = fuelType == HearthBlockEntity.FuelType.HOT ? HOT_FUEL_GAUGE : COLD_FUEL_GAUGE;

        int maxGaugeHeight = 14;
        int gaugeHeight  = fuel <= 0 ? 0 : Math.round(CSMath.blend(2, 14, fuel, 0, maxFuel));

        Minecraft mc = Minecraft.getInstance();
        mc.textureManager.bind(emptyTexture);
        AbstractGui.blit(poseStack, x, y, 0, 0, 14, 14, 14, 14);
        mc.textureManager.bind(fullTexture);
        AbstractGui.blit(poseStack, x, y + (maxGaugeHeight-gaugeHeight),  0, maxGaugeHeight - gaugeHeight,  14, gaugeHeight, 14, 14);
    }

    protected void renderPowerIndicator(MatrixStack poseStack, int x, int y, boolean powered)
    {
        ResourceLocation sprite = POWER_INDICATOR_SPRITES.get(true, powered);
        Minecraft.getInstance().textureManager.bind(sprite);
        AbstractGui.blit(poseStack, x, y, 0, 0, 13, 4, 13, 4);
    }
}
