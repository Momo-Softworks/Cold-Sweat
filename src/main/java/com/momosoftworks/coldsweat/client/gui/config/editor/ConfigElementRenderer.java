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
import net.minecraft.client.Minecraft;
import net.minecraft.item.Items;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.vector.Vector4f;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.LanguageMap;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.world.biome.Biome;

import java.util.List;

/**
 * Displays the type of object that a config is for
 */
public interface ConfigElementRenderer<E extends IForgeRegistryEntry<E>>
{
    float QUESTION_MARK_SCALE = 1.35f;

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
        public void renderMissing(GuiGraphics graphics, RegistryKey<Biome> biome, int x, int y)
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
     * Draws a placeholder for something that doesn't exist
     */
    default void renderMissing(GuiGraphics graphics, RegistryKey<E> key, int x, int y)
    {
        graphics.renderItem(new ItemStack(Items.STONE), x, y);
        renderQuestionMark(graphics, x, y);
    }

    /**
     * Draws a question mark over the middle of an icon, with each of its pixels being the same size on the screen
     */
    static void renderQuestionMark(GuiGraphics graphics, int x, int y)
    {
        Vector4f scaled = new Vector4f(1, 0, 0, 0);
        scaled.transform(graphics.pose().last().pose());
        float pixelSize = 1 / (scaled.x() * (float) Minecraft.getInstance().getWindow().getGuiScale());
        float scale = Math.max(1, Math.round(QUESTION_MARK_SCALE / pixelSize)) * pixelSize;
        graphics.pose().pushPose();
        graphics.pose().translate(x + 8 - Math.round(2.5f * scale / pixelSize) * pixelSize, y + 8 - Math.round(3.5f * scale / pixelSize) * pixelSize, 200);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(Minecraft.getInstance().font, "?", 0, 0, 0xFFFFFF, true);
        graphics.pose().popPose();
    }

    default ITextComponent getMissingName(RegistryKey<E> key)
    {   return new TranslationTextComponent("cold_sweat.config.editor.missing", key.location().toString()).withStyle(TextFormatting.GOLD);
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
    default void render(GuiGraphics graphics, List<E> elements, List<RegistryKey<E>> missing, int x, int y)
    {
        int count = elements.size() + missing.size();
        if (count == 0) return;
        int index = (int) (Util.getMillis() / 1000 % count);
        if (index < elements.size())
        {   this.render(graphics, elements.get(index), x, y);
        }
        else this.renderMissing(graphics, missing.get(index - elements.size()), x, y);
    }

    default ITextComponent getName(Either<ITag<E>, E> element, Registry<E> registry)
    {   return element.map(tag -> new StringTextComponent("#" + TagKey.getLocation(registry.key(), tag)), value -> value == null ? new StringTextComponent("*") : this.getName(value));
    }
}
