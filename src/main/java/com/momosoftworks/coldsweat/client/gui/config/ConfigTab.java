package com.momosoftworks.coldsweat.client.gui.config;

import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.item.ItemStack;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

public class ConfigTab
{
    private final ITextComponent name;
    private final Supplier<ItemStack> icon;
    private final List<Function<Screen, AbstractConfigPage>> pages;
    private int currentPage = 0;

    public ConfigTab(ITextComponent name, Supplier<ItemStack> icon, List<Function<Screen, AbstractConfigPage>> pages)
    {
        this.name = name;
        this.icon = icon;
        this.pages = pages;
    }

    public ITextComponent getName()
    {   return name;
    }
    public ItemStack getIcon()
    {   return icon.get();
    }
    public int getPageCount()
    {   return pages.size();
    }
    public int getCurrentPage()
    {   return currentPage;
    }
    public void setCurrentPage(int page)
    {   this.currentPage = CSMath.clamp(page, 0, pages.size() - 1);
    }

    public AbstractConfigPage createPage(Screen parentScreen)
    {   return pages.get(currentPage).apply(parentScreen);
    }
}
