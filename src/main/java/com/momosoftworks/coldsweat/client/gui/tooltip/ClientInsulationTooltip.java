package com.momosoftworks.coldsweat.client.gui.tooltip;

import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.util.ARGB;
import org.joml.Matrix3x2fStack;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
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
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

@EventBusSubscriber(value = Dist.CLIENT)
public class ClientInsulationTooltip implements ClientTooltipComponent
{
    public static final Identifier INSULATION_TOOLTIP_NORMAL = Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "textures/gui/tooltip/insulation_bar.png");
    public static final Identifier INSULATION_TOOLTIP_CONTRAST = Identifier.fromNamespaceAndPath(ColdSweat.MOD_ID, "textures/gui/tooltip/insulation_bar_hc.png");
    public static final Supplier<Identifier> INSULATION_TOOLTIP = () -> ConfigSettings.HIGH_CONTRAST.get() ? INSULATION_TOOLTIP_CONTRAST : INSULATION_TOOLTIP_NORMAL;

    static final int BAR_TEX_WIDTH = 26;
    static final int BAR_TEX_HEIGHT = 16;
    public static final int CELL_WIDTH = 6;
    public static final int CELL_HEIGHT = 6;

    List<InsulatorData> insulation;
    Insulation.Slot slot;
    static int WIDTH = 0;
    ItemStack stack;
    boolean strikethrough;

    public ClientInsulationTooltip(List<InsulatorData> insulation, Insulation.Slot slot, ItemStack stack, boolean strikethrough)
    {
        this.insulation = insulation;
        this.slot = slot;
        this.stack = stack;
        this.strikethrough = strikethrough;
    }

    @Override
    public int getHeight(Font font)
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
    public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor graphics)
    {
        Matrix3x2fStack poseStack = graphics.pose();
        List<Cell> posCells = new ArrayList<>();
        List<Cell> negCells = new ArrayList<>();
        int extraCells = 0;
        int usedSlots = 0;
        boolean overflow = Minecraft.getInstance().hasControlDown();

        for (InsulatorData data : insulation)
        {
            int cells = data.getCellCount();
            if (data.slots() == 0 && data.slot() == Insulation.Slot.ARMOR)
            {   extraCells += cells;
            }
            // Curios don't occupy slots
            else if (data.slot() != Insulation.Slot.CURIO)
            {
                // Cells above 1 don't fit in their slot, even if hidden cells make the total match
                boolean hasLargeCell = data.fixedSlots().isEmpty() && data.insulation().stream().anyMatch(insul -> insul.isRendered() && Math.abs(insul.getAmount()) > 1);
                overflow |= cells != data.slots() || hasLargeCell;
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
        poseStack.pushMatrix();
        WIDTH = 0;

        // Positive insulation bar
        if (!posCells.isEmpty() || ConfigSettings.INSULATION_VISIBILITY.get().showsIfEmpty())
        {
            BarType barType = negCells.isEmpty() ? BarType.NONE : BarType.POSITIVE;
            WIDTH += renderBar(graphics, x + WIDTH, y, posCells, extraCells, usedSlots, overflow, slot, stack, barType);
        }
        // Negative insulation bar
        if (!negCells.isEmpty())
        {
            if (!posCells.isEmpty()) WIDTH += 4;
            WIDTH += renderBar(graphics, x + WIDTH, y, negCells, 0, usedSlots, overflow, slot, stack, BarType.NEGATIVE);
        }
        poseStack.popMatrix();
        // Render strikethrough
        if (this.strikethrough)
        {
            graphics.fill(x - 1, y + 2, x + 8, y + 3, 0xFFF63232);
            graphics.fill(x, y + 3, x + 9, y + 4, 0xFFF63232);
        }
    }

    public static void renderCell(GuiGraphicsExtractor graphics, int x, int y, Insulation insulation, ItemStack stack)
    {   renderCell(graphics, x, y, Cell.of(insulation, null), stack);
    }

    static void renderCell(GuiGraphicsExtractor graphics, int x, int y, Cell cell, ItemStack stack)
    {
        // Render background
        renderCellBackground(graphics, x, y);
        // Render cell
        InsulationContext context = new InsulationContext(Minecraft.getInstance().player, stack, cell.insulator(), null, cell.insulation());
        Matrix3x2fStack poseStack = graphics.pose();
        poseStack.pushMatrix();
        poseStack.translate(x, y);
        InsulationBehavior renderer = getRenderer(cell.type());
        try
        {   renderer.renderTooltip(graphics, context);
        }
        catch (Exception e)
        {
            // Stop using the failed renderer to avoid crashing or log spam
            FAILED_RENDERERS.add(renderer);
            ColdSweat.LOGGER.error("Error rendering insulation type {}; using the default renderer", cell.type(), e);
            DEFAULT_RENDERER.renderTooltip(graphics, context);
        }
        poseStack.popMatrix();
    }

    public static void renderCellTexture(GuiGraphicsExtractor graphics, Identifier texture, boolean full, float alpha)
    {
        graphics.blit(RenderPipelines.GUI_TEXTURED, getTexture(texture), 0, 0, full ? 0 : CELL_WIDTH, 0, CELL_WIDTH, CELL_HEIGHT, CELL_WIDTH * 2, CELL_HEIGHT, ARGB.white(alpha));
    }

    private static final Map<Identifier, Identifier> TEXTURES = new ConcurrentHashMap<>();
    private static final Map<Identifier, Identifier> HC_TEXTURES = new ConcurrentHashMap<>();

    public static Identifier getTexture(Identifier texture)
    {
        Identifier location = TEXTURES.computeIfAbsent(texture, t -> Identifier.fromNamespaceAndPath(t.getNamespace(), "textures/insulation_type/" + t.getPath() + ".png"));
        if (ConfigSettings.HIGH_CONTRAST.get())
        {
            return HC_TEXTURES.computeIfAbsent(texture, t ->
            {
                Identifier hcLocation = Identifier.fromNamespaceAndPath(t.getNamespace(), "textures/insulation_type/" + t.getPath() + "_hc.png");
                return Minecraft.getInstance().getResourceManager().getResource(hcLocation).isPresent() ? hcLocation : location;
            });
        }
        return location;
    }

    @SubscribeEvent
    public static void clearTexturesOnReload(AddClientReloadListenersEvent event)
    {   event.addListener(ColdSweat.createKey("insulation_textures"), (ResourceManagerReloadListener) manager -> HC_TEXTURES.clear());
    }

    private static final InsulationBehavior DEFAULT_RENDERER = new InsulationBehavior() {};
    private static final Set<InsulationBehavior> FAILED_RENDERERS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<Class<?>, Boolean> OVERRIDES_RENDER = new ConcurrentHashMap<>();

    private static InsulationBehavior getRenderer(Identifier type)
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
        {   return clazz.getMethod("renderTooltip", GuiGraphicsExtractor.class, InsulationContext.class).getDeclaringClass() != InsulationBehavior.class;
        }
        catch (NoSuchMethodException e)
        {   return false;
        }
    }

    static void renderCellBackground(GuiGraphicsExtractor graphics, int x, int y)
    {
        // Render background
        graphics.blit(RenderPipelines.GUI_TEXTURED, INSULATION_TOOLTIP.get(), x, y, 0, 0, CELL_WIDTH, CELL_HEIGHT, BAR_TEX_WIDTH, BAR_TEX_HEIGHT);
    }

    static void renderIcon(GuiGraphicsExtractor graphics, int x, int y, Insulation.Slot slot, BarType type)
    {
        // icon
        switch (slot)
        {
            case ITEM ->  Icon.INSULATION.get().render(graphics, x, y, 0);
            case ARMOR -> graphics.blit(RenderPipelines.GUI_TEXTURED, INSULATION_TOOLTIP.get(), x, y, 18, 8, 8, 8, BAR_TEX_WIDTH, BAR_TEX_HEIGHT);
            case CURIO -> graphics.blit(RenderPipelines.GUI_TEXTURED, INSULATION_TOOLTIP.get(), x, y, 18, 0, 8, 8, BAR_TEX_WIDTH, BAR_TEX_HEIGHT);
        }
        // positive/negative sign
        switch (type)
        {
            case POSITIVE -> graphics.blit(RenderPipelines.GUI_TEXTURED, INSULATION_TOOLTIP.get(), x + 3, y + 3, 6, 0, 5, 5, BAR_TEX_WIDTH, BAR_TEX_HEIGHT);
            case NEGATIVE -> graphics.blit(RenderPipelines.GUI_TEXTURED, INSULATION_TOOLTIP.get(), x + 3, y + 3, 11, 0, 5, 5, BAR_TEX_WIDTH, BAR_TEX_HEIGHT);
        }
    }

    static int renderBar(GuiGraphicsExtractor graphics, int x, int y, List<Cell> cells, int extraCells, int usedSlots, boolean overflow,
                         Insulation.Slot slot, ItemStack stack, BarType type)
    {
        Matrix3x2fStack poseStack = graphics.pose();
        List<Cell> sortedCells = new ArrayList<>(cells);
        sortedCells.sort(Cell.ORDER);

        int armorSlots = slot == Insulation.Slot.ARMOR && type != BarType.NEGATIVE && ItemInsulationManager.isInsulatable(stack)
                         ? ItemInsulationManager.getInsulationSlots(stack)
                         : 0;

        /* Insulation */
        // The frame's left edge is 1px after the 8px icon, and 1px left of the first cell
        int width;
        poseStack.pushMatrix();
        if (overflow)
        {
            int emptySlots = type == BarType.NEGATIVE ? 0 : armorSlots - usedSlots;
            // Empty slots draw their frame edge 1px left of x; tallies draw it at x
            int barX = x + (emptySlots > 0 ? 10 : 9);
            width = barX - x - 2 + renderOverflowBar(graphics, barX, y, sortedCells, emptySlots, slot, stack);
        }
        else
        {
            List<Cell> splitCells = splitIntoCells(cells);
            splitCells.sort(Cell.ORDER);
            int barX = x + 10;
            // Bar width, plus the frame's right edge
            width = barX - x + renderNormalBar(graphics, barX, y, splitCells, Math.max(armorSlots + extraCells, splitCells.size()), slot, stack) + 1;
        }
        poseStack.popMatrix();
        renderIcon(graphics, x, y, slot, type);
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

    static int renderNormalBar(GuiGraphicsExtractor graphics, int x, int y, List<Cell> cells, int slots, Insulation.Slot slot, ItemStack stack)
    {
        // Cells
        for (int i = 0; i < cells.size(); i++)
        {   renderCell(graphics, x + i*6, y + 1, cells.get(i), stack);
        }
        // Remaining background
        for (int i = cells.size(); i < slots; i++)
        {   renderCellBackground(graphics, x + i*6, y + 1);
        }
        // Border
        for (int i = 0; i < slots; i++)
        {   renderCellBorder(graphics, x + i*6, y + 1, getBorderSegment(slots, i));
        }
        return Math.max(cells.size(), slots) * 6;
    }

    static int renderOverflowBar(GuiGraphicsExtractor graphics, int x, int y, List<Cell> cells, int emptySlots, Insulation.Slot slot, ItemStack stack)
    {
        int width = 0;
        Matrix3x2fStack poseStack = graphics.pose();
        Font font = Minecraft.getInstance().font;
        // Tally up the insulation of each type, keeping the sorted order
        Map<Identifier, Cell> totals = new LinkedHashMap<>();
        for (Cell cell : cells)
        {   totals.merge(cell.type(), cell, (a, b) -> new Cell(a.insulation().withAmount(a.amount() + b.amount()), a.order(), a.insulator()));
        }
        List<Cell> sortedTotals = new ArrayList<>(totals.values());
        sortedTotals.sort(Comparator.comparingInt(Cell::order).thenComparing(cell -> cell.type().toString()));
        int textColor = 10526880;

        poseStack.pushMatrix();
        if (emptySlots > 0)
        {
            int xOffs = renderEmptyBar(graphics, x, y + 1, emptySlots);
            width += xOffs;
            poseStack.translate(xOffs, 0);
        }
        for (Cell total : sortedTotals)
        {
            int xOffs = renderOverflowCell(graphics, font, x + 1, y + 1, total, textColor, slot, stack);
            width += xOffs;
            poseStack.translate(xOffs, 0);
        }
        poseStack.popMatrix();
        return width;
    }

    static int renderOverflowCell(GuiGraphicsExtractor graphics, Font font, int x, int y, Cell total, int textColor, Insulation.Slot slot, ItemStack stack)
    {
        Number amount = CSMath.truncate(Math.abs(total.amount()), 2);
        if (CSMath.isInteger(amount)) amount = amount.intValue();
        String text = "x" + amount;

        renderCell(graphics, x, y, total, stack);
        renderCellBorder(graphics, x, y, BorderSegment.HEAD);
        renderCellBorder(graphics, x, y, BorderSegment.BODY);
        renderCellBorder(graphics, x, y, BorderSegment.TAIL);
        graphics.text(font, text, x + 8, y - 1, ClientOnlyHelper.legacyTextColor(textColor));
        // Return the width of the cell and text
        return 12 + font.width(text);
    }

    static int renderEmptyBar(GuiGraphicsExtractor graphics, int x, int y, int size)
    {
        Matrix3x2fStack poseStack = graphics.pose();
        for (int i = 0; i < size; i++)
        {
            BorderSegment segment = getBorderSegment(size, i);
            // background
            renderCellBackground(graphics, x + i * 6, y);
            // border
            renderCellBorder(graphics, x + i * 6, y, segment);
        }
        poseStack.pushMatrix();
        poseStack.popMatrix();
        return size * 6 + 4;
    }

    static void renderCellBorder(GuiGraphicsExtractor graphics, int x, int y, BorderSegment segment)
    {
        int vOffset = 8;
        switch (segment)
        {
            case SINGLE ->
            {   renderCellBorder(graphics, x, y, BorderSegment.HEAD);
                renderCellBorder(graphics, x, y, BorderSegment.TAIL);
                renderCellBorder(graphics, x, y, BorderSegment.BODY);
            }
            case HEAD -> graphics.blit(RenderPipelines.GUI_TEXTURED, INSULATION_TOOLTIP.get(), x - 1, y - 1, 0, vOffset, 7, 8, BAR_TEX_WIDTH, BAR_TEX_HEIGHT);
            case BODY -> graphics.blit(RenderPipelines.GUI_TEXTURED, INSULATION_TOOLTIP.get(), x + 0, y - 1, 2, vOffset, 6, 8, BAR_TEX_WIDTH, BAR_TEX_HEIGHT);
            case TAIL -> graphics.blit(RenderPipelines.GUI_TEXTURED, INSULATION_TOOLTIP.get(), x + 0, y - 1, 3, vOffset, 7, 8, BAR_TEX_WIDTH, BAR_TEX_HEIGHT);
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

        Identifier type()
        {   return insulation.getTypeId();
        }

        double amount()
        {   return insulation.getAmount();
        }
    }
}
