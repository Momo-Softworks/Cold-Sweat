package com.momosoftworks.coldsweat.client.gui.config.editor;

import net.minecraftforge.registries.IForgeRegistryEntry;
import net.minecraft.util.text.StringTextComponent;
import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.util.serialization.TagKey;
import net.minecraft.util.Util;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.tags.ITag;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.block.Block;
import net.minecraftforge.registries.IForgeRegistry;

import java.util.List;

/**
 * Displays the type of object that a config is for
 */
public interface ConfigElementRenderer<E extends IForgeRegistryEntry<E>>
{
    ConfigElementRenderer<Item> ITEM = new ConfigElementRenderer<Item>()
    {
        @Override
        public void render(GuiGraphics graphics, Item item, int x, int y)
        {   graphics.renderItem(new ItemStack(item), x, y);
        }

        @Override
        public ITextComponent getName(Item item)
        {   return item.getDescription();
        }
    };

    ConfigElementRenderer<Block> BLOCK = new ConfigElementRenderer<Block>()
    {
        @Override
        public void render(GuiGraphics graphics, Block block, int x, int y)
        {   BlockIconRenderer.render(graphics, block, x, y);
        }

        @Override
        public ITextComponent getName(Block block)
        {   return block.getName();
        }
    };

    void render(GuiGraphics graphics, E element, int x, int y);

    ITextComponent getName(E element);

    /**
     * Cycles through the given elements
     */
    default void render(GuiGraphics graphics, List<E> elements, int x, int y)
    {
        if (!elements.isEmpty())
        {   this.render(graphics, elements.get((int) (Util.getMillis() / 1000 % elements.size())), x, y);
        }
    }

    default ITextComponent getName(Either<ITag<E>, E> element, IForgeRegistry<E> registry)
    {   return element.map(tag -> new StringTextComponent("#" + TagKey.getLocation(registry, tag)), value -> value == null ? new StringTextComponent("*") : this.getName(value));
    }
}
