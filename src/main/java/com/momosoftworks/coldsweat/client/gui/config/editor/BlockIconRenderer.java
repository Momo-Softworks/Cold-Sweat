package com.momosoftworks.coldsweat.client.gui.config.editor;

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

    public static void render(GuiGraphics graphics, Block block, int x, int y)
    {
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
            PoseStack pose = setUpPose(graphics, x, y, isTall ? 0.42f : 0.625f, isTall ? 2 : 1, isCross(state) ? 270 : 225);
            renderModel(graphics, pose, state);
            if (isTall)
            {   pose.translate(0, 1, 0);
                renderModel(graphics, pose, state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
            }
        }
        else if (!state.getFluidState().isEmpty() && state.getRenderShape() == RenderShape.INVISIBLE)
        {
            PoseStack pose = setUpPose(graphics, x, y, 0.625f, 1, 225);
            renderFluid(graphics, pose, state.getFluidState());
        }
        else
        {
            BlockEntity blockEntity = getBlockEntity(block);
            if (blockEntity == null)
            {   renderFlat(graphics, stack, state, x, y);
                return;
            }
            PoseStack pose = setUpPose(graphics, x, y, 0.625f, 1, 225);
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
    private static PoseStack setUpPose(GuiGraphics graphics, int x, int y, float scale, int height, float yaw)
    {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + 8, y + 8, 150);
        pose.mulPoseMatrix(Matrix4f.createScaleMatrix(1, -1, 1));
        pose.scale(16, 16, 16);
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
