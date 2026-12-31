package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.IVertexBuilder;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import com.momosoftworks.coldsweat.core.network.ColdSweatPacketHandler;
import com.momosoftworks.coldsweat.core.network.message.AskBiomeSnapshotMessage;
import com.momosoftworks.coldsweat.util.serialization.RegistryHelper;
import com.momosoftworks.coldsweat.util.world.BiomeSnapshot;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockRendererDispatcher;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.RenderTypeLookup;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldVertexBufferUploader;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.fluid.FluidState;
import net.minecraft.inventory.container.PlayerContainer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Direction;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.vector.Matrix4f;
import net.minecraft.util.math.vector.Vector3f;
import net.minecraft.util.math.vector.Vector4f;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.IBlockDisplayReader;
import net.minecraft.world.LightType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.lighting.WorldLightManager;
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
    private static final Map<RegistryKey<Biome>, Optional<BiomeSnapshot>> SNAPSHOTS = new HashMap<>();
    // Biomes that have a placeholder instead of their own snapshot
    private static final Set<RegistryKey<Biome>> MISSING = new HashSet<>();
    // Icons for each size in pixels, so they never need to be scaled. Empty if the icon isn't ready, or can't be created
    private static final Map<RegistryKey<Biome>, Map<Integer, Optional<Framebuffer>>> ICONS = new HashMap<>();

    public static void render(GuiGraphics graphics, Biome biome, int x, int y)
    {
        RegistryKey<Biome> key = RegistryHelper.getRegistry(Registry.BIOME_REGISTRY).getResourceKey(biome).orElse(null);
        if (key == null || Minecraft.getInstance().getConnection() == null) return;
        if (!SNAPSHOTS.containsKey(key))
        {   SNAPSHOTS.put(key, Optional.empty());
            ColdSweatPacketHandler.INSTANCE.sendToServer(new AskBiomeSnapshotMessage(key));
        }
        BiomeSnapshot snapshot = SNAPSHOTS.getOrDefault(key, Optional.empty()).orElse(null);
        if (snapshot == null) return;

        Map<Integer, Optional<Framebuffer>> icons = ICONS.computeIfAbsent(key, k -> new HashMap<>());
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

    public static void setSnapshot(RegistryKey<Biome> biome, BiomeSnapshot snapshot, boolean isMissing)
    {   SNAPSHOTS.put(biome, Optional.of(snapshot));
        if (isMissing) MISSING.add(biome);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggedOutEvent event)
    {
        ICONS.values().forEach(icons -> icons.values().forEach(icon -> icon.ifPresent(Framebuffer::destroyBuffers)));
        ICONS.clear();
        SNAPSHOTS.clear();
        MISSING.clear();
    }

    private static void blit(GuiGraphics graphics, Framebuffer icon, int x, int y)
    {
        graphics.flush();
        RenderSystem.bindTexture(icon.getColorTextureId());
        RenderSystem.color4f(1, 1, 1, 1);
        // Faint pixels would be cut off
        RenderSystem.disableAlphaTest();
        RenderSystem.enableBlend();
        // Colors are already multiplied by their opacity
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        Matrix4f pose = graphics.pose().last().pose();
        BufferBuilder buffer = Tessellator.getInstance().getBuilder();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        // Framebuffers are upside down
        buffer.vertex(pose, x, y, 0).uv(0, 1).endVertex();
        buffer.vertex(pose, x, y + ICON_SIZE, 0).uv(0, 0).endVertex();
        buffer.vertex(pose, x + ICON_SIZE, y + ICON_SIZE, 0).uv(1, 0).endVertex();
        buffer.vertex(pose, x + ICON_SIZE, y, 0).uv(1, 1).endVertex();
        buffer.end();
        WorldVertexBufferUploader.end(buffer);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableAlphaTest();
    }

    private static Framebuffer createIcon(BiomeSnapshot snapshot, Biome biome, int size)
    {
        Framebuffer target = new Framebuffer(size * SAMPLES, size * SAMPLES, true, Minecraft.ON_OSX);
        target.setClearColor(0, 0, 0, 0);
        target.clear(Minecraft.ON_OSX);

        MatrixStack pose = new MatrixStack();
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
        RenderSystem.matrixMode(GL11.GL_PROJECTION);
        RenderSystem.pushMatrix();
        RenderSystem.loadIdentity();
        RenderSystem.ortho(centerX - radius, centerX + radius, centerY - radius, centerY + radius, -100, 100);
        RenderSystem.matrixMode(GL11.GL_MODELVIEW);
        RenderSystem.pushMatrix();
        RenderSystem.loadIdentity();
        RenderSystem.multMatrix(transform);
        RenderSystem.disableFog();
        RenderSystem.color4f(1, 1, 1, 1);

        BufferBuilder buffer = Tessellator.getInstance().getBuilder();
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
            RenderSystem.matrixMode(GL11.GL_PROJECTION);
            RenderSystem.popMatrix();
            RenderSystem.matrixMode(GL11.GL_MODELVIEW);
            RenderSystem.popMatrix();
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        }
    }

    private static void drawLayers(Framebuffer target, BufferBuilder buffer, SnapshotView view, BiomeSnapshot snapshot, int bottom, int top)
    {
        // Everything is translucent so that it can fade out
        RenderType renderType = RenderType.translucent();
        buffer.begin(renderType.mode(), renderType.format());
        addBlocks(buffer, view, snapshot, bottom, top);
        buffer.sortQuads(-(float) (Math.sin(TURN) * Math.cos(TILT)) * SORT_DISTANCE, (float) Math.sin(TILT) * SORT_DISTANCE, (float) (Math.cos(TURN) * Math.cos(TILT)) * SORT_DISTANCE);
        buffer.end();

        renderType.setupRenderState();
        // Keep textures sharp
        Minecraft.getInstance().getTextureManager().getTexture(PlayerContainer.BLOCK_ATLAS).setFilter(false, false);
        // This render type has its own target on fabulous graphics
        target.bindWrite(false);
        WorldVertexBufferUploader.end(buffer);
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
        BlockRendererDispatcher renderer = Minecraft.getInstance().getBlockRenderer();
        Random random = new Random();
        MatrixStack pose = new MatrixStack();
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
                renderer.renderLiquid(pos, view, new FadingConsumer(buffer, snapshot, x, z, y & ~15), fluid);
            }
            if (state.getRenderShape() != BlockRenderType.MODEL) continue;
            IVertexBuilder consumer = new FadingConsumer(buffer, snapshot, x, z, 0);
            random.setSeed(state.getSeed(pos));
            pose.pushPose();
            pose.translate(x, y, z);
            for (RenderType layer : RenderType.chunkBufferLayers())
            {
                if (!RenderTypeLookup.canRenderInLayer(state, layer)) continue;
                ForgeHooksClient.setRenderLayer(layer);
                renderer.renderModel(state, pos, view, pose, consumer, true, random, EmptyModelData.INSTANCE);
            }
            ForgeHooksClient.setRenderLayer(null);
            pose.popPose();
        }
    }

    private static class FadingConsumer implements IVertexBuilder
    {
        private final IVertexBuilder parent;
        private final BiomeSnapshot snapshot;
        private final int blockX;
        private final int blockZ;
        private final int offsetY;
        private float opacity = 1;

        FadingConsumer(IVertexBuilder parent, BiomeSnapshot snapshot, int blockX, int blockZ, int offsetY)
        {
            this.parent = parent;
            this.snapshot = snapshot;
            this.blockX = blockX;
            this.blockZ = blockZ;
            this.offsetY = offsetY;
        }

        @Override
        public IVertexBuilder vertex(double x, double y, double z)
        {   this.opacity = snapshot.getOpacity(blockX, y + offsetY, blockZ);
            parent.vertex(x, y + offsetY, z);
            return this;
        }

        @Override
        public IVertexBuilder color(int red, int green, int blue, int alpha)
        {   parent.color(red, green, blue, Math.round(alpha * opacity));
            return this;
        }

        @Override
        public IVertexBuilder uv(float u, float v)
        {   parent.uv(u, v);
            return this;
        }

        @Override
        public IVertexBuilder overlayCoords(int u, int v)
        {   parent.overlayCoords(u, v);
            return this;
        }

        @Override
        public IVertexBuilder uv2(int u, int v)
        {   parent.uv2(u, v);
            return this;
        }

        @Override
        public IVertexBuilder normal(float x, float y, float z)
        {   parent.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex()
        {   parent.endVertex();
        }
    }

    // Fully lit, and surrounded by air
    private static class SnapshotView implements IBlockDisplayReader
    {
        private final BiomeSnapshot snapshot;
        private final Biome biome;

        SnapshotView(BiomeSnapshot snapshot, Biome biome)
        {   this.snapshot = snapshot;
            this.biome = biome;
        }

        public BiomeSnapshot snapshot()
        {   return snapshot;
        }
        public Biome biome()
        {   return biome;
        }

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
        public TileEntity getBlockEntity(BlockPos pos)
        {   return null;
        }

        @Override
        public float getShade(Direction direction, boolean shade)
        {
            if (!shade) return 1;
            switch (direction)
            {   case UP : return 1;
                case DOWN : return 0.5f;
                // The opposite of normal, so that the left side of icons is brighter
                case NORTH : case SOUTH : return 0.6f;
                default : return 0.8f;
            }
        }

        @Override
        public int getBrightness(LightType layer, BlockPos pos)
        {   return 15;
        }

        @Override
        public int getRawBrightness(BlockPos pos, int darkness)
        {   return 15;
        }

        @Override
        public WorldLightManager getLightEngine()
        {   return Minecraft.getInstance().level.getLightEngine();
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver)
        {   return resolver.getColor(biome, pos.getX(), pos.getZ());
        }
    }
}
