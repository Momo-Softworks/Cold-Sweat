package com.momosoftworks.coldsweat.client.gui.tooltip;

import com.mojang.blaze3d.vertex.PoseStack;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.momosoftworks.coldsweat.api.event.core.registry.RegisterInsulationBehaviorsEvent;
import com.momosoftworks.coldsweat.api.insulation.InsulationBehavior;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.common.capability.handler.ItemInsulationManager;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulationTypeData;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientInsulationTooltip implements ClientTooltipComponent
{
    public static final ResourceLocation INSULATION_TOOLTIP_NORMAL = new ResourceLocation("cold_sweat:textures/gui/tooltip/insulation_bar.png");
    public static final ResourceLocation INSULATION_TOOLTIP_CONTRAST = new ResourceLocation("cold_sweat:textures/gui/tooltip/insulation_bar_hc.png");
    public static final Supplier<ResourceLocation> INSULATION_TOOLTIP = () -> ConfigSettings.HIGH_CONTRAST.get() ? INSULATION_TOOLTIP_CONTRAST : INSULATION_TOOLTIP_NORMAL;

    static final int BAR_TEX_WIDTH = 26;
    static final int BAR_TEX_HEIGHT = 16;
    public static final int CELL_WIDTH = 6;
    public static final int CELL_HEIGHT = 6;

    List<InsulatorData> insulation;
    Insulation.Slot slot;
    static int WIDTH = 0;
    ItemStack stack;
    boolean strikethrough;

    private static final Method INNER_BLIT = ObfuscationReflectionHelper.findMethod(GuiComponent.class, "m_93187_",
                                                                                    PoseStack.class, int.class, int.class, int.class,
                                                                                    int.class, int.class, int.class, int.class,
                                                                                    float.class, float.class, int.class, int.class);
    static
    {   INNER_BLIT.setAccessible(true);
    }

    public static void innerBlit(PoseStack poseStack, int x1, int x2, int y1, int y2, int zOffset, int uWidth, int vHeight, float uOffset, float vOffset, int textureWidth, int textureHeight)
    {   try
        {   INNER_BLIT.invoke(null, poseStack, x1, x2, y1, y2, zOffset, uWidth, vHeight, uOffset, vOffset, textureWidth, textureHeight);
        }
        catch (Exception e)
        {   e.printStackTrace();
        }
    }
    public static void blit(PoseStack poseStack, int x, int y, int zOffset, int width, int height, float uOffset, float vOffset, int uWidth, int vHeight, int textureWidth, int textureHeight)
    {   innerBlit(poseStack, x, x + width, y, y + height, zOffset, uWidth, vHeight, uOffset, vOffset, textureWidth, textureHeight);
    }


    public ClientInsulationTooltip(List<InsulatorData> insulation, Insulation.Slot slot, ItemStack stack, boolean strikethrough)
    {
        this.insulation = insulation;
        this.slot = slot;
        this.stack = stack;
        this.strikethrough = strikethrough;
    }

    @Override
    public int getHeight()
    {   return 10;
    }

    @Override
    public int getWidth(Font font)
    {   return WIDTH;
    }

    private List<Cell> collectCells()
    {
        List<Cell> cells = new ArrayList<>();
        for (InsulationContext context : ItemInsulationManager.getTooltipContexts(stack, insulation, Minecraft.getInstance().player))
        {
            if (context.insulation().isRendered())
            {   cells.add(Cell.of(context.insulation(), context.insulator()));
            }
        }
        return cells;
    }

    @Override
    public void renderImage(Font font, int x, int y, PoseStack poseStack, ItemRenderer itemRenderer, int depth)
    {
        List<Cell> posCells = new ArrayList<>();
        List<Cell> negCells = new ArrayList<>();
        int extraCells = 0;
        int usedSlots = 0;
        boolean overflow = Screen.hasControlDown();

        for (InsulatorData data : insulation)
        {
            int cells = data.getCellCount();
            if (data.slots() == 0 && data.slot() == Insulation.Slot.ARMOR)
            {   extraCells += cells;
            }
            // Curios don't occupy slots
            else if (data.slot() != Insulation.Slot.CURIO && cells != data.slots())
            {   overflow = true;
            }
            usedSlots += data.slots();
        }
        for (Cell cell : this.collectCells())
        {
            if (cell.amount() < 0)
            {   negCells.add(cell);
            }
            else posCells.add(cell);
        }
        if (splitIntoCells(posCells).size() > 10 || splitIntoCells(negCells).size() > 10) overflow = true;

        /* Render Bars */
        poseStack.pushPose();
        WIDTH = 0;

        // Positive insulation bar
        if (!posCells.isEmpty() || ConfigSettings.INSULATION_VISIBILITY.get().showsIfEmpty())
        {
            BarType barType = negCells.isEmpty() ? BarType.NONE : BarType.POSITIVE;
            WIDTH += renderBar(poseStack, x + WIDTH, y, posCells, extraCells, usedSlots, overflow, slot, stack, barType);
        }
        // Negative insulation bar
        if (!negCells.isEmpty())
        {
            if (!posCells.isEmpty()) WIDTH += 4;
            WIDTH += renderBar(poseStack, x + WIDTH, y, negCells, 0, usedSlots, overflow, slot, stack, BarType.NEGATIVE);
        }
        poseStack.popPose();
        // Render strikethrough
        if (this.strikethrough)
        {
            Screen.fill(poseStack, x - 1, y + 2, x + 8, y + 3, 0xFFF63232);
            Screen.fill(poseStack, x, y + 3, x + 9, y + 4, 0xFFF63232);
        }
    }

    static void renderCell(PoseStack poseStack, int x, int y, Cell cell, ItemStack stack)
    {
        // Render background
        renderCellBackground(poseStack, x, y);
        // Render cell
        InsulationContext context = new InsulationContext(Minecraft.getInstance().player, stack, cell.insulator(), null, cell.insulation());
        poseStack.pushPose();
        poseStack.translate(x, y, 0);
        InsulationBehavior renderer = getRenderer(cell.type());
        try
        {   renderer.render(poseStack, context);
        }
        catch (Exception e)
        {
            // Stop using the failed renderer to avoid crashing or log spam
            FAILED_RENDERERS.add(renderer);
            ColdSweat.LOGGER.error("Error rendering insulation type {}; using the default renderer", cell.type(), e);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            DEFAULT_RENDERER.render(poseStack, context);
        }
        poseStack.popPose();
    }

    public static void renderCellTexture(PoseStack poseStack, ResourceLocation texture, boolean full, float alpha)
    {
        boolean translucent = alpha < 1f;
        if (translucent)
        {   RenderSystem.enableBlend();
            RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
        }
        RenderSystem.setShaderTexture(0, getTexture(texture));
        Screen.blit(poseStack, 0, 0, 0, full ? 0 : CELL_WIDTH, 0, CELL_WIDTH, CELL_HEIGHT, CELL_WIDTH * 2, CELL_HEIGHT);
        if (translucent)
        {   RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            RenderSystem.disableBlend();
        }
    }

    private static final Map<ResourceLocation, ResourceLocation> TEXTURES = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, ResourceLocation> HC_TEXTURES = new ConcurrentHashMap<>();

    public static ResourceLocation getTexture(ResourceLocation texture)
    {
        ResourceLocation location = TEXTURES.computeIfAbsent(texture, t -> new ResourceLocation(t.getNamespace(), "textures/insulation_type/" + t.getPath() + ".png"));
        if (ConfigSettings.HIGH_CONTRAST.get())
        {
            return HC_TEXTURES.computeIfAbsent(texture, t ->
            {
                ResourceLocation hcLocation = new ResourceLocation(t.getNamespace(), "textures/insulation_type/" + t.getPath() + "_hc.png");
                return Minecraft.getInstance().getResourceManager().getResource(hcLocation).isPresent() ? hcLocation : location;
            });
        }
        return location;
    }

    @SubscribeEvent
    public static void clearTexturesOnReload(RegisterClientReloadListenersEvent event)
    {   event.registerReloadListener((ResourceManagerReloadListener) manager -> HC_TEXTURES.clear());
    }

    private static final InsulationBehavior DEFAULT_RENDERER = new InsulationBehavior() {};
    private static final Set<InsulationBehavior> FAILED_RENDERERS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<Class<?>, Boolean> OVERRIDES_RENDER = new ConcurrentHashMap<>();

    private static InsulationBehavior getRenderer(ResourceLocation type)
    {
        List<InsulationBehavior> behaviors = RegisterInsulationBehaviorsEvent.getBehaviors(type);
        for (int i = behaviors.size() - 1; i >= 0; i--)
        {
            InsulationBehavior behavior = behaviors.get(i);
            if (!FAILED_RENDERERS.contains(behavior) && OVERRIDES_RENDER.computeIfAbsent(behavior.getClass(), ClientInsulationTooltip::overridesRender))
            {   return behavior;
            }
        }
        return DEFAULT_RENDERER;
    }

    private static boolean overridesRender(Class<?> clazz)
    {
        try
        {   return clazz.getMethod("render", PoseStack.class, InsulationContext.class).getDeclaringClass() != InsulationBehavior.class;
        }
        catch (NoSuchMethodException e)
        {   return false;
        }
    }

    static void renderCellBackground(PoseStack poseStack, int x, int y)
    {
        RenderSystem.setShaderTexture(0, INSULATION_TOOLTIP.get());
        // Render background
        Screen.blit(poseStack, x, y, 0, 0, 0, CELL_WIDTH, CELL_HEIGHT, BAR_TEX_WIDTH, BAR_TEX_HEIGHT);
    }

    static void renderIcon(PoseStack poseStack, int x, int y, Insulation.Slot slot, BarType type)
    {
        RenderSystem.setShaderTexture(0, INSULATION_TOOLTIP.get());
        // icon
        switch (slot)
        {
            case ITEM ->  Icon.INSULATION.get().render(poseStack, x, y, 0);
            case ARMOR -> Screen.blit(poseStack, x, y, 0, 18, 8, 8, 8, BAR_TEX_WIDTH, BAR_TEX_HEIGHT);
            case CURIO -> Screen.blit(poseStack, x, y, 0, 18, 0, 8, 8, BAR_TEX_WIDTH, BAR_TEX_HEIGHT);
        }
        // positive/negative sign
        switch (type)
        {
            case POSITIVE -> Screen.blit(poseStack, x + 3, y + 3, 0, 6, 0, 5, 5, BAR_TEX_WIDTH, BAR_TEX_HEIGHT);
            case NEGATIVE -> Screen.blit(poseStack, x + 3, y + 3, 0, 11, 0, 5, 5, BAR_TEX_WIDTH, BAR_TEX_HEIGHT);
        }
    }

    static int renderBar(PoseStack poseStack, int x, int y, List<Cell> cells, int extraCells, int usedSlots, boolean overflow,
                         Insulation.Slot slot, ItemStack stack, BarType type)
    {
        List<Cell> sortedCells = new ArrayList<>(cells);
        sortedCells.sort(Cell.ORDER);

        int armorSlots = slot == Insulation.Slot.ARMOR && type != BarType.NEGATIVE && ItemInsulationManager.isInsulatable(stack)
                         ? ItemInsulationManager.getInsulationSlots(stack)
                         : 0;

        /* Insulation */
        // The frame's left edge is 1px after the 8px icon, and 1px left of the first cell
        int width;
        poseStack.pushPose();
        if (overflow)
        {
            int emptySlots = type == BarType.NEGATIVE ? 0 : armorSlots - usedSlots;
            // Empty slots draw their frame edge 1px left of x; tallies draw it at x
            int barX = x + (emptySlots > 0 ? 10 : 9);
            width = barX - x - 2 + renderOverflowBar(poseStack, barX, y, sortedCells, emptySlots, slot, stack);
        }
        else
        {
            List<Cell> splitCells = splitIntoCells(cells);
            splitCells.sort(Cell.ORDER);
            int barX = x + 10;
            // Bar width, plus the frame's right edge
            width = barX - x + renderNormalBar(poseStack, barX, y, splitCells, Math.max(armorSlots + extraCells, splitCells.size()), slot, stack) + 1;
        }
        poseStack.popPose();
        renderIcon(poseStack, x, y, slot, type);
        return width;
    }

    static List<Cell> splitIntoCells(List<Cell> cells)
    {
        List<Cell> split = new ArrayList<>();
        for (Cell cell : cells)
        {
            double amount = Math.abs(cell.amount());
            double sign = Math.signum(cell.amount());
            int fullCells = (int) Math.floor(amount);
            if (fullCells <= 1 && amount <= 1)
            {   split.add(cell);
                continue;
            }
            for (int i = 0; i < fullCells; i++)
            {   split.add(new Cell(cell.insulation().withAmount(sign), cell.order(), cell.insulator()));
            }
            double remainder = amount - fullCells;
            if (remainder > 0)
            {   split.add(new Cell(cell.insulation().withAmount(sign * remainder), cell.order(), cell.insulator()));
            }
        }
        return split;
    }

    static int renderNormalBar(PoseStack poseStack, int x, int y, List<Cell> cells, int slots, Insulation.Slot slot, ItemStack stack)
    {
        // Cells
        for (int i = 0; i < cells.size(); i++)
        {   renderCell(poseStack, x + i*6, y + 1, cells.get(i), stack);
        }
        // Remaining background
        for (int i = cells.size(); i < slots; i++)
        {   renderCellBackground(poseStack, x + i*6, y + 1);
        }
        // Border
        for (int i = 0; i < slots; i++)
        {   renderCellBorder(poseStack, x + i*6, y + 1, getBorderSegment(slots, i));
        }
        return Math.max(cells.size(), slots) * 6;
    }

    static int renderOverflowBar(PoseStack poseStack, int x, int y, List<Cell> cells, int emptySlots, Insulation.Slot slot, ItemStack stack)
    {
        int width = 0;
        Font font = Minecraft.getInstance().font;
        // Tally up the insulation of each type, keeping the sorted order
        Map<ResourceLocation, Cell> totals = new LinkedHashMap<>();
        for (Cell cell : cells)
        {   totals.merge(cell.type(), cell, (a, b) -> new Cell(a.insulation().withAmount(a.amount() + b.amount()), a.order(), a.insulator()));
        }
        List<Cell> sortedTotals = new ArrayList<>(totals.values());
        sortedTotals.sort(Comparator.comparingInt(Cell::order).thenComparing(cell -> cell.type().toString()));
        int textColor = 10526880;

        poseStack.pushPose();
        if (emptySlots > 0)
        {
            int xOffs = renderEmptyBar(poseStack, x, y + 1, emptySlots);
            width += xOffs;
            poseStack.translate(xOffs, 0, 0);
        }
        for (Cell total : sortedTotals)
        {
            int xOffs = renderOverflowCell(poseStack, font, x + 1, y + 1, total, textColor, slot, stack);
            width += xOffs;
            poseStack.translate(xOffs, 0, 0);
        }
        poseStack.popPose();
        return width;
    }

    static int renderOverflowCell(PoseStack poseStack, Font font, int x, int y, Cell total, int textColor, Insulation.Slot slot, ItemStack stack)
    {
        Number amount = CSMath.truncate(Math.abs(total.amount()), 2);
        if (CSMath.isInteger(amount)) amount = amount.intValue();
        String text = "x" + amount;

        renderCell(poseStack, x, y, total, stack);
        renderCellBorder(poseStack, x, y, BorderSegment.HEAD);
        renderCellBorder(poseStack, x, y, BorderSegment.BODY);
        renderCellBorder(poseStack, x, y, BorderSegment.TAIL);
        poseStack.translate(0, 0, 401);
        Screen.drawString(poseStack, font, text, x + 8, y - 1, textColor);
        poseStack.translate(0, 0, -401);
        // Return the width of the cell and text
        return 12 + font.width(text);
    }

    static int renderEmptyBar(PoseStack poseStack, int x, int y, int size)
    {
        RenderSystem.setShaderTexture(0, INSULATION_TOOLTIP.get());
        for (int i = 0; i < size; i++)
        {
            BorderSegment segment = getBorderSegment(size, i);
            // background
            renderCellBackground(poseStack, x + i * 6, y);
            // border
            renderCellBorder(poseStack, x + i * 6, y, segment);
        }
        poseStack.pushPose();
        poseStack.popPose();
        return size * 6 + 4;
    }

    static void renderCellBorder(PoseStack poseStack, int x, int y, BorderSegment segment)
    {
        RenderSystem.setShaderTexture(0, INSULATION_TOOLTIP.get());
        int vOffset = 8;
        switch (segment)
        {
            case SINGLE ->
            {   renderCellBorder(poseStack, x, y, BorderSegment.HEAD);
                renderCellBorder(poseStack, x, y, BorderSegment.TAIL);
                renderCellBorder(poseStack, x, y, BorderSegment.BODY);
            }
            case HEAD -> Screen.blit(poseStack, x - 1, y - 1, 0, 0, vOffset, 7, 8, BAR_TEX_WIDTH, BAR_TEX_HEIGHT);
            case BODY -> Screen.blit(poseStack, x + 0, y - 1, 0, 2, vOffset, 6, 8, BAR_TEX_WIDTH, BAR_TEX_HEIGHT);
            case TAIL -> Screen.blit(poseStack, x + 0, y - 1, 0, 3, vOffset, 7, 8, BAR_TEX_WIDTH, BAR_TEX_HEIGHT);
        }
    }

    static BorderSegment getBorderSegment(int collectionSize, int index)
    {
        if (collectionSize == 1) return BorderSegment.SINGLE;
        if (index == collectionSize - 1) return BorderSegment.TAIL;
        if (index == 0) return BorderSegment.HEAD;
        return BorderSegment.BODY;
    }

    private enum BorderSegment
    {   HEAD, BODY, TAIL, SINGLE
    }

    private enum BarType
    {   POSITIVE, NEGATIVE, NONE
    }

    record Cell(Insulation insulation, int order, @Nullable ItemStack insulator)
    {
        static final Comparator<Cell> ORDER = Comparator.comparingInt(Cell::order)
            .thenComparing(Comparator.comparingDouble((Cell cell) -> Math.abs(cell.amount())).reversed())
            .thenComparing(cell -> cell.type().toString());

        static Cell of(Insulation insulation, @Nullable ItemStack insulator)
        {   return new Cell(insulation, insulation.getType().map(InsulationTypeData::tooltipOrder).orElse(0), insulator);
        }

        ResourceLocation type()
        {   return insulation.getTypeId();
        }

        double amount()
        {   return insulation.getAmount();
        }
    }
}
