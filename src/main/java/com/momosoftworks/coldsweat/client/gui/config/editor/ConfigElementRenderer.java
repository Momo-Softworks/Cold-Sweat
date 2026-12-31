package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/**
 * Displays the type of object that a config is for
 */
public interface ConfigElementRenderer<E>
{
    ConfigElementRenderer<Item> ITEM = new ConfigElementRenderer<>()
    {
        @Override
        public void render(GuiGraphics graphics, Item item, int x, int y)
        {   graphics.renderItem(new ItemStack(item), x, y);
        }

        @Override
        public Component getName(Item item)
        {   return item.getDescription();
        }
    };

    ConfigElementRenderer<Block> BLOCK = new ConfigElementRenderer<>()
    {
        @Override
        public void render(GuiGraphics graphics, Block block, int x, int y)
        {   BlockIconRenderer.render(graphics, block, x, y);
        }

        @Override
        public Component getName(Block block)
        {   return block.getName();
        }
    };

    ConfigElementRenderer<Biome> BIOME = new ConfigElementRenderer<>()
    {
        @Override
        public void render(GuiGraphics graphics, Biome biome, int x, int y)
        {   BiomeIconRenderer.render(graphics, biome, x, y);
        }

        @Override
        public Component getName(Biome biome)
        {
            ResourceLocation id = RegistryHelper.getRegistry(Registries.BIOME).getKey(biome);
            return Component.translatableWithFallback(Util.makeDescriptionId("biome", id), String.valueOf(id));
        }

        @Override
        public boolean showsNames()
        {   return true;
        }
    };

    void render(GuiGraphics graphics, E element, int x, int y);

    Component getName(E element);

    /**
     * @return Whether the element picker is a list of names, for things that are hard to recognize by their icon
     */
    default boolean showsNames()
    {   return false;
    }

    /**
     * Cycles through the given elements
     */
    default void render(GuiGraphics graphics, List<E> elements, int x, int y)
    {
        if (!elements.isEmpty())
        {   this.render(graphics, elements.get((int) (Util.getMillis() / 1000 % elements.size())), x, y);
        }
    }

    default Component getName(Either<TagKey<E>, E> element, Registry<E> registry)
    {   return element.map(tag -> Component.literal("#" + tag.location()), value -> value == null ? Component.literal("*") : this.getName(value));
    }
}
