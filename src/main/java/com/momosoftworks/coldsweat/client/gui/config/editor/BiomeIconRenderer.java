package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.momosoftworks.coldsweat.core.network.message.AskBiomeSnapshotMessage;
import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import com.momosoftworks.coldsweat.util.world.BiomeSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.BlockRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.fluid.CustomFluidRenderer;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Draws biomes as an isometric view of a small piece of them.<br>
 * They are generated in the background, and only in singleplayer.
 */
@EventBusSubscriber(Dist.CLIENT)
public class BiomeIconRenderer
{
    // How far icons extend past the size of an item on each side
    private static final int MARGIN = 1;
    private static final int ICON_SIZE = 16 + MARGIN * 2;
    // Pixels are smoothed by averaging this many in each direction, which can be 1 or 2
    private static final int SAMPLES = 2;
    // Anything fainter than this can be cut off, so that the rest is bigger
    private static final float MIN_OPACITY = 0.15f;
    private static final float QUESTION_MARK_SCALE = 1.35f;
    private static final float TILT = (float) Math.toRadians(30);
    private static final float TURN = (float) Math.toRadians(225);
    // The sides are the opposite of normal, so that the left side of icons is brighter
    private static final CardinalLighting LIGHTING = new CardinalLighting(0.5f, 1, 0.6f, 0.6f, 0.8f, 0.8f);
    // Everything is translucent so that it can fade out. Textures are kept sharp
    private static final RenderType RENDER_TYPE = RenderType.create("cold_sweat_biome_icon", RenderSetup.nonOitBuilder(RenderPipelines.block(new RenderPipelines.BlockParameters(BlockRenderPipelineVariant.TRANSLUCENT, null)))
            .useLightmap()
            .withTexture("Sampler0", TextureAtlas.LOCATION_BLOCKS, () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST))
            .createRenderSetup());

    // Empty if the server hasn't sent the snapshot, or can't create it
    private static final Map<ResourceKey<Biome>, Optional<BiomeSnapshot>> SNAPSHOTS = new HashMap<>();
    // Biomes that have a placeholder instead of their own snapshot
    private static final Set<ResourceKey<Biome>> MISSING = new HashSet<>();
    // Icons for each size in pixels, so they never need to be scaled. Empty if the icon isn't ready, or can't be created
    private static final Map<ResourceKey<Biome>, Map<Integer, Optional<RenderTarget>>> ICONS = new HashMap<>();

    public static void render(GuiGraphicsExtractor graphics, Biome biome, int x, int y)
    {
        ResourceKey<Biome> key = RegistryHelper.getRegistry(Registries.BIOME).getResourceKey(biome).orElse(null);
        if (key == null || Minecraft.getInstance().getConnection() == null) return;
        if (!SNAPSHOTS.containsKey(key))
        {   SNAPSHOTS.put(key, Optional.empty());
            ClientPacketDistributor.sendToServer(new AskBiomeSnapshotMessage(key));
        }
        BiomeSnapshot snapshot = SNAPSHOTS.getOrDefault(key, Optional.empty()).orElse(null);
        if (snapshot == null) return;

        Map<Integer, Optional<RenderTarget>> icons = ICONS.computeIfAbsent(key, k -> new HashMap<>());
        int size = Math.round(ICON_SIZE * graphics.pose().m00() * (float) Minecraft.getInstance().getWindow().getGuiScale());
        if (!icons.containsKey(size))
        {
            icons.put(size, Optional.empty());
            // Screens can limit the area that is drawn to, so wait until the next frame
            Minecraft.getInstance().schedule(() ->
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
            graphics.pose().pushMatrix();
            graphics.pose().translate(x + 8 - Math.round(2.5f * scale / pixelSize) * pixelSize, y + 8 - Math.round(3.5f * scale / pixelSize) * pixelSize);
            graphics.pose().scale(scale, scale);
            graphics.text(Minecraft.getInstance().font, "?", 0, 0, ClientOnlyHelper.legacyTextColor(0xFFFFFF), true);
            graphics.pose().popMatrix();
        });
    }

    public static void setSnapshot(ResourceKey<Biome> biome, BiomeSnapshot snapshot, boolean isMissing)
    {   SNAPSHOTS.put(biome, Optional.of(snapshot));
        if (isMissing) MISSING.add(biome);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event)
    {
        ICONS.values().forEach(icons -> icons.values().forEach(icon -> icon.ifPresent(RenderTarget::destroyBuffers)));
        ICONS.clear();
        SNAPSHOTS.clear();
        MISSING.clear();
    }

    private static void blit(GuiGraphicsExtractor graphics, RenderTarget icon, int x, int y)
    {
        // Filtering averages each group of samples exactly, because they are evenly divided between the pixels
        TextureSetup texture = TextureSetup.singleTexture(icon.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
        // Colors are already multiplied by their opacity, and render targets are upside down
        graphics.guiRenderState.addGuiElement(new BlitRenderState(GuiPipeline.TEXTURED_PREMULTIPLIED_ALPHA, texture, new Matrix3x2f(graphics.pose()),
                                                                  x, y, x + ICON_SIZE, y + ICON_SIZE, 0, 1, 1, 0, -1, graphics.scissorStack.peek()));
    }

    private static RenderTarget createIcon(BiomeSnapshot snapshot, Biome biome, int size)
    {
        RenderTarget target = new TextureTarget("Cold Sweat biome icon", size * SAMPLES, size * SAMPLES, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(target.getColorTexture(), GuiRenderer.CLEAR_COLOR, target.getDepthTexture(), RenderSystem.DEFAULT_DEPTH_CLEAR_VALUE);

        Matrix4f transform = new Matrix4f().rotateX(TILT).rotateY(TURN).translate(-BiomeSnapshot.SIZE / 2f, 0, -BiomeSnapshot.SIZE / 2f);
        // Fit everything that is visible in the icon
        Vector3f min = new Vector3f(Float.MAX_VALUE), max = new Vector3f(-Float.MAX_VALUE);
        addVisiblePoints(snapshot, point ->
        {   transform.transformPosition(point);
            min.min(point);
            max.max(point);
        });
        float radius = Math.max(max.x - min.x, max.y - min.y) / 2;
        float centerX = (min.x + max.x) / 2;
        float centerY = (min.y + max.y) / 2;
        // The depth is reversed
        Matrix4f projection = new Matrix4f().setOrtho(centerX - radius, centerX + radius, centerY - radius, centerY + radius, 100, -100, RenderSystem.getDevice().getDeviceInfo().isZZeroToOne());
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        RenderSystem.backupProjectionMatrix();
        modelView.pushMatrix();
        modelView.set(transform);

        try (ProjectionMatrixBuffer projectionBuffer = new ProjectionMatrixBuffer("Cold Sweat biome icon"))
        {
            RenderSystem.setProjectionMatrix(projectionBuffer.getBuffer(projection), ProjectionType.ORTHOGRAPHIC);
            SnapshotView view = new SnapshotView(snapshot, biome);
            // The ceiling is drawn first, so that its faded parts still hide what is behind them
            drawLayers(target, view, snapshot, snapshot.ceilingStart(), snapshot.height());
            drawLayers(target, view, snapshot, 0, snapshot.ceilingStart());
            return target;
        }
        catch (Throwable e)
        {   target.destroyBuffers();
            throw e;
        }
        finally
        {
            modelView.popMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    private static void drawLayers(RenderTarget target, SnapshotView view, BiomeSnapshot snapshot, int bottom, int top)
    {
        try (StagedVertexBuffer buffer = new StagedVertexBuffer(() -> "Cold Sweat biome icon", RenderType.SMALL_BUFFER_SIZE))
        {
            StagedVertexBuffer.Draw draw = buffer.appendDraw(RENDER_TYPE.format(), RENDER_TYPE.primitiveTopology(),
                                                             VertexSorting.byDistance(vertex -> -getDepth(vertex.x(), vertex.y(), vertex.z())));
            addBlocks(buffer.getVertexBuilder(draw), view, snapshot, bottom, top);
            buffer.upload();
            StagedVertexBuffer.ExecuteInfo info = buffer.getExecuteInfo(draw);
            if (info == null) return;
            PreparedRenderType renderType = RENDER_TYPE.prepare();
            try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder()
                                         .createRenderPass(() -> "Cold Sweat biome icon", RenderPassLayouts.COLOR_DEPTH, target.getColorTextureView(), target.getDepthTextureView()))
            {   renderType.drawFromBuffer(info, renderPass);
            }
        }
    }

    private static void addVisiblePoints(BiomeSnapshot snapshot, Consumer<Vector3f> points)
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
                points.accept(new Vector3f(x, height, z));
                points.accept(new Vector3f(x + 1, height, z));
                points.accept(new Vector3f(x, height, z + 1));
                points.accept(new Vector3f(x + 1, height, z + 1));
            }
        }
    }

    // How close a point is to the viewer
    private static float getDepth(float x, float y, float z)
    {   return y * (float) Math.sin(TILT) + (z * (float) Math.cos(TURN) - x * (float) Math.sin(TURN)) * (float) Math.cos(TILT);
    }

    private static void addBlocks(VertexConsumer buffer, SnapshotView view, BiomeSnapshot snapshot, int bottom, int top)
    {
        Minecraft minecraft = Minecraft.getInstance();
        ModelManager models = minecraft.getModelManager();
        ModelBlockRenderer blockRenderer = new ModelBlockRenderer(minecraft.options.ambientOcclusion().get(), true, minecraft.getBlockColors());
        FluidRenderer fluidRenderer = new FluidRenderer(models.getFluidStateModelSet());
        int min = -BiomeSnapshot.OVERHANG, max = BiomeSnapshot.SIZE + BiomeSnapshot.OVERHANG - 1;
        for (BlockPos pos : BlockPos.betweenClosed(min, bottom, min, max, top - 1, max))
        {
            int x = pos.getX(), y = pos.getY(), z = pos.getZ();
            // Skip blocks that are fully faded out
            if (snapshot.getOpacity(x, y, z) <= 0 && snapshot.getOpacity(x, y + 1, z) <= 0) continue;
            BlockState state = view.getBlockState(pos);
            FluidState fluid = state.getFluidState();
            VertexConsumer consumer = new FadingConsumer(buffer, snapshot, x, z);
            if (!fluid.isEmpty())
            {
                // Fluids are positioned relative to their chunk section
                FluidRenderer.Output output = (layer, quadX, quadY, quadZ, quad, color, brightness, light) ->
                {
                    QuadInstance instance = new QuadInstance();
                    instance.setColor(color);
                    instance.setBrightness((short) brightness);
                    instance.setLightCoords(light);
                    putQuad(consumer, (x & ~15) + quadX, (y & ~15) + quadY, (z & ~15) + quadZ, quad, instance);
                };
                CustomFluidRenderer customRenderer = models.getFluidStateModelSet().get(fluid).customRenderer();
                if (customRenderer == null || !customRenderer.renderFluid(fluidRenderer, fluid, view, pos, output, state))
                {   fluidRenderer.tesselate(view, pos, output, state, fluid);
                }
            }
            if (state.getRenderShape() != RenderShape.MODEL) continue;
            blockRenderer.tesselateBlock((quadX, quadY, quadZ, quad, instance) -> putQuad(consumer, quadX, quadY, quadZ, quad, instance),
                                         x, y, z, view, pos, state, models.getBlockStateModelSet().get(state), state.getSeed(pos));
        }
    }

    private static void putQuad(VertexConsumer consumer, float x, float y, float z, BakedQuad quad, QuadInstance instance)
    {   PoseStack poseStack = new PoseStack();
        poseStack.translate(x, y, z);
        consumer.putBakedQuad(poseStack.last(), quad, instance);
    }

    private static class FadingConsumer extends VertexConsumerWrapper
    {
        private final BiomeSnapshot snapshot;
        private final int blockX;
        private final int blockZ;
        private float opacity = 1;

        FadingConsumer(VertexConsumer parent, BiomeSnapshot snapshot, int blockX, int blockZ)
        {
            super(parent);
            this.snapshot = snapshot;
            this.blockX = blockX;
            this.blockZ = blockZ;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z)
        {   this.opacity = snapshot.getOpacity(blockX, y, blockZ);
            return super.addVertex(x, y, z);
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha)
        {   return super.setColor(red, green, blue, Math.round(alpha * opacity));
        }

        @Override
        public VertexConsumer setColor(int color)
        {   return super.setColor(ARGB.color(Math.round(ARGB.alpha(color) * opacity), color));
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
        public CardinalLighting cardinalLighting()
        {   return LIGHTING;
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
        public int getMinY()
        {   return 0;
        }
    }
}
