package com.momosoftworks.coldsweat.client.gui;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.ScreenUtils;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

/**
 * A stand-in for the class of the same name in Minecraft 1.20+, so GUI code can be shared between versions
 */
@OnlyIn(Dist.CLIENT)
public class GuiGraphics
{
    private static final Deque<int[]> SCISSOR_STACK = new ArrayDeque<>();

    private final PoseStack poseStack;

    public GuiGraphics(PoseStack poseStack)
    {   this.poseStack = poseStack;
    }

    public PoseStack pose()
    {   return poseStack;
    }

    public MultiBufferSource.BufferSource bufferSource()
    {   return Minecraft.getInstance().renderBuffers().bufferSource();
    }

    public void flush()
    {   this.bufferSource().endBatch();
    }

    public void setColor(float red, float green, float blue, float alpha)
    {   RenderSystem.setShaderColor(red, green, blue, alpha);
    }

    /**
     * Regions can be nested, in which case only their intersection is visible
     */
    public void enableScissor(int minX, int minY, int maxX, int maxY)
    {
        int[] outer = SCISSOR_STACK.peek();
        SCISSOR_STACK.push(outer == null ? new int[] {minX, minY, maxX, maxY}
                                         : new int[] {Math.max(minX, outer[0]), Math.max(minY, outer[1]), Math.min(maxX, outer[2]), Math.min(maxY, outer[3])});
        applyScissor();
    }

    public void disableScissor()
    {   SCISSOR_STACK.poll();
        applyScissor();
    }

    private static void applyScissor()
    {
        int[] region = SCISSOR_STACK.peek();
        if (region == null)
        {   RenderSystem.disableScissor();
            return;
        }
        Window window = Minecraft.getInstance().getWindow();
        double scale = window.getGuiScale();
        RenderSystem.enableScissor((int) (region[0] * scale), (int) (window.getHeight() - region[3] * scale),
                                   Math.max(0, (int) ((region[2] - region[0]) * scale)), Math.max(0, (int) ((region[3] - region[1]) * scale)));
    }

    public void fill(int minX, int minY, int maxX, int maxY, int color)
    {   GuiComponent.fill(poseStack, minX, minY, maxX, maxY, color);
    }

    public void fill(int minX, int minY, int maxX, int maxY, int z, int color)
    {
        poseStack.pushPose();
        poseStack.translate(0, 0, z);
        this.fill(minX, minY, maxX, maxY, color);
        poseStack.popPose();
    }

    public void renderOutline(int x, int y, int width, int height, int color)
    {
        this.fill(x, y, x + width, y + 1, color);
        this.fill(x, y + height - 1, x + width, y + height, color);
        this.fill(x, y + 1, x + 1, y + height - 1, color);
        this.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    public int drawString(Font font, String text, int x, int y, int color)
    {   return this.drawString(font, text, x, y, color, true);
    }

    public int drawString(Font font, String text, int x, int y, int color, boolean shadow)
    {   return shadow ? font.drawShadow(poseStack, text, x, y, color) : font.draw(poseStack, text, x, y, color);
    }

    public int drawString(Font font, FormattedCharSequence text, int x, int y, int color)
    {   return this.drawString(font, text, x, y, color, true);
    }

    public int drawString(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow)
    {   return shadow ? font.drawShadow(poseStack, text, x, y, color) : font.draw(poseStack, text, x, y, color);
    }

    public int drawString(Font font, Component text, int x, int y, int color)
    {   return this.drawString(font, text, x, y, color, true);
    }

    public int drawString(Font font, Component text, int x, int y, int color, boolean shadow)
    {   return this.drawString(font, text.getVisualOrderText(), x, y, color, shadow);
    }

    public void drawCenteredString(Font font, String text, int x, int y, int color)
    {   this.drawString(font, text, x - font.width(text) / 2, y, color);
    }

    public void drawCenteredString(Font font, Component text, int x, int y, int color)
    {   this.drawCenteredString(font, text.getVisualOrderText(), x, y, color);
    }

    public void drawCenteredString(Font font, FormattedCharSequence text, int x, int y, int color)
    {   this.drawString(font, text, x - font.width(text) / 2, y, color);
    }

    /**
     * Draws centered text, which scrolls back and forth if it doesn't fit
     */
    public void drawScrollingString(Font font, Component text, int minX, int minY, int maxX, int maxY, int color)
    {
        int y = (minY + maxY - 9) / 2 + 1;
        int overflow = font.width(text) - (maxX - minX);
        if (overflow <= 0)
        {   this.drawCenteredString(font, text, (minX + maxX) / 2, y, color);
            return;
        }
        double period = Math.max(overflow * 0.5, 3);
        double progress = Math.sin(Math.PI / 2 * Math.cos(Math.PI * 2 * (Util.getMillis() / 1000.0) / period)) / 2 + 0.5;
        this.enableScissor(minX, minY, maxX, maxY);
        this.drawString(font, text, minX - (int) (progress * overflow), y, color);
        this.disableScissor();
    }

    public void blit(int x, int y, int z, int width, int height, TextureAtlasSprite sprite)
    {   this.blit(x, y, z, width, height, sprite, 1, 1, 1, 1);
    }

    public void blit(int x, int y, int z, int width, int height, TextureAtlasSprite sprite, float red, float green, float blue, float alpha)
    {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, sprite.atlas().location());
        RenderSystem.setShaderColor(red, green, blue, alpha);
        RenderSystem.enableBlend();
        GuiComponent.blit(poseStack, x, y, z, width, height, sprite);
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    public void blit(ResourceLocation texture, int x, int y, int u, int v, int width, int height)
    {   this.blit(texture, x, y, 0, u, v, width, height, 256, 256);
    }

    public void blit(ResourceLocation texture, int x, int y, float u, float v, int width, int height, int textureWidth, int textureHeight)
    {   this.blit(texture, x, y, width, height, u, v, width, height, textureWidth, textureHeight);
    }

    public void blit(ResourceLocation texture, int x, int y, int z, float u, float v, int width, int height, int textureWidth, int textureHeight)
    {
        RenderSystem.setShaderTexture(0, texture);
        GuiComponent.blit(poseStack, x, y, z, u, v, width, height, textureWidth, textureHeight);
    }

    public void blit(ResourceLocation texture, int x, int y, int width, int height, float u, float v, int uWidth, int vHeight, int textureWidth, int textureHeight)
    {
        RenderSystem.setShaderTexture(0, texture);
        GuiComponent.blit(poseStack, x, y, width, height, u, v, uWidth, vHeight, textureWidth, textureHeight);
    }

    /**
     * Draws a 256x256 texture's corners as they are, and repeats its edges and center to fill the given size
     */
    public void blitNineSliced(ResourceLocation texture, int x, int y, int width, int height, int cornerWidth, int cornerHeight,
                               int uWidth, int vHeight, int u, int v)
    {
        cornerWidth = Math.min(cornerWidth, width / 2);
        cornerHeight = Math.min(cornerHeight, height / 2);
        int[] xs = {x, x + cornerWidth, x + width - cornerWidth, x + width};
        int[] ys = {y, y + cornerHeight, y + height - cornerHeight, y + height};
        int[] us = {u, u + cornerWidth, u + uWidth - cornerWidth, u + uWidth};
        int[] vs = {v, v + cornerHeight, v + vHeight - cornerHeight, v + vHeight};
        for (int i = 0; i < 3; i++)
        {
            for (int j = 0; j < 3; j++)
            {   this.blitRepeating(texture, xs[i], ys[j], xs[i + 1] - xs[i], ys[j + 1] - ys[j], us[i], vs[j], us[i + 1] - us[i], vs[j + 1] - vs[j]);
            }
        }
    }

    public void blitRepeating(ResourceLocation texture, int x, int y, int width, int height, int u, int v, int uWidth, int vHeight)
    {
        if (uWidth <= 0 || vHeight <= 0) return;
        for (int i = 0; i < width; i += uWidth)
        {
            for (int j = 0; j < height; j += vHeight)
            {   this.blit(texture, x + i, y + j, u, v, Math.min(uWidth, width - i), Math.min(vHeight, height - j));
            }
        }
    }

    public void renderItem(ItemStack stack, int x, int y)
    {
        // Item rendering ignores the pose stack
        PoseStack modelView = RenderSystem.getModelViewStack();
        modelView.pushPose();
        modelView.mulPoseMatrix(poseStack.last().pose());
        RenderSystem.applyModelViewMatrix();
        Minecraft.getInstance().getItemRenderer().renderAndDecorateItem(stack, x, y);
        modelView.popPose();
        RenderSystem.applyModelViewMatrix();
    }

    public void fillGradient(int minX, int minY, int maxX, int maxY, int z, int fromColor, int toColor)
    {   ScreenUtils.drawGradientRect(poseStack.last().pose(), z, minX, minY, maxX, maxY, fromColor, toColor);
    }

    public void renderTooltipBackground(int x, int y, int width, int height, int z)
    {
        int left = x - 3, top = y - 3, right = x + width + 3, bottom = y + height + 3;
        int background = 0xF0100010, borderTop = 0x505000FF, borderBottom = 0x5028007F;
        this.fill(left, top - 1, right, bottom + 1, z, background);
        this.fill(left - 1, top, left, bottom, z, background);
        this.fill(right, top, right + 1, bottom, z, background);
        // Border
        this.fill(left, top, right, top + 1, z, borderTop);
        this.fill(left, bottom - 1, right, bottom, z, borderBottom);
        this.fillGradient(left, top + 1, left + 1, bottom - 1, z, borderTop, borderBottom);
        this.fillGradient(right - 1, top + 1, right, bottom - 1, z, borderTop, borderBottom);
    }

    public void renderTooltip(Font font, List<Component> lines, Optional<TooltipComponent> image, int x, int y)
    {
        Screen screen = Minecraft.getInstance().screen;
        if (screen != null)
        {   screen.renderTooltip(poseStack, lines, image, x, y, font);
        }
    }

    public void renderTooltip(Font font, Component text, int x, int y)
    {   this.renderTooltip(font, List.of(text), Optional.empty(), x, y);
    }
}
