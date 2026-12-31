package com.momosoftworks.coldsweat.client.gui.config.editor;

import java.util.Arrays;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.util.text.StringTextComponent;
import com.mojang.blaze3d.matrix.MatrixStack;
import com.momosoftworks.coldsweat.client.gui.tooltip.ClientConditionalTooltip;
import com.momosoftworks.coldsweat.client.gui.tooltip.Tooltip;
import com.momosoftworks.coldsweat.api.insulation.ConfiguredInsulation;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.client.Minecraft;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import com.momosoftworks.coldsweat.client.gui.config.ConfigPanel;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.math.MathHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * An overlay next to the mouse with a grid of insulation types.<br>
 * Must be opened with {@link Minecraft#pushGuiLayer}, so the screen below is still displayed.
 */
public class InsulationTypePicker extends Screen
{
    private static final int ICON_SIZE = 12;
    private static final int SLOT_SIZE = ICON_SIZE + 4;
    private static final int MARGIN = 6;
    private static final int TOOLTIP_GAP = 9;

    private final List<ConfiguredInsulation> types;
    @Nullable
    private final ConfiguredInsulation selected;
    private final Consumer<ConfiguredInsulation> onPicked;
    private final int columns;
    private final int rows;
    private int left;
    private int top;

    public InsulationTypePicker(List<ConfiguredInsulation> types, @Nullable ConfiguredInsulation selected, Consumer<ConfiguredInsulation> onPicked)
    {
        super(new TranslationTextComponent("cold_sweat.config.insulator.insulation"));
        this.types = types;
        this.selected = selected;
        this.onPicked = onPicked;
        this.columns = CSMath.ceil(Math.sqrt(types.size()));
        this.rows = CSMath.ceil((double) types.size() / columns);

        Minecraft minecraft = Minecraft.getInstance();
        this.left = (int) (minecraft.mouseHandler.xpos() / minecraft.getWindow().getGuiScale()) + 8;
        this.top = (int) (minecraft.mouseHandler.ypos() / minecraft.getWindow().getGuiScale()) - 8;
    }

    @Override
    protected void init()
    {
        this.left = CSMath.clamp(left, MARGIN, this.width - columns * SLOT_SIZE - MARGIN);
        this.top = CSMath.clamp(top, MARGIN, this.height - rows * SLOT_SIZE - MARGIN);
    }

    @Nullable
    private ConfiguredInsulation getTypeAt(double mouseX, double mouseY)
    {
        int column = MathHelper.floor((mouseX - left) / SLOT_SIZE);
        int row = MathHelper.floor((mouseY - top) / SLOT_SIZE);
        if (column < 0 || column >= columns || row < 0 || row * columns + column >= types.size()) return null;
        return types.get(row * columns + column);
    }

    @Override
    public void render(MatrixStack poseStack, int mouseX, int mouseY, float partialTick)
    {
        GuiGraphics graphics = new GuiGraphics(poseStack);
        graphics.renderTooltipBackground(left, top, columns * SLOT_SIZE, rows * SLOT_SIZE, 0);
        ConfiguredInsulation hovered = this.getTypeAt(mouseX, mouseY);
        for (int i = 0; i < types.size(); i++)
        {
            ConfiguredInsulation type = types.get(i);
            int x = left + i % columns * SLOT_SIZE;
            int y = top + i / columns * SLOT_SIZE;
            if (type == hovered || selected != null && type.getTypeId().equals(selected.getTypeId()))
            {   ConfigPanel.render(graphics, type == hovered ? ConfigPanel.Background.HOVERED_SLOT : ConfigPanel.Background.SELECTED_SLOT, x, y, SLOT_SIZE, SLOT_SIZE);
            }
            InsulationTooltipRenderer.renderIcon(graphics, type.withAmount(1), x + 2, y + 2, ICON_SIZE);
        }
        if (hovered == null) return;

        List<Tooltip> tooltip = new ArrayList<>();
        // Types without an icon look the same, so show their ID
        if (!hovered.isRendered())
        {   tooltip.add(new ClientConditionalTooltip(new StringTextComponent(hovered.getTypeId().toString()), font, false, null));
        }
        tooltip.addAll(InsulationTooltipRenderer.getEffects(Arrays.asList(hovered), new ItemStack(Items.LEATHER_CHESTPLATE)));
        if (tooltip.isEmpty()) return;
        int tooltipWidth = InsulationTooltipRenderer.getWidth(tooltip, font);
        // Displayed next to the grid, so it doesn't cover the other types
        int tooltipX = left + columns * SLOT_SIZE + TOOLTIP_GAP;
        if (tooltipX + tooltipWidth + MARGIN > this.width)
        {   tooltipX = Math.max(MARGIN, left - TOOLTIP_GAP - tooltipWidth);
        }
        int tooltipY = CSMath.clamp(top, MARGIN, this.height - InsulationTooltipRenderer.getHeight(tooltip) - MARGIN);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400);
        InsulationTooltipRenderer.render(graphics, font, tooltip, tooltipX, tooltipY, tooltipWidth);
        graphics.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        ConfiguredInsulation type = this.getTypeAt(mouseX, mouseY);
        this.onClose();
        if (type != null)
        {   onPicked.accept(type);
        }
        return true;
    }
}
