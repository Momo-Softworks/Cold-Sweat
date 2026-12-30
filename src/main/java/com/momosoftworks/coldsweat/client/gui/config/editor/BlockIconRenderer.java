package com.momosoftworks.coldsweat.client.gui.config.editor;

import net.minecraft.client.resources.model.geometry.ItemQuads;
import java.util.function.Consumer;
import java.util.function.BiPredicate;
import java.util.Map;
import java.util.HashMap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.platform.Transparency;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.FluidState;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws blocks as isometric 3D models, using the same pipeline as inventory items
 */
public class BlockIconRenderer
{
    private static final float FLUID_HEIGHT = 8 / 9f;
    private static final float DEFAULT_SCALE = 0.625f;
    // How much smaller blocks can be enlarged
    private static final float MAX_BOOST = 1.4f;
    // The height of a full block in the isometric view, before scaling
    private static final float CUBE_HEIGHT = 1.573f;
    private static final long MODEL_SEED = 42;
    // Brightness of each face of a glowing fluid, in the order of FACES
    private static final float[] GLOWING_SHADE = {1, 0.7f, 0.7f, 0.85f, 0.85f};
    // Corners of the top and side faces of a cube, wound to face outward
    private static final float[][][] FACES = {
            {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}},
            {{1, 1, 0}, {1, 0, 0}, {0, 0, 0}, {0, 1, 0}},
            {{0, 1, 1}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}},
            {{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}},
            {{1, 1, 1}, {1, 0, 1}, {1, 0, 0}, {1, 1, 0}}};
    private static final Direction[] FACE_DIRECTIONS = {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    private static final Map<BlockState, float[]> FITS = new HashMap<>();

    public static void render(GuiGraphicsExtractor graphics, Block block, int x, int y)
    {
        // Nothing to show
        if (block.defaultBlockState().isAir()) return;

        Minecraft minecraft = Minecraft.getInstance();
        ItemStack stack = new ItemStack(block.asItem());
        // Items that are already 3D look like they do in the inventory
        if (!stack.is(Items.AIR))
        {
            TrackingItemStackRenderState item = new TrackingItemStackRenderState();
            minecraft.getItemModelResolver().updateForTopItem(item, stack, ItemDisplayContext.GUI, minecraft.level, minecraft.player, 0);
            if (item.usesBlockLight() || item.getModelBoundingBox().getZsize() > 0.1)
            {   graphics.item(stack, x, y);
                return;
            }
        }
        BlockState state = block.defaultBlockState();
        TrackingItemStackRenderState icon = new TrackingItemStackRenderState();
        icon.appendModelIdentityElement(BlockIconRenderer.class);
        icon.appendModelIdentityElement(state);

        if (!state.getFluidState().isEmpty() && state.getBlock().asItem() == Items.AIR)
        {   addFluid(icon, state.getFluidState());
        }
        else addBlock(icon, state);

        if (icon.isEmpty())
        {   renderFlat(graphics, stack, state, x, y);
            return;
        }
        graphics.guiRenderState.addItem(new GuiItemRenderState(new Matrix3x2f(graphics.pose()), icon, x, y, graphics.scissorStack.peek()));
    }

    private static void addBlock(TrackingItemStackRenderState icon, BlockState state)
    {
        boolean isTall = state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF);
        BlockState upper = isTall ? state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER) : null;
        BlockModelRenderState model = resolve(state);
        BlockModelRenderState upperModel = isTall ? resolve(upper) : null;
        // The models of invisible blocks are unused, and may lack textures
        boolean isInvisible = state.getRenderShape() == RenderShape.INVISIBLE;
        List<BakedQuad> quads = isInvisible ? new ArrayList<>() : getQuads(model, 0);
        List<BakedQuad> upperQuads = isInvisible || !isTall ? new ArrayList<>() : getQuads(upperModel, 1);
        // Turn crosses so that neither plane is edge-on
        float yaw = isCross(quads) ? 270 : 225;
        float offset = isTall ? -0.5f : 0;

        float[] fit = FITS.computeIfAbsent(state, key ->
        {
            float[] bounds = {Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
            addQuadBounds(bounds, quads, yaw, isTall ? -1 : -0.5f);
            addQuadBounds(bounds, upperQuads, yaw, isTall ? -1 : -0.5f);
            return fitBounds(bounds);
        });

        addQuads(icon, state, model, quads, fit, yaw, offset);
        addSpecial(icon, model, fit, yaw, offset);
        if (isTall)
        {   addQuads(icon, upper, upperModel, upperQuads, fit, yaw, offset);
            addSpecial(icon, upperModel, fit, yaw, offset + 1);
        }
        if (isInvisible && model.specialRenderer == null)
        {   addBlockEntity(icon, state, yaw);
        }
    }

    // For blocks drawn entirely by their block entity, like the hearth
    private static void addBlockEntity(TrackingItemStackRenderState icon, BlockState state, float yaw)
    {
        if (!(state.getBlock() instanceof EntityBlock entityBlock)) return;
        BlockEntity blockEntity = entityBlock.newBlockEntity(BlockPos.ZERO, state);
        if (blockEntity == null) return;
        try
        {
            BlockEntityRenderer<BlockEntity, BlockEntityRenderState> renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(blockEntity);
            if (renderer == null) return;
            BlockEntityRenderState renderState = renderer.createRenderState();
            renderer.extractRenderState(blockEntity, renderState, 0, Vec3.ZERO, null);

            newLayer(icon, DEFAULT_SCALE, yaw, 0, 0).setupSpecialModel(new BlockEntityModel(renderer, renderState), null);
            icon.setAnimated();
        }
        // Renderers may expect the block to be in a world
        catch (Exception ignored) {}
    }

    private record BlockEntityModel(BlockEntityRenderer<BlockEntity, BlockEntityRenderState> renderer,
                                    BlockEntityRenderState state) implements SpecialModelRenderer<Void>
    {
        @Override
        public void submit(Void argument, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, boolean hasFoil, int outlineColor)
        {   this.renderer.submit(this.state, poseStack, collector, new CameraRenderState());
        }

        @Override
        public void getExtents(Consumer<Vector3fc> output) {}

        @Override
        public Void extractArgument(ItemStack stack)
        {   return null;
        }
    }

    private static BlockModelRenderState resolve(BlockState state)
    {
        BlockModelRenderState model = new BlockModelRenderState();
        Minecraft.getInstance().getModelManager().getBlockModelSet().get(state).update(model, state, BlockDisplayContext.create(), MODEL_SEED);
        return model;
    }

    // The model's quads in block space, raised by the given number of blocks
    private static List<BakedQuad> getQuads(BlockModelRenderState model, float height)
    {
        List<BakedQuad> quads = new ArrayList<>();
        if (model.modelParts == null) return quads;

        for (BlockStateModelPart part : model.modelParts)
        {
            for (Direction side : Direction.values())
            {   quads.addAll(part.getQuads(side));
            }
            quads.addAll(part.getQuads(null));
        }
        Matrix4f transform = new Matrix4f().translation(0, height, 0);
        if (model.transformation != null)
        {   transform.mul(model.transformation);
        }
        quads.replaceAll(quad -> new BakedQuad(transform.transformPosition(quad.position0(), new Vector3f()),
                                               transform.transformPosition(quad.position1(), new Vector3f()),
                                               transform.transformPosition(quad.position2(), new Vector3f()),
                                               transform.transformPosition(quad.position3(), new Vector3f()),
                                               quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(),
                                               quad.direction(), quad.materialInfo(), quad.bakedNormals(), quad.bakedColors()));
        return quads;
    }

    // Same view as block items in the inventory
    private static ItemStackRenderState.LayerRenderState newLayer(TrackingItemStackRenderState icon, float scale, float yaw, float offsetX, float offsetY)
    {
        ItemStackRenderState.LayerRenderState layer = icon.newLayer();
        layer.setUsesBlockLight(true);
        layer.setItemTransform(new ItemTransform(new Vector3f(30, yaw, 0), new Vector3f(-offsetX, -offsetY, 0), new Vector3f(scale), new Vector3f()));
        return layer;
    }

    private static void addQuads(TrackingItemStackRenderState icon, BlockState state, BlockModelRenderState model,
                                 List<BakedQuad> quads, float[] fit, float yaw, float offset)
    {
        if (quads.isEmpty()) return;

        ItemStackRenderState.LayerRenderState layer = newLayer(icon, fit[0], yaw, fit[1], fit[2]);
        layer.setLocalTransform(new Matrix4f().translation(0, offset, 0));
        layer.tintLayers().addAll(model.tintLayers());

        List<BakedQuad> layerQuads = new ArrayList<>();
        for (BakedQuad quad : quads)
        {
            BakedQuad.MaterialInfo material = quad.materialInfo();
            // Translucent blocks that give off light, like portals, aren't shaded
            boolean glows = material.layer().translucent() && state.getLightEmission() > 0;
            layerQuads.add(material.shadeDirectionOverride() == null && !glows ? quad : unshade(quad));
            if (material.sprite().contents().isAnimated())
            {   icon.setAnimated();
            }
        }
        layer.setQuads(ItemQuads.split(layerQuads));
    }

    // For parts drawn in code, like signs
    private static void addSpecial(TrackingItemStackRenderState icon, BlockModelRenderState model, float[] fit, float yaw, float offset)
    {
        SpecialModelRenderer<?> renderer = model.specialRenderer;
        if (renderer == null) return;

        ItemStackRenderState.LayerRenderState layer = newLayer(icon, fit[0], yaw, fit[1], fit[2]);
        Matrix4f transform = new Matrix4f().translation(0, offset, 0);
        if (model.specialRendererTransformation != null)
        {   transform.mul(model.specialRendererTransformation);
        }
        layer.setLocalTransform(transform);
        layer.setupSpecialModel(renderer, null);
        icon.setAnimated();
    }

    // Lit like the top of a block, which is fully bright
    private static BakedQuad unshade(BakedQuad quad)
    {
        return new BakedQuad(quad.position0(), quad.position1(), quad.position2(), quad.position3(),
                             quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(),
                             Direction.UP, quad.materialInfo());
    }

    // Whether the model is made only of diagonal planes, like flowers
    private static boolean isCross(List<BakedQuad> quads)
    {
        return !quads.isEmpty() && quads.stream().allMatch(quad ->
        {
            Vector3f first = quad.position1().sub(quad.position0(), new Vector3f());
            Vector3f second = quad.position2().sub(quad.position0(), new Vector3f());
            Vector3f normal = first.cross(second).normalize();
            return Math.abs(normal.y) < 0.01 && Math.abs(Math.abs(normal.x) - Math.abs(normal.z)) < 0.01;
        });
    }

    private static void addQuadBounds(float[] bounds, List<BakedQuad> quads, float yaw, float yShift)
    {
        for (BakedQuad quad : quads)
        {
            TextureAtlasSprite sprite = quad.materialInfo().sprite();
            int width = sprite.contents().width();
            int height = sprite.contents().height();
            float[][] corners = new float[4][];
            float[][] uvs = new float[4][];
            for (int i = 0; i < 4; i++)
            {
                Vector3fc position = quad.position(i);
                corners[i] = new float[] {position.x(), position.y(), position.z()};
                uvs[i] = new float[] {(UVPair.unpackU(quad.packedUV(i)) - sprite.getU0()) / (sprite.getU1() - sprite.getU0()) * width,
                                      (UVPair.unpackV(quad.packedUV(i)) - sprite.getV0()) / (sprite.getV1() - sprite.getV0()) * height};
            }
            addVisibleBounds(bounds, corners, uvs, width, height, (x, y) -> sprite.contents().isTransparent(0, x, y), yaw, yShift);
        }
    }

    // Extends the on-screen bounds by the opaque pixels of a quad. Corners are in blocks, UVs in pixels of the sprite
    private static void addVisibleBounds(float[] bounds, float[][] corners, float[][] uvs, int width, int height,
                                         BiPredicate<Integer, Integer> isTransparent, float yaw, float yShift)
    {
        float du1 = uvs[1][0] - uvs[0][0], dv1 = uvs[1][1] - uvs[0][1];
        float du2 = uvs[2][0] - uvs[0][0], dv2 = uvs[2][1] - uvs[0][1];
        float det = du1 * dv2 - du2 * dv1;
        // The texture can't be mapped onto the quad, so count all of it
        if (Math.abs(det) < 1e-4)
        {
            for (float[] corner : corners)
            {   addPoint(bounds, corner[0], corner[1] + yShift, corner[2], yaw);
            }
            return;
        }
        float minU = Float.MAX_VALUE, minV = Float.MAX_VALUE, maxU = -Float.MAX_VALUE, maxV = -Float.MAX_VALUE;
        for (float[] uv : uvs)
        {   minU = Math.min(minU, uv[0]);
            maxU = Math.max(maxU, uv[0]);
            minV = Math.min(minV, uv[1]);
            maxV = Math.max(maxV, uv[1]);
        }
        for (int x = Math.max(0, (int) Math.floor(minU + 0.05f)); x < Math.min(width, maxU - 0.05f); x++)
        for (int y = Math.max(0, (int) Math.floor(minV + 0.05f)); y < Math.min(height, maxV - 0.05f); y++)
        {
            if (isTransparent.test(x, y)) continue;

            for (int i = 0; i < 4; i++)
            {
                float u = Math.max(minU, Math.min(maxU, x + i % 2)) - uvs[0][0];
                float v = Math.max(minV, Math.min(maxV, y + i / 2)) - uvs[0][1];
                float a = (u * dv2 - v * du2) / det;
                float b = (v * du1 - u * dv1) / det;
                float[] point = new float[3];
                for (int axis = 0; axis < 3; axis++)
                {   point[axis] = corners[0][axis] + a * (corners[1][axis] - corners[0][axis]) + b * (corners[2][axis] - corners[0][axis]);
                }
                addPoint(bounds, point[0], point[1] + yShift, point[2], yaw);
            }
        }
    }

    // Projects a point the same way as the icon's view
    private static void addPoint(float[] bounds, float x, float y, float z, float yaw)
    {
        double turn = Math.toRadians(yaw);
        double tilt = Math.toRadians(30);
        float screenX = (float) ((x - 0.5) * Math.cos(turn) + (z - 0.5) * Math.sin(turn));
        double depth = -(x - 0.5) * Math.sin(turn) + (z - 0.5) * Math.cos(turn);
        float screenY = (float) (y * Math.cos(tilt) - depth * Math.sin(tilt));
        bounds[0] = Math.min(bounds[0], screenX);
        bounds[1] = Math.min(bounds[1], screenY);
        bounds[2] = Math.max(bounds[2], screenX);
        bounds[3] = Math.max(bounds[3], screenY);
    }

    // The scale and offset that fit and center the bounds in the slot
    private static float[] fitBounds(float[] bounds)
    {
        if (bounds[0] > bounds[2])
        {   return new float[] {DEFAULT_SCALE, 0, 0};
        }
        float size = Math.max(bounds[2] - bounds[0], bounds[3] - bounds[1]);
        float scale = DEFAULT_SCALE * Math.min(MAX_BOOST, CUBE_HEIGHT / size);
        return new float[] {scale, (bounds[0] + bounds[2]) / 2 * scale, (bounds[1] + bounds[3]) / 2 * scale};
    }

    private static void addFluid(TrackingItemStackRenderState icon, FluidState state)
    {
        FluidModel model = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(state);
        TextureAtlasSprite sprite = model.stillMaterial().sprite();
        int color = ARGB.opaque(model.fluidTintSource() != null ? model.fluidTintSource().color(state) : -1);
        boolean glows = state.getType().getExtendedProperties().getLightEmission() > 0;

        ItemStackRenderState.LayerRenderState layer = newLayer(icon, DEFAULT_SCALE, 225, 0, 0);
        List<BakedQuad> quads = new ArrayList<>();
        for (int face = 0; face < FACES.length; face++)
        {
            // Glowing fluids are only shaded a little
            float shade = glows ? GLOWING_SHADE[face] : 1;
            layer.tintLayers().add(ARGB.scaleRGB(color, shade));

            Vector3fc[] corners = new Vector3fc[4];
            long[] uvs = new long[4];
            for (int i = 0; i < 4; i++)
            {
                float[] corner = FACES[face][i];
                corners[i] = new Vector3f(corner[0], corner[1] * FLUID_HEIGHT, corner[2]);
                // The top is mapped across, and the sides are cut off at the fluid's height
                float u = face < 3 ? corner[0] : corner[2];
                float v = face == 0 ? corner[2] : 1 - corner[1] * FLUID_HEIGHT;
                uvs[i] = UVPair.pack(sprite.getU(u), sprite.getV(v));
            }
            quads.add(new BakedQuad(corners[0], corners[1], corners[2], corners[3], uvs[0], uvs[1], uvs[2], uvs[3],
                                                      glows ? Direction.UP : FACE_DIRECTIONS[face],
                                                      BakedQuad.MaterialInfo.of(model.stillMaterial(), Transparency.TRANSLUCENT, face, null, 0, false)));
        }
        layer.setQuads(ItemQuads.split(quads));
        if (sprite.contents().isAnimated())
        {   icon.setAnimated();
        }
    }

    // For blocks with nothing to draw, like barriers
    private static void renderFlat(GuiGraphicsExtractor graphics, ItemStack stack, BlockState state, int x, int y)
    {
        if (!stack.is(Items.AIR))
        {   graphics.item(stack, x, y);
        }
        else graphics.blitSprite(GuiPipeline.TEXTURED, Minecraft.getInstance().getModelManager().getBlockStateModelSet().getParticleMaterial(state).sprite(), x, y, 16, 16);
    }
}
