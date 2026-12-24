package com.momosoftworks.coldsweat.client.gui.config.editor;

import com.momosoftworks.coldsweat.util.ClientOnlyHelper;
import com.momosoftworks.coldsweat.api.insulation.ConfiguredInsulation;
import com.momosoftworks.coldsweat.api.insulation.InsulationContext;
import com.momosoftworks.coldsweat.client.event.TooltipHandler;
import com.momosoftworks.coldsweat.client.gui.tooltip.ClientConditionalTooltip;
import com.momosoftworks.coldsweat.client.gui.tooltip.ClientInsulationTooltip;
import com.momosoftworks.coldsweat.client.gui.tooltip.Icon;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulationTypeData;
import com.momosoftworks.coldsweat.data.codec.util.AttributeModifierMap;
import com.momosoftworks.coldsweat.util.math.CSMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Displays insulation in the config menu the same way as it appears on items
 */
public class InsulationTooltipRenderer
{
    public static final int MAX_CELLS = 5;

    /**
     * @return The combined attributes, immunities, and damage multipliers of the insulation
     */
    public static List<ClientTooltipComponent> getEffects(List<ConfiguredInsulation> insulation, ItemStack stack)
    {
        AttributeModifierMap attributes = new AttributeModifierMap();
        Map<Identifier, Double> immunities = new LinkedHashMap<>();
        Map<InsulationTypeData.DamageTypeKey, Double> damage = new LinkedHashMap<>();
        for (ConfiguredInsulation configured : insulation)
        {
            InsulationContext context = new InsulationContext(Minecraft.getInstance().player, stack, null, null, configured.createInstance());
            attributes.putAll(context.getAttributeModifiers());
            context.getModifierImmunities().forEach((id, immunity) -> immunities.merge(id, immunity, Double::sum));
            context.getDamageMultiplierOffsets().forEach((type, offset) -> damage.merge(type, offset, Double::sum));
        }
        List<Component> lines = new ArrayList<>();
        TooltipHandler.addModifierTooltipLines(lines, attributes, false, false);
        TooltipHandler.addImmunityTooltipLines(lines, immunities, false, false);
        TooltipHandler.addDamageMultiplierTooltipLines(lines, damage, false, false);

        List<ClientTooltipComponent> components = new ArrayList<>();
        lines.forEach(line -> components.add(new ClientConditionalTooltip(line, Minecraft.getInstance().font, false, Icon.INSULATION.get())));
        return components;
    }

    public static int getWidth(List<ClientTooltipComponent> tooltip, Font font)
    {   return tooltip.stream().mapToInt(component -> component.getWidth(font)).max().orElse(0);
    }

    public static int getHeight(List<ClientTooltipComponent> tooltip, Font font)
    {   return tooltip.stream().mapToInt(component -> component.getHeight(font)).sum();
    }

    public static void render(GuiGraphicsExtractor graphics, Font font, List<ClientTooltipComponent> tooltip, int x, int y, int width)
    {
        TooltipRenderUtil.extractTooltipBackground(graphics, x, y, width, getHeight(tooltip, font), null);
        for (ClientTooltipComponent component : tooltip)
        {
            component.extractText(graphics, font, x, y);
            component.extractImage(font, x, y, width, component.getHeight(font), graphics);
            y += component.getHeight(font);
        }
    }

    /**
     * Displays cells of insulation in a row, or as a total if there are too many or they are larger than 1
     * @return The width of the cells
     */
    public static int renderCells(GuiGraphicsExtractor graphics, Font font, ConfiguredInsulation insulation, int count, int x, int y, int size)
    {
        if (count == 1 && !insulation.isRendered())
        {   renderIcon(graphics, insulation, x, y, size);
            return size;
        }
        if (count > MAX_CELLS || Math.abs(insulation.getAmount()) > 1 || !insulation.isRendered())
        {
            double total = insulation.getAmount() * count;
            String text = "x" + AbstractElementConfigPage.formatNumber(CSMath.truncate(Math.abs(total), 2));
            renderIcon(graphics, insulation.withAmount(total), x, y, size);
            graphics.text(font, text, x + size + 3, y + (size - font.lineHeight) / 2 + 1, ClientOnlyHelper.legacyTextColor(0xA0A0A0));
            return size + 3 + font.width(text);
        }
        for (int i = 0; i < count; i++)
        {   renderIcon(graphics, insulation, x + i * size, y, size);
        }
        return count * size;
    }

    public static void renderIcon(GuiGraphicsExtractor graphics, ConfiguredInsulation insulation, int x, int y, int size)
    {
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        if (insulation.isRendered())
        {   float scale = (float) size / ClientInsulationTooltip.CELL_WIDTH;
            graphics.pose().scale(scale, scale);
            ClientInsulationTooltip.renderCell(graphics, 0, 0, insulation.createInstance(), new ItemStack(Items.LEATHER_CHESTPLATE));
        }
        // Types that aren't shown in tooltips might not have a texture
        else
        {   Icon icon = Icon.INSULATION.get();
            // Round down to a half pixel, and center the icon
            float scale = size * 2 / icon.width() / 2f;
            graphics.pose().translate((size - icon.width() * scale) / 2, (size - icon.height() * scale) / 2);
            graphics.pose().scale(scale, scale);
            icon.render(graphics, 0, 0, 0);
        }
        graphics.pose().popMatrix();
    }
}
