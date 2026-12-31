package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Matrix4f;
import com.mojang.math.Vector3f;
import com.mojang.math.Vector4f;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import com.momosoftworks.coldsweat.core.network.ColdSweatPacketHandler;
import com.momosoftworks.coldsweat.core.network.message.AskBiomeSnapshotMessage;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import com.momosoftworks.coldsweat.util.world.BiomeSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.model.data.EmptyModelData;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Draws biomes as an isometric view of a small piece of them.<br>
 * They are generated in the background, and only in singleplayer.
 */
@Mod.EventBusSubscriber(Dist.CLIENT)
public class BiomeIconRenderer
{
    // How far icons extend past the size of an item on each side
    private static final int MARGIN = 1;
    private static final int ICON_SIZE = 16 + MARGIN * 2;
    // Pixels are smoothed by averaging this many in each direction. Must be a power of 2, where 1 is no smoothing
    private static final int SAMPLES = 2;
    // Anything fainter than this can be cut off, so that the rest is bigger
    private static final float MIN_OPACITY = 0.15f;
    private static final float QUESTION_MARK_SCALE = 1.35f;
    private static final float TILT = (float) Math.toRadians(30);
    private static final float TURN = (float) Math.toRadians(225);
    // Far enough away that sorting by distance is the same as sorting by depth
    private static final float SORT_DISTANCE = 4096;

    // Empty if the server hasn't sent the snapshot, or can't create it
    private static final Map<ResourceKey<Biome>, Optional<BiomeSnapshot>> SNAPSHOTS = new HashMap<>();
    // Biomes that have a placeholder instead of their own snapshot
    private static final Set<ResourceKey<Biome>> MISSING = new HashSet<>();
    // Icons for each size in pixels, so they never need to be scaled. Empty if the icon isn't ready, or can't be created
    private static final Map<ResourceKey<Biome>, Map<Integer, Optional<RenderTarget>>> ICONS = new HashMap<>();

    public static void render(GuiGraphics graphics, Biome biome, int x, int y)
    {
        ResourceKey<Biome> key = RegistryHelper.getRegistry(Registry.BIOME_REGISTRY).getResourceKey(biome).orElse(null);
        if (key == null || Minecraft.getInstance().getConnection() == null) return;
        if (!SNAPSHOTS.containsKey(key))
        {   SNAPSHOTS.put(key, Optional.empty());
            ColdSweatPacketHandler.INSTANCE.sendToServer(new AskBiomeSnapshotMessage(key));
        }
        BiomeSnapshot snapshot = SNAPSHOTS.getOrDefault(key, Optional.empty()).orElse(null);
        if (snapshot == null) return;

        Map<Integer, Optional<RenderTarget>> icons = ICONS.computeIfAbsent(key, k -> new HashMap<>());
        Vector4f scaled = new Vector4f(1, 0, 0, 0);
        scaled.transform(graphics.pose().last().pose());
        int size = Math.round(ICON_SIZE * scaled.x() * (float) Minecraft.getInstance().getWindow().getGuiScale());
        if (!icons.containsKey(size))
        {
            icons.put(size, Optional.empty());
            // Screens can limit the area that is drawn to, so wait until the next frame
            Minecraft.getInstance().tell(() ->
            {   if (ICONS.get(key) == icons) icons.put(size, Optional.of(createIcon(snapshot, biome, size)));
            });
        }
        icons.get(size).ifPresent(icon ->
        {
            blit(graphics, icon, x - MARGIN, y - MARGIN);
            if (!MISSING.contains(key)) return;
            // Draw a question mark over the middle, with each of its pixels being the same size on the screen
            float pixelSize = (float) ICON_SIZE / size;
            float scale = Math.max(1, Math.round(QUESTION_MARK_SCALE / pixelSize)) * pixelSize;
            graphics.pose().pushPose();
            graphics.pose().translate(x + 8 - Math.round(2.5f * scale / pixelSize) * pixelSize, y + 8 - Math.round(3.5f * scale / pixelSize) * pixelSize, 0);
            graphics.pose().scale(scale, scale, 1);
            graphics.drawString(Minecraft.getInstance().font, "?", 0, 0, 0xFFFFFF, true);
            graphics.pose().popPose();
        });
    }

    public static void setSnapshot(ResourceKey<Biome> biome, BiomeSnapshot snapshot, boolean isMissing)
    {   SNAPSHOTS.put(biome, Optional.of(snapshot));
        if (isMissing) MISSING.add(biome);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggedOutEvent event)
    {
        ICONS.values().forEach(icons -> icons.values().forEach(icon -> icon.ifPresent(RenderTarget::destroyBuffers)));
        ICONS.clear();
        SNAPSHOTS.clear();
        MISSING.clear();
    }

    private static void blit(GuiGraphics graphics, RenderTarget icon, int x, int y)
    {
        graphics.flush();
        RenderSystem.setShaderTexture(0, icon.getColorTextureId());
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.enableBlend();
        // Colors are already multiplied by their opacity
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        Matrix4f pose = graphics.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        // Framebuffers are upside down
        buffer.vertex(pose, x, y, 0).uv(0, 1).endVertex();
        buffer.vertex(pose, x, y + ICON_SIZE, 0).uv(0, 0).endVertex();
        buffer.vertex(pose, x + ICON_SIZE, y + ICON_SIZE, 0).uv(1, 0).endVertex();
        buffer.vertex(pose, x + ICON_SIZE, y, 0).uv(1, 1).endVertex();
        buffer.end();
        BufferUploader.end(buffer);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static RenderTarget createIcon(BiomeSnapshot snapshot, Biome biome, int size)
    {
        RenderTarget target = new TextureTarget(size * SAMPLES, size * SAMPLES, true, Minecraft.ON_OSX);
        target.setClearColor(0, 0, 0, 0);
        target.clear(Minecraft.ON_OSX);

        PoseStack pose = new PoseStack();
        pose.mulPose(Vector3f.XP.rotation(TILT));
        pose.mulPose(Vector3f.YP.rotation(TURN));
        pose.translate(-BiomeSnapshot.SIZE / 2f, 0, -BiomeSnapshot.SIZE / 2f);
        Matrix4f transform = pose.last().pose();
        // Fit everything that is visible in the icon
        Vector3f min = new Vector3f(Float.MAX_VALUE, Float.MAX_VALUE, 0), max = new Vector3f(-Float.MAX_VALUE, -Float.MAX_VALUE, 0);
        addVisiblePoints(snapshot, point ->
        {   point.transform(transform);
            min.set(Math.min(min.x(), point.x()), Math.min(min.y(), point.y()), 0);
            max.set(Math.max(max.x(), point.x()), Math.max(max.y(), point.y()), 0);
        });
        float radius = Math.max(max.x() - min.x(), max.y() - min.y()) / 2;
        float centerX = (min.x() + max.x()) / 2;
        float centerY = (min.y() + max.y()) / 2;
        RenderSystem.backupProjectionMatrix();
        // The top comes before the bottom
        RenderSystem.setProjectionMatrix(Matrix4f.orthographic(centerX - radius, centerX + radius, centerY + radius, centerY - radius, -100, 100));
        PoseStack modelView = RenderSystem.getModelViewStack();
        modelView.pushPose();
        modelView.setIdentity();
        modelView.mulPoseMatrix(transform);
        RenderSystem.applyModelViewMatrix();
        FogRenderer.setupNoFog();
        RenderSystem.setShaderColor(1, 1, 1, 1);

        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        try
        {
            target.bindWrite(true);
            SnapshotView view = new SnapshotView(snapshot, biome);
            // The ceiling is drawn first, so that its faded parts still hide what is behind them
            drawLayers(target, buffer, view, snapshot, snapshot.ceilingStart(), snapshot.height());
            drawLayers(target, buffer, view, snapshot, 0, snapshot.ceilingStart());
            // The smaller version is an exact average of each group of samples
            RenderSystem.bindTexture(target.getColorTextureId());
            RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST_MIPMAP_NEAREST);
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            return target;
        }
        catch (Throwable e)
        {
            // Leave the shared buffer usable
            if (buffer.building())
            {   buffer.end();
                buffer.discard();
            }
            target.destroyBuffers();
            throw e;
        }
        finally
        {
            modelView.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        }
    }

    private static void drawLayers(RenderTarget target, BufferBuilder buffer, SnapshotView view, BiomeSnapshot snapshot, int bottom, int top)
    {
        // Everything is translucent so that it can fade out
        RenderType renderType = RenderType.translucent();
        buffer.begin(renderType.mode(), renderType.format());
        addBlocks(buffer, view, snapshot, bottom, top);
        buffer.setQuadSortOrigin(-(float) (Math.sin(TURN) * Math.cos(TILT)) * SORT_DISTANCE, (float) Math.sin(TILT) * SORT_DISTANCE, (float) (Math.cos(TURN) * Math.cos(TILT)) * SORT_DISTANCE);
        buffer.end();

        renderType.setupRenderState();
        // Keep textures sharp
        Minecraft.getInstance().getTextureManager().getTexture(InventoryMenu.BLOCK_ATLAS).setFilter(false, false);
        // This render type has its own target on fabulous graphics
        target.bindWrite(false);
        BufferUploader.end(buffer);
        renderType.clearRenderState();
    }

    private static void addVisiblePoints(BiomeSnapshot snapshot, Consumer<Vector4f> points)
    {
        int last = BiomeSnapshot.SIZE - 1;
        int overhang = BiomeSnapshot.OVERHANG;
        for (BlockPos pos : BlockPos.betweenClosed(-overhang, 0, -overhang, last + overhang, snapshot.height() - 1, last + overhang))
        {
            int x = pos.getX(), y = pos.getY(), z = pos.getZ();
            if (snapshot.getBlock(x, y, z).isAir()) continue;
            // Only the front sides of ceilings are visible
            if (y >= snapshot.ceilingStart() && x != last && z != 0) continue;
            for (float height = y; height <= y + 1; height += 0.25f)
            {
                if (snapshot.getOpacity(x, height, z) < MIN_OPACITY) continue;
                points.accept(new Vector4f(x, height, z, 1));
                points.accept(new Vector4f(x + 1, height, z, 1));
                points.accept(new Vector4f(x, height, z + 1, 1));
                points.accept(new Vector4f(x + 1, height, z + 1, 1));
            }
        }
    }

    private static void addBlocks(BufferBuilder buffer, SnapshotView view, BiomeSnapshot snapshot, int bottom, int top)
    {
        BlockRenderDispatcher renderer = Minecraft.getInstance().getBlockRenderer();
        Random random = new Random();
        PoseStack pose = new PoseStack();
        int min = -BiomeSnapshot.OVERHANG, max = BiomeSnapshot.SIZE + BiomeSnapshot.OVERHANG - 1;
        for (BlockPos pos : BlockPos.betweenClosed(min, bottom, min, max, top - 1, max))
        {
            int x = pos.getX(), y = pos.getY(), z = pos.getZ();
            // Skip blocks that are fully faded out
            if (snapshot.getOpacity(x, y, z) <= 0 && snapshot.getOpacity(x, y + 1, z) <= 0) continue;
            BlockState state = view.getBlockState(pos);
            FluidState fluid = state.getFluidState();
            if (!fluid.isEmpty())
            {   // Fluids are positioned relative to their chunk section
                renderer.renderLiquid(pos, view, new FadingConsumer(buffer, snapshot, x, z, y & ~15), state, fluid);
            }
            if (state.getRenderShape() != RenderShape.MODEL) continue;
            VertexConsumer consumer = new FadingConsumer(buffer, snapshot, x, z, 0);
            random.setSeed(state.getSeed(pos));
            pose.pushPose();
            pose.translate(x, y, z);
            for (RenderType layer : RenderType.chunkBufferLayers())
            {
                if (!ItemBlockRenderTypes.canRenderInLayer(state, layer)) continue;
                ForgeHooksClient.setRenderType(layer);
                renderer.renderBatched(state, pos, view, pose, consumer, true, random, EmptyModelData.INSTANCE);
            }
            ForgeHooksClient.setRenderType(null);
            pose.popPose();
        }
    }

    private static class FadingConsumer implements VertexConsumer
    {
        private final VertexConsumer parent;
        private final BiomeSnapshot snapshot;
        private final int blockX;
        private final int blockZ;
        private final int offsetY;
        private float opacity = 1;

        FadingConsumer(VertexConsumer parent, BiomeSnapshot snapshot, int blockX, int blockZ, int offsetY)
        {
            this.parent = parent;
            this.snapshot = snapshot;
            this.blockX = blockX;
            this.blockZ = blockZ;
            this.offsetY = offsetY;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z)
        {   this.opacity = snapshot.getOpacity(blockX, y + offsetY, blockZ);
            parent.vertex(x, y + offsetY, z);
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha)
        {   parent.color(red, green, blue, Math.round(alpha * opacity));
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v)
        {   parent.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v)
        {   parent.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v)
        {   parent.uv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z)
        {   parent.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex()
        {   parent.endVertex();
        }

        @Override
        public void defaultColor(int red, int green, int blue, int alpha)
        {   parent.defaultColor(red, green, blue, alpha);
        }

        @Override
        public void unsetDefaultColor()
        {   parent.unsetDefaultColor();
        }
    }

    // Fully lit, and surrounded by air
    private record SnapshotView(BiomeSnapshot snapshot, Biome biome) implements BlockAndTintGetter
    {
        @Override
        public BlockState getBlockState(BlockPos pos)
        {   return snapshot.getBlock(pos.getX(), pos.getY(), pos.getZ());
        }

        @Override
        public FluidState getFluidState(BlockPos pos)
        {   return this.getBlockState(pos).getFluidState();
        }

        @Nullable
        @Override
        public BlockEntity getBlockEntity(BlockPos pos)
        {   return null;
        }

        @Override
        public float getShade(Direction direction, boolean shade)
        {
            if (!shade) return 1;
            return switch (direction)
            {   case UP -> 1;
                case DOWN -> 0.5f;
                // The opposite of normal, so that the left side of icons is brighter
                case NORTH, SOUTH -> 0.6f;
                case WEST, EAST -> 0.8f;
            };
        }

        @Override
        public int getBrightness(LightLayer layer, BlockPos pos)
        {   return 15;
        }

        @Override
        public int getRawBrightness(BlockPos pos, int darkness)
        {   return 15;
        }

        @Override
        public LevelLightEngine getLightEngine()
        {   return Minecraft.getInstance().level.getLightEngine();
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver)
        {   return resolver.getColor(biome, pos.getX(), pos.getZ());
        }

        @Override
        public int getHeight()
        {   return snapshot.height();
        }

        @Override
        public int getMinBuildHeight()
        {   return 0;
        }
    }
}
