package com.momosoftworks.coldsweat.core.init;

import com.momosoftworks.coldsweat.ColdSweat;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import com.momosoftworks.coldsweat.client.gui.BoilerScreen;
import com.momosoftworks.coldsweat.client.gui.HearthScreen;
import com.momosoftworks.coldsweat.client.gui.IceboxScreen;
import com.momosoftworks.coldsweat.client.gui.SewingScreen;

public class ModScreens
{
    public static final DependentDeferredRegister.MenuScreen SCREENS = DependentDeferredRegister.createMenuScreens(ColdSweat.MOD_ID);

    static
    {
        SCREENS.registerScreen(ModMenus.BOILER_CONTAINER_TYPE, BoilerScreen::new);
        SCREENS.registerScreen(ModMenus.ICEBOX_CONTAINER_TYPE, IceboxScreen::new);
        SCREENS.registerScreen(ModMenus.SEWING_CONTAINER_TYPE, SewingScreen::new);
        SCREENS.registerScreen(ModMenus.HEARTH_CONTAINER_TYPE, HearthScreen::new);
    }
}
