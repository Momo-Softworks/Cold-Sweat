package com.momosoftworks.coldsweat.client.gui.config.editor;

import net.minecraftforge.registries.IForgeRegistryEntry;
import net.minecraft.network.chat.TextComponent;
import com.mojang.datafixers.util.Either;
import net.minecraft.Util;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.core.Registry;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;

import java.util.List;

/**
 * Displays the type of object that a config is for
 */
public interface ConfigElementRenderer<E extends IForgeRegistryEntry<E>>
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
            ResourceLocation id = RegistryHelper.getRegistry(Registry.BIOME_REGISTRY).getKey(biome);
            String descriptionId = Util.makeDescriptionId("biome", id);
            return Language.getInstance().has(descriptionId) ? new TranslatableComponent(descriptionId) : new TextComponent(String.valueOf(id));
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
    {   return element.map(tag -> new TextComponent("#" + tag.location()), value -> value == null ? new TextComponent("*") : this.getName(value));
    }
}
