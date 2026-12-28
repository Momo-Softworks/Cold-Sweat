package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.mojang.datafixers.util.Either;
import net.minecraft.util.Util;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.Registry;

import java.util.List;

/**
 * Displays the type of object that a config is for
 */
public interface ConfigElementRenderer<E>
{
    ConfigElementRenderer<Item> ITEM = new ConfigElementRenderer<>()
    {
        @Override
        public void render(GuiGraphicsExtractor graphics, Item item, int x, int y)
        {   graphics.item(new ItemStack(item), x, y);
        }

        @Override
        public Component getName(Item item)
        {   return new ItemStack(item).getItemName();
        }
    };

    ConfigElementRenderer<Block> BLOCK = new ConfigElementRenderer<>()
    {
        @Override
        public void render(GuiGraphicsExtractor graphics, Block block, int x, int y)
        {   BlockIconRenderer.render(graphics, block, x, y);
        }

        @Override
        public Component getName(Block block)
        {   return block.getName();
        }
    };

    void render(GuiGraphicsExtractor graphics, E element, int x, int y);

    Component getName(E element);

    /**
     * Cycles through the given elements
     */
    default void render(GuiGraphicsExtractor graphics, List<E> elements, int x, int y)
    {
        if (!elements.isEmpty())
        {   this.render(graphics, elements.get((int) (Util.getMillis() / 1000 % elements.size())), x, y);
        }
    }

    default Component getName(Either<TagKey<E>, E> element, Registry<E> registry)
    {   return element.map(tag -> Component.literal("#" + tag.location()), value -> value == null ? Component.literal("*") : this.getName(value));
    }
}
