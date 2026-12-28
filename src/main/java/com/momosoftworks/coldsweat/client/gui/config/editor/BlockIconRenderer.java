package com.momosoftworks.coldsweat.client.gui.config.editor;

import java.util.function.BiPredicate;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Matrix4f;
import com.mojang.math.Vector3f;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.client.RenderTypeHelper;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.client.model.data.ModelData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;

/**
 * Draws blocks as isometric 3D models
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
    private static final float[][] NORMALS = {{0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    // Holds the block entities of blocks that are drawn by one. Null if it can't be drawn
    private static final Map<Block, BlockEntity> BLOCK_ENTITIES = new HashMap<>();

    private static final Map<BlockState, float[]> FITS = new HashMap<>();

    public static void render(GuiGraphics graphics, Block block, int x, int y)
    {
        // Nothing to show
        if (block.defaultBlockState().isAir()) return;

        Minecraft minecraft = Minecraft.getInstance();
        ItemStack stack = new ItemStack(block.asItem());
        // Items that are already 3D look like they do in the inventory
        if (!stack.is(Items.AIR) && minecraft.getItemRenderer().getModel(stack, null, null, 0).isGui3d())
        {   graphics.renderItem(stack, x, y);
            return;
        }
        BlockState state = block.defaultBlockState();
        if (state.getRenderShape() == RenderShape.MODEL)
        {
            boolean isTall = state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF);
            // Turn crosses so that neither plane is edge-on
            float yaw = isCross(state) ? 270 : 225;
            float[] fit = getFit(state, yaw);
            PoseStack pose = setUpPose(graphics, x, y, fit[0], isTall ? 2 : 1, yaw, fit[1], fit[2]);
            renderModel(graphics, pose, state);
            if (isTall)
            {   pose.translate(0, 1, 0);
                renderModel(graphics, pose, state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
            }
        }
        else if (!state.getFluidState().isEmpty() && state.getRenderShape() == RenderShape.INVISIBLE)
        {
            PoseStack pose = setUpPose(graphics, x, y, DEFAULT_SCALE, 1, 225, 0, 0);
            renderFluid(graphics, pose, state.getFluidState());
        }
        else
        {
            BlockEntity blockEntity = getBlockEntity(block);
            if (blockEntity == null)
            {   renderFlat(graphics, stack, state, x, y);
                return;
            }
            PoseStack pose = setUpPose(graphics, x, y, DEFAULT_SCALE, 1, 225, 0, 0);
            try
            {   minecraft.getBlockEntityRenderDispatcher().renderItem(blockEntity, pose, graphics.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            }
            // Renderers may expect the block to be in a world
            catch (Exception e)
            {   BLOCK_ENTITIES.put(block, null);
            }
        }
        graphics.flush();
        graphics.pose().popPose();
    }

    // Same view as block items in the inventory. The pose must be popped afterward
    private static PoseStack setUpPose(GuiGraphics graphics, int x, int y, float scale, int height, float yaw, float offsetX, float offsetY)
    {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + 8, y + 8, 150);
        pose.mulPoseMatrix(Matrix4f.createScaleMatrix(1, -1, 1));
        pose.scale(16, 16, 16);
        pose.translate(-offsetX, -offsetY, 0);
        pose.mulPose(Vector3f.XP.rotationDegrees(30));
        pose.mulPose(Vector3f.YP.rotationDegrees(yaw));
        pose.scale(scale, scale, scale);
        pose.translate(-0.5, -height / 2.0, -0.5);
        return pose;
    }

    private static void renderModel(GuiGraphics graphics, PoseStack pose, BlockState state)
    {
        Minecraft minecraft = Minecraft.getInstance();
        BakedModel model = minecraft.getBlockRenderer().getBlockModel(state);
        for (RenderType renderType : model.getRenderTypes(state, RandomSource.create(MODEL_SEED), ModelData.EMPTY))
        {
            // The non-culled translucent sheet isn't visible in GUIs on fabulous graphics
            VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderTypeHelper.getEntityRenderType(renderType, true));
            // Translucent blocks that give off light, like portals, aren't shaded
            boolean glows = renderType == RenderType.translucent() && state.getLightEmission() > 0;
            for (BakedQuad quad : getQuads(model, state, renderType))
            {
                int color = quad.isTinted() ? minecraft.getBlockColors().getColor(state, null, null, quad.getTintIndex()) : -1;
                buffer.putBulkData(pose.last(), quad.isShade() && !glows ? quad : unshade(quad), (color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f,
                                   LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            }
        }
    }

    // Lit like the top of a block, which is fully bright
    private static BakedQuad unshade(BakedQuad quad)
    {
        int[] vertices = quad.getVertices().clone();
        // Forge's baked normals would override the quad's direction
        for (int i = 7; i < vertices.length; i += vertices.length / 4)
        {   vertices[i] = 0;
        }
        return new BakedQuad(vertices, quad.getTintIndex(), Direction.UP, quad.getSprite(), false);
    }

    private static List<BakedQuad> getQuads(BakedModel model, BlockState state, @Nullable RenderType renderType)
    {
        List<BakedQuad> quads = new ArrayList<>();
        RandomSource random = RandomSource.create();
        for (Direction side : Direction.values())
        {   random.setSeed(MODEL_SEED);
            quads.addAll(model.getQuads(state, side, random, ModelData.EMPTY, renderType));
        }
        random.setSeed(MODEL_SEED);
        quads.addAll(model.getQuads(state, null, random, ModelData.EMPTY, renderType));
        return quads;
    }

    // Whether the model is made only of diagonal planes, like flowers
    private static boolean isCross(BlockState state)
    {
        List<BakedQuad> quads = getQuads(Minecraft.getInstance().getBlockRenderer().getBlockModel(state), state, null);
        return !quads.isEmpty() && quads.stream().allMatch(quad ->
        {
            int[] data = quad.getVertices();
            int stride = data.length / 4;
            Vector3f[] corners = new Vector3f[3];
            for (int i = 0; i < corners.length; i++)
            {   corners[i] = new Vector3f(Float.intBitsToFloat(data[i * stride]), Float.intBitsToFloat(data[i * stride + 1]), Float.intBitsToFloat(data[i * stride + 2]));
            }
            corners[1].sub(corners[0]);
            corners[2].sub(corners[0]);
            corners[1].cross(corners[2]);
            corners[1].normalize();
            return Math.abs(corners[1].y()) < 0.01 && Math.abs(Math.abs(corners[1].x()) - Math.abs(corners[1].z())) < 0.01;
        });
    }

    // The scale and offset that fit and center the visible part of a block's model
    private static float[] getFit(BlockState state, float yaw)
    {
        float[] fit = FITS.get(state);
        if (fit == null)
        {
            float[] bounds = {Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
            if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF))
            {   addModelBounds(bounds, state, yaw, -1);
                addModelBounds(bounds, state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), yaw, 0);
            }
            else addModelBounds(bounds, state, yaw, -0.5f);
            fit = fitBounds(bounds);
            FITS.put(state, fit);
        }
        return fit;
    }

    private static void addModelBounds(float[] bounds, BlockState state, float yaw, float yShift)
    {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        for (BakedQuad quad : getQuads(model, state, null))
        {
            TextureAtlasSprite sprite = quad.getSprite();
            int width = sprite.getWidth();
            int height = sprite.getHeight();
            int[] data = quad.getVertices();
            float[][] corners = new float[4][3];
            float[][] uvs = new float[4][2];
            for (int i = 0; i < 4; i++)
            {
                int start = i * data.length / 4;
                for (int axis = 0; axis < 3; axis++)
                {   corners[i][axis] = Float.intBitsToFloat(data[start + axis]);
                }
                uvs[i][0] = (Float.intBitsToFloat(data[start + 4]) - sprite.getU0()) / (sprite.getU1() - sprite.getU0()) * width;
                uvs[i][1] = (Float.intBitsToFloat(data[start + 5]) - sprite.getV0()) / (sprite.getV1() - sprite.getV0()) * height;
            }
            addVisibleBounds(bounds, corners, uvs, width, height, (x, y) -> sprite.isTransparent(0, x, y), yaw, yShift);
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

    private static void renderFluid(GuiGraphics graphics, PoseStack pose, FluidState state)
    {
        IClientFluidTypeExtensions fluid = IClientFluidTypeExtensions.of(state.getType());
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(fluid.getStillTexture());
        int color = fluid.getTintColor();
        VertexConsumer buffer = graphics.bufferSource().getBuffer(Sheets.translucentCullBlockSheet());

        boolean glows = state.getFluidType().getLightLevel() > 0;

        for (int face = 0; face < FACES.length; face++)
        {
            // Glowing fluids are only shaded a little
            float[] normal = NORMALS[glows ? 0 : face];
            float shade = glows ? GLOWING_SHADE[face] : 1;
            for (float[] corner : FACES[face])
            {
                // The top is mapped across, and the sides are cut off at the fluid's height
                float u = face < 3 ? corner[0] : corner[2];
                float v = face == 0 ? corner[2] : 1 - corner[1] * FLUID_HEIGHT;
                buffer.vertex(pose.last().pose(), corner[0], corner[1] * FLUID_HEIGHT, corner[2])
                      .color((int) ((color >> 16 & 255) * shade), (int) ((color >> 8 & 255) * shade), (int) ((color & 255) * shade), color >>> 24)
                      .uv(sprite.getU(u * 16), sprite.getV(v * 16))
                      .overlayCoords(OverlayTexture.NO_OVERLAY)
                      .uv2(LightTexture.FULL_BRIGHT)
                      .normal(pose.last().normal(), normal[0], normal[1], normal[2])
                      .endVertex();
            }
        }
    }

    private static BlockEntity getBlockEntity(Block block)
    {
        if (!BLOCK_ENTITIES.containsKey(block))
        {   BLOCK_ENTITIES.put(block, block instanceof EntityBlock entityBlock ? entityBlock.newBlockEntity(BlockPos.ZERO, block.defaultBlockState()) : null);
        }
        return BLOCK_ENTITIES.get(block);
    }

    // For blocks with nothing to draw, like barriers
    private static void renderFlat(GuiGraphics graphics, ItemStack stack, BlockState state, int x, int y)
    {
        if (!stack.is(Items.AIR))
        {   graphics.renderItem(stack, x, y);
        }
        else graphics.blit(x, y, 0, 16, 16, Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(state));
    }
}
