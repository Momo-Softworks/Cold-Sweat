package com.momosoftworks.coldsweat.client.event;

import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.client.gui.config.AbstractConfigPage;
import com.momosoftworks.coldsweat.client.gui.config.ConfigScreen;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.core.event.TaskScheduler;
import com.momosoftworks.coldsweat.core.network.ModPacketHandlers;
import com.momosoftworks.coldsweat.core.network.message.ClientConfigAskMessage;
import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector2i;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

@EventBusSubscriber(Dist.CLIENT)
public class DrawConfigButton
{
    public static boolean EDIT_MODE = false;

    @SubscribeEvent
    public static void eventHandler(ScreenEvent.Init.Post event)
    {
        if (event.getScreen() instanceof OptionsScreen && ConfigSettings.SHOW_CONFIG_BUTTON.get())
        {
            // The offset from the config
            Supplier<Vector2i> buttonPos = () -> ConfigSettings.CONFIG_BUTTON_POS.get();
            AtomicInteger xOffset = new AtomicInteger(buttonPos.get().x());
            AtomicInteger yOffset = new AtomicInteger(buttonPos.get().y());
            Screen screen = event.getScreen();
            IntSupplier buttonX = () -> screen.width / 2 - 183;
            IntSupplier buttonY = () -> screen.height / 6 + 110;

            if (xOffset.get() + buttonX.getAsInt() < -1 || yOffset.get() + buttonY.getAsInt() < -1)
            {   xOffset.set(0);
                yOffset.set(0);
                ConfigSettings.CONFIG_BUTTON_POS.set(new Vector2i(0, 0));
            }

            // Main config button
            ImageButton mainButton = new AnchoredButton(() -> buttonX.getAsInt() + xOffset.get(), () -> buttonY.getAsInt() + yOffset.get(), 24, 24, AbstractConfigPage.CONFIG_BUTTON_SPRITES,
                                     button ->
                                     {
                                         if (Minecraft.getInstance().player != null)
                                         {   ClientPacketDistributor.sendToServer(new ClientConfigAskMessage(Minecraft.getInstance().player.getUUID()));
                                         }
                                     });
            if (Minecraft.getInstance().level == null)
            {
                mainButton.active = false;
                mainButton.setTooltip(Tooltip.create(Component.translatable("tooltip.cold_sweat.config.must_be_in_game").withStyle(ChatFormatting.RED)));
            }
            // Add main button
            event.addListener(mainButton);

            // Reconfigure the options screen with controls for the position of the config button
            if (EDIT_MODE)
            {
                Runnable saveAndClamp = () ->
                {   xOffset.set(CSMath.clamp(xOffset.get(), -buttonX.getAsInt(), screen.width - mainButton.getWidth() - buttonX.getAsInt()));
                    yOffset.set(CSMath.clamp(yOffset.get(), -buttonY.getAsInt(), screen.height - mainButton.getHeight() - buttonY.getAsInt()));
                    ConfigSettings.CONFIG_BUTTON_POS.set(new Vector2i(xOffset.get(), yOffset.get()));
                };

                AtomicReference<AbstractButton> doneButtonAtomic = new AtomicReference<>(null);
                // Disable all other buttons
                screen.children().forEach(child ->
                {
                    // Don't disable "Done" button
                    if (child instanceof AbstractButton button)
                    {
                        boolean isDoneButton = button.getMessage().getString().equals(CommonComponents.GUI_DONE.getString());
                        if (!isDoneButton)
                        {   button.active = false;
                        }
                        else
                        {   doneButtonAtomic.set(button);
                            button.setWidth(button.getWidth() - 72);
                        }
                    }
                    if (child instanceof AbstractSliderButton slider)
                    {   slider.active = false;
                    }
                });

                if (doneButtonAtomic.get() == null) return;
                AbstractButton doneButton = doneButtonAtomic.get();

                // Create "left" button
                ImageButton leftButton = new AnchoredButton(() -> doneButton.getX() + doneButton.getWidth() + 2, () -> doneButton.getY(), 14, 20,
                                     AbstractConfigPage.DIRECTION_LEFT_SPRITES,
                                     button ->
                                     {   xOffset.set(xOffset.get() - ConfigScreen.SHIFT_AMOUNT.get());
                                         saveAndClamp.run();
                                     });
                // Add left button
                event.addListener(leftButton);

                // Create "up" button
                ImageButton upButton = new AnchoredButton(() -> leftButton.getX() + leftButton.getWidth(), () -> leftButton.getY(), 20, 10,
                                     AbstractConfigPage.DIRECTION_UP_SPRITES,
                                     button ->
                                     {   yOffset.set(yOffset.get() - ConfigScreen.SHIFT_AMOUNT.get());
                                         saveAndClamp.run();
                                     });
                // Add up button
                event.addListener(upButton);

                // Create "down" button
                ImageButton downButton = new AnchoredButton(() -> upButton.getX(), () -> upButton.getY() + upButton.getHeight(), 20, 10,
                                     AbstractConfigPage.DIRECTION_DOWN_SPRITES,
                                     button ->
                                     {   yOffset.set(yOffset.get() + ConfigScreen.SHIFT_AMOUNT.get());
                                         saveAndClamp.run();
                                     });
                // Add down button
                event.addListener(downButton);

                // Create "right" button
                ImageButton rightButton = new AnchoredButton(() -> upButton.getX() + upButton.getWidth(), () -> upButton.getY(), 14, 20,
                                     AbstractConfigPage.DIRECTION_RIGHT_SPRITES,
                                     button ->
                                     {   xOffset.set(xOffset.get() + ConfigScreen.SHIFT_AMOUNT.get());
                                         saveAndClamp.run();
                                     });
                // Add right button
                event.addListener(rightButton);

                // Create "reset" button
                ImageButton resetButton = new AnchoredButton(() -> rightButton.getX() + rightButton.getWidth() + 2, () -> rightButton.getY(), 20, 20,
                                     AbstractConfigPage.DIRECTION_RESET_SPRITES,
                                     button ->
                                     {   xOffset.set(0);
                                         yOffset.set(0);
                                         saveAndClamp.run();
                                     });
                // Add reset button
                event.addListener(resetButton);

                TaskScheduler.scheduleClient(() -> EDIT_MODE = false, 1);
            }
        }
    }

    /**
     * A button that follows its screen's layout, as {@link OptionsScreen} doesn't fire {@link ScreenEvent.Init} when it's resized
     */
    private static class AnchoredButton extends ImageButton
    {
        private final IntSupplier x;
        private final IntSupplier y;

        public AnchoredButton(IntSupplier x, IntSupplier y, int width, int height, WidgetSprites sprites, OnPress onPress)
        {   super(x.getAsInt(), y.getAsInt(), width, height, sprites, onPress);
            this.x = x;
            this.y = y;
        }

        @Override
        public int getX()
        {   return x.getAsInt();
        }

        @Override
        public int getY()
        {   return y.getAsInt();
        }
    }
}
