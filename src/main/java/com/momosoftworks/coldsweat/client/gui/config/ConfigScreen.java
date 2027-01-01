package com.momosoftworks.coldsweat.client.gui.config;

import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import com.momosoftworks.coldsweat.client.event.TooltipHandler;
import com.momosoftworks.coldsweat.client.gui.config.pages.*;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.config.spec.ClientSettingsConfig;
import com.momosoftworks.coldsweat.core.network.message.SyncConfigSettingsMessage;
import com.momosoftworks.coldsweat.core.network.message.SyncPreferencesMessage;
import com.momosoftworks.coldsweat.core.init.ModItems;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

public class ConfigScreen
{
    public static final int TITLE_Y = 16;
    public static final int BOTTOM_BUTTON_Y_OFFSET = 26;
    public static final int OPTION_SIZE = 25;
    public static final int BOTTOM_BUTTON_WIDTH = 150;

    public static Minecraft MC = Minecraft.getInstance();

    public static DecimalFormat TWO_PLACES = new DecimalFormat("#.##");

    public static final List<ConfigTab> TABS = new ArrayList<>(List.of(
            createTab("gameplay", () -> ModItems.THERMOMETER.value(), ConfigPageGameplay::new),
            createTab("difficulty", () -> Items.IRON_SWORD, ConfigPageDifficulty::new),
            createTab("temp_effects", () -> Items.LAVA_BUCKET, ConfigPageTempEffects::new),
            createTab("client", () -> Items.REDSTONE_LAMP, ConfigPageClient::new),
            createTab("hud", () -> Items.PAINTING, ConfigPageHud::new),
            createTab("items", () -> ModItems.GOAT_FUR.value(), ConfigPageInsulators::new, ConfigPageFoodTemps::new, ConfigPageItemTemps::new, ConfigPageFuelItems::new),
            createTab("world", () -> Items.GRASS_BLOCK, ConfigPageBlockTemps::new, ConfigPageBiomeTemps::new)));
    private static ConfigTab SELECTED_TAB = TABS.get(0);
    // The settings that were last sent to or received from the server
    private static CompoundTag SYNCED_SETTINGS = new CompoundTag();

    public static final Supplier<Integer> SHIFT_AMOUNT = () -> TooltipHandler.isShiftDown() ? Minecraft.getInstance().hasControlDown() ? 100 : 10 : 1;

    @SafeVarargs
    private static ConfigTab createTab(String name, Supplier<Item> icon, Function<Screen, AbstractConfigPage>... pages)
    {   return new ConfigTab(Component.translatable("cold_sweat.config.tab." + name), () -> new ItemStack(icon.get()), List.of(pages));
    }

    public static ConfigTab getSelectedTab()
    {   return SELECTED_TAB;
    }

    public static void open(Screen parentScreen)
    {
        TABS.forEach(tab -> tab.setCurrentPage(0));
        openTab(TABS.get(0), parentScreen);
    }

    public static void openTab(ConfigTab tab, Screen parentScreen)
    {
        SELECTED_TAB = tab;
        MC.gui.setScreen(tab.createPage(parentScreen));
    }

    public static void onSettingsReceived()
    {   SYNCED_SETTINGS = ConfigSettings.encode(RegistryHelper.getRegistryAccess());
    }

    public static void saveConfig()
    {
        RegistryAccess registryAccess = RegistryHelper.getRegistryAccess();
        if (Minecraft.getInstance().player != null)
        {
            // This replaces all of the server's settings, so only send it if something was changed
            CompoundTag settings = ConfigSettings.encode(registryAccess);
            if (!settings.equals(SYNCED_SETTINGS))
            {   SYNCED_SETTINGS = settings;
                ClientPacketDistributor.sendToServer(new SyncConfigSettingsMessage(registryAccess));
            }
            ClientPacketDistributor.sendToServer(SyncPreferencesMessage.create());
        }
        ClientSettingsConfig.writeAndSave();
    }
}
