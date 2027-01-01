package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;

import java.util.List;

/**
 * Displays the type of object that a config is for
 */
public interface ConfigElementRenderer<E>
{
    float QUESTION_MARK_SCALE = 1.35f;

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

    ConfigElementRenderer<Biome> BIOME = new ConfigElementRenderer<>()
    {
        @Override
        public void render(GuiGraphicsExtractor graphics, Biome biome, int x, int y)
        {   BiomeIconRenderer.render(graphics, biome, x, y);
        }

        @Override
        public void renderMissing(GuiGraphicsExtractor graphics, ResourceKey<Biome> biome, int x, int y)
        {   BiomeIconRenderer.render(graphics, biome, x, y);
        }

        @Override
        public Component getName(Biome biome)
        {
            Identifier id = RegistryHelper.getRegistry(Registries.BIOME).getKey(biome);
            return Component.translatableWithFallback(Util.makeDescriptionId("biome", id), String.valueOf(id));
        }

        @Override
        public boolean showsNames()
        {   return true;
        }
    };

    void render(GuiGraphicsExtractor graphics, E element, int x, int y);

    Component getName(E element);

    /**
     * Draws a placeholder for something that doesn't exist
     */
    default void renderMissing(GuiGraphicsExtractor graphics, ResourceKey<E> key, int x, int y)
    {
        graphics.item(new ItemStack(Items.STONE), x, y);
        renderQuestionMark(graphics, x, y);
    }

    /**
     * Draws a question mark over the middle of an icon, with each of its pixels being the same size on the screen
     */
    static void renderQuestionMark(GuiGraphicsExtractor graphics, int x, int y)
    {
        // Items are drawn over everything else in the same layer
        graphics.nextStratum();
        float pixelSize = 1 / (graphics.pose().m00() * (float) Minecraft.getInstance().getWindow().getGuiScale());
        float scale = Math.max(1, Math.round(QUESTION_MARK_SCALE / pixelSize)) * pixelSize;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x + 8 - Math.round(2.5f * scale / pixelSize) * pixelSize, y + 8 - Math.round(3.5f * scale / pixelSize) * pixelSize);
        graphics.pose().scale(scale, scale);
        graphics.text(Minecraft.getInstance().font, "?", 0, 0, ClientOnlyHelper.legacyTextColor(0xFFFFFF), true);
        graphics.pose().popMatrix();
    }

    default Component getMissingName(ResourceKey<E> key)
    {   return Component.translatable("cold_sweat.config.editor.missing", key.identifier().toString()).withStyle(ChatFormatting.GOLD);
    }

    /**
     * @return Whether the element picker is a list of names, for things that are hard to recognize by their icon
     */
    default boolean showsNames()
    {   return false;
    }

    /**
     * Cycles through the given elements, followed by those that are missing
     */
    default void render(GuiGraphicsExtractor graphics, List<E> elements, List<ResourceKey<E>> missing, int x, int y)
    {
        int count = elements.size() + missing.size();
        if (count == 0) return;
        int index = (int) (Util.getMillis() / 1000 % count);
        if (index < elements.size())
        {   this.render(graphics, elements.get(index), x, y);
        }
        else this.renderMissing(graphics, missing.get(index - elements.size()), x, y);
    }

    default Component getName(Either<TagKey<E>, E> element, Registry<E> registry)
    {   return element.map(tag -> Component.literal("#" + tag.location()), value -> value == null ? Component.literal("*") : this.getName(value));
    }
}
