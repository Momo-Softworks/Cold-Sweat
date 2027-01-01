package com.momosoftworks.coldsweat.client.gui.config;

import java.util.Arrays;
import net.minecraft.util.text.TranslationTextComponent;
import com.momosoftworks.coldsweat.client.event.TooltipHandler;
import com.momosoftworks.coldsweat.client.gui.config.pages.*;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.config.spec.ClientSettingsConfig;
import com.momosoftworks.coldsweat.core.network.message.SyncConfigSettingsMessage;
import com.momosoftworks.coldsweat.core.network.message.SyncPreferencesMessage;
import com.momosoftworks.coldsweat.util.registries.ModItems;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import com.momosoftworks.coldsweat.core.network.ColdSweatPacketHandler;
import net.minecraft.nbt.CompoundNBT;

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

    public static final List<ConfigTab> TABS = new ArrayList<>(Arrays.asList(
            createTab("gameplay", () -> ModItems.THERMOMETER, ConfigPageGameplay::new),
            createTab("difficulty", () -> Items.IRON_SWORD, ConfigPageDifficulty::new),
            createTab("temp_effects", () -> Items.LAVA_BUCKET, ConfigPageTempEffects::new),
            createTab("client", () -> Items.REDSTONE_LAMP, ConfigPageClient::new),
            createTab("hud", () -> Items.PAINTING, ConfigPageHud::new),
            createTab("items", () -> ModItems.GOAT_FUR, ConfigPageInsulators::new, ConfigPageFoodTemps::new, ConfigPageItemTemps::new, ConfigPageFuelItems::new),
            createTab("world", () -> Items.GRASS_BLOCK, ConfigPageBlockTemps::new, ConfigPageBiomeTemps::new)));
    private static ConfigTab SELECTED_TAB = TABS.get(0);
    // The settings that were last sent to or received from the server
    private static CompoundNBT SYNCED_SETTINGS = new CompoundNBT();

    public static final Supplier<Integer> SHIFT_AMOUNT = () -> TooltipHandler.isShiftDown() ? Screen.hasControlDown() ? 100 : 10 : 1;

    @SafeVarargs
    private static ConfigTab createTab(String name, Supplier<Item> icon, Function<Screen, AbstractConfigPage>... pages)
    {   return new ConfigTab(new TranslationTextComponent("cold_sweat.config.tab." + name), () -> new ItemStack(icon.get()), Arrays.asList(pages));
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
        MC.setScreen(tab.createPage(parentScreen));
    }

    public static void onSettingsReceived()
    {   SYNCED_SETTINGS = ConfigSettings.encode(RegistryHelper.getDynamicRegistries());
    }

    public static void saveConfig()
    {
        DynamicRegistries registryAccess = RegistryHelper.getDynamicRegistries();
        if (Minecraft.getInstance().player != null)
        {
            // This replaces all of the server's settings, so only send it if something was changed
            CompoundNBT settings = ConfigSettings.encode(registryAccess);
            if (!settings.equals(SYNCED_SETTINGS))
            {   SYNCED_SETTINGS = settings;
                ColdSweatPacketHandler.INSTANCE.sendToServer(new SyncConfigSettingsMessage(registryAccess));
            }
            ColdSweatPacketHandler.INSTANCE.sendToServer(SyncPreferencesMessage.create());
        }
        ClientSettingsConfig.writeAndSave();
    }
}
