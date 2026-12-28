package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.mojang.blaze3d.vertex.IVertexBuilder;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Atlases;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.RenderTypeLookup;
import net.minecraft.client.renderer.model.BakedQuad;
import net.minecraft.client.renderer.model.IBakedModel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.fluid.FluidState;
import net.minecraft.inventory.container.PlayerContainer;
import net.minecraft.item.ItemStack;
import net.minecraft.state.properties.BlockStateProperties;
import net.minecraft.state.properties.DoubleBlockHalf;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Direction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.vector.Matrix3f;
import net.minecraft.util.math.vector.Matrix4f;
import net.minecraft.util.math.vector.Vector3f;
import net.minecraft.world.EmptyBlockReader;
import net.minecraftforge.client.model.data.EmptyModelData;
import net.minecraftforge.fluids.FluidAttributes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Draws blocks as isometric 3D models
 */
public class BlockIconRenderer
{
    private static final float FLUID_HEIGHT = 8 / 9f;
    private static final long MODEL_SEED = 42;
    private static final int FULL_BRIGHT = 0xF000F0;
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
    private static final Map<Block, TileEntity> BLOCK_ENTITIES = new HashMap<>();

    public static void render(GuiGraphics graphics, Block block, int x, int y)
    {
        Minecraft minecraft = Minecraft.getInstance();
        ItemStack stack = new ItemStack(block.asItem());
        // Items that are already 3D look like they do in the inventory
        if (!stack.isEmpty() && minecraft.getItemRenderer().getModel(stack, null, null).isGui3d())
        {   graphics.renderItem(stack, x, y);
            return;
        }
        BlockState state = block.defaultBlockState();
        if (state.getRenderShape() == BlockRenderType.MODEL)
        {
            boolean isTall = state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF);
            // Turn crosses so that neither plane is edge-on
            MatrixStack pose = setUpPose(graphics, x, y, isTall ? 0.42f : 0.625f, isTall ? 2 : 1, isCross(state) ? 270 : 225);
            renderModel(graphics, pose, state);
            if (isTall)
            {   pose.translate(0, 1, 0);
                renderModel(graphics, pose, state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
            }
        }
        else if (!state.getFluidState().isEmpty() && state.getRenderShape() == BlockRenderType.INVISIBLE)
        {
            MatrixStack pose = setUpPose(graphics, x, y, 0.625f, 1, 225);
            renderFluid(graphics, pose, state.getFluidState());
        }
        else
        {
            TileEntity blockEntity = getBlockEntity(block);
            if (blockEntity == null)
            {   renderFlat(graphics, stack, state, x, y);
                return;
            }
            MatrixStack pose = setUpPose(graphics, x, y, 0.625f, 1, 225);
            try
            {   TileEntityRendererDispatcher.instance.renderItem(blockEntity, pose, graphics.bufferSource(), FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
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
    private static MatrixStack setUpPose(GuiGraphics graphics, int x, int y, float scale, int height, float yaw)
    {
        MatrixStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + 8, y + 8, 150);
        // Items are lit with the flip applied to their normals
        pose.last().pose().multiply(Matrix4f.createScaleMatrix(1, -1, 1));
        pose.last().normal().mul(Matrix3f.createScaleMatrix(1, -1, 1));
        pose.scale(16, 16, 16);
        pose.mulPose(Vector3f.XP.rotationDegrees(30));
        pose.mulPose(Vector3f.YP.rotationDegrees(yaw));
        pose.scale(scale, scale, scale);
        pose.translate(-0.5, -height / 2.0, -0.5);
        return pose;
    }

    private static void renderModel(GuiGraphics graphics, MatrixStack pose, BlockState state)
    {
        Minecraft minecraft = Minecraft.getInstance();
        IBakedModel model = minecraft.getBlockRenderer().getBlockModel(state);
        IVertexBuilder buffer = graphics.bufferSource().getBuffer(RenderTypeLookup.getRenderType(state, true));
        // Translucent blocks that give off light, like portals, aren't shaded
        boolean glows = RenderTypeLookup.canRenderInLayer(state, RenderType.translucent()) && state.getLightEmission() > 0;
        for (BakedQuad quad : getQuads(model, state))
        {
            int color = quad.isTinted() ? minecraft.getBlockColors().getColor(state, null, null, quad.getTintIndex()) : -1;
            buffer.putBulkData(pose.last(), quad.isShade() && !glows ? quad : unshade(quad), (color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f,
                               FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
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

    private static List<BakedQuad> getQuads(IBakedModel model, BlockState state)
    {
        List<BakedQuad> quads = new ArrayList<>();
        Random random = new Random();
        for (Direction side : Direction.values())
        {   random.setSeed(MODEL_SEED);
            quads.addAll(model.getQuads(state, side, random, EmptyModelData.INSTANCE));
        }
        random.setSeed(MODEL_SEED);
        quads.addAll(model.getQuads(state, null, random, EmptyModelData.INSTANCE));
        return quads;
    }

    // Whether the model is made only of diagonal planes, like flowers
    private static boolean isCross(BlockState state)
    {
        List<BakedQuad> quads = getQuads(Minecraft.getInstance().getBlockRenderer().getBlockModel(state), state);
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

    private static void renderFluid(GuiGraphics graphics, MatrixStack pose, FluidState state)
    {
        FluidAttributes fluid = state.getType().getAttributes();
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(PlayerContainer.BLOCK_ATLAS).apply(fluid.getStillTexture());
        int color = fluid.getColor();
        IVertexBuilder buffer = graphics.bufferSource().getBuffer(Atlases.translucentCullBlockSheet());

        boolean glows = fluid.getLuminosity() > 0;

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
                      .uv2(FULL_BRIGHT)
                      .normal(pose.last().normal(), normal[0], normal[1], normal[2])
                      .endVertex();
            }
        }
    }

    private static TileEntity getBlockEntity(Block block)
    {
        if (!BLOCK_ENTITIES.containsKey(block))
        {   BlockState state = block.defaultBlockState();
            BLOCK_ENTITIES.put(block, block.hasTileEntity(state) ? block.createTileEntity(state, EmptyBlockReader.INSTANCE) : null);
        }
        return BLOCK_ENTITIES.get(block);
    }

    // For blocks with nothing to draw, like barriers
    private static void renderFlat(GuiGraphics graphics, ItemStack stack, BlockState state, int x, int y)
    {
        if (!stack.isEmpty())
        {   graphics.renderItem(stack, x, y);
        }
        else graphics.blit(x, y, 0, 16, 16, Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(state));
    }
}
