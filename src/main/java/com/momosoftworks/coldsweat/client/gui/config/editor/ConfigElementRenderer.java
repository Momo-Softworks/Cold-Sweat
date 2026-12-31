package com.momosoftworks.coldsweat.client.gui.config.editor;

import net.minecraftforge.registries.IForgeRegistryEntry;
import net.minecraft.util.text.StringTextComponent;
import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.util.serialization.TagKey;
import net.minecraft.util.Util;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.tags.ITag;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.block.Block;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.LanguageMap;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.world.biome.Biome;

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

    ConfigElementRenderer<Biome> BIOME = new ConfigElementRenderer<Biome>()
    {
        @Override
        public void render(GuiGraphics graphics, Biome biome, int x, int y)
        {   BiomeIconRenderer.render(graphics, biome, x, y);
        }

        @Override
        public ITextComponent getName(Biome biome)
        {
            ResourceLocation id = RegistryHelper.getRegistry(Registry.BIOME_REGISTRY).getKey(biome);
            String descriptionId = Util.makeDescriptionId("biome", id);
            return LanguageMap.getInstance().has(descriptionId) ? new TranslationTextComponent(descriptionId) : new StringTextComponent(String.valueOf(id));
        }

        @Override
        public boolean showsNames()
        {   return true;
        }
    };

    void render(GuiGraphics graphics, E element, int x, int y);

    ITextComponent getName(E element);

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

    default ITextComponent getName(Either<ITag<E>, E> element, Registry<E> registry)
    {   return element.map(tag -> new StringTextComponent("#" + TagKey.getLocation(registry.key(), tag)), value -> value == null ? new StringTextComponent("*") : this.getName(value));
    }
}
