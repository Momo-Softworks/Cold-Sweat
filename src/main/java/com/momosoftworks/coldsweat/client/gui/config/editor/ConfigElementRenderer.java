package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.mojang.datafixers.util.Either;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.registries.IForgeRegistry;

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
        {
            Item item = block.asItem();
            if (item != Items.AIR)
            {   graphics.renderItem(new ItemStack(item), x, y);
                return;
            }
            // Blocks without items, like fluids and fire
            if (block instanceof LiquidBlock liquid)
            {
                IClientFluidTypeExtensions fluid = IClientFluidTypeExtensions.of(liquid.getFluid());
                TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(fluid.getStillTexture());
                int color = fluid.getTintColor();
                graphics.blit(x, y, 0, 16, 16, sprite, (color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, 1f);
                return;
            }
            graphics.blit(x, y, 0, 16, 16, Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(block.defaultBlockState()));
        }

        @Override
        public Component getName(Block block)
        {   return block.getName();
        }
    };

    void render(GuiGraphics graphics, E element, int x, int y);

    Component getName(E element);

    /**
     * Cycles through the given elements
     */
    default void render(GuiGraphics graphics, List<E> elements, int x, int y)
    {
        if (!elements.isEmpty())
        {   this.render(graphics, elements.get((int) (Util.getMillis() / 1000 % elements.size())), x, y);
        }
    }

    default Component getName(Either<TagKey<E>, E> element, IForgeRegistry<E> registry)
    {   return element.map(tag -> Component.literal("#" + tag.location()), value -> value == null ? Component.literal("*") : this.getName(value));
    }
}
