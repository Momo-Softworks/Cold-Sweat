package com.momosoftworks.coldsweat.client.gui.config.editor;

import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.network.chat.TextComponent;
import com.momosoftworks.coldsweat.client.gui.config.ConfigTextBox;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.datafixers.util.Either;
import com.momosoftworks.coldsweat.ColdSweat;
import com.momosoftworks.coldsweat.api.insulation.ConfiguredInsulation;
import com.momosoftworks.coldsweat.api.insulation.Insulation;
import com.momosoftworks.coldsweat.client.gui.config.ConfigLabel;
import com.momosoftworks.coldsweat.client.gui.config.ConfigPanel;
import com.momosoftworks.coldsweat.client.gui.tooltip.ClientInsulationTooltip;
import com.momosoftworks.coldsweat.compat.CompatManager;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.config.ConfigEntry;
import com.momosoftworks.coldsweat.data.codec.configuration.InsulatorData;
import com.momosoftworks.coldsweat.data.codec.requirement.ItemRequirement;
import com.momosoftworks.coldsweat.data.codec.util.NegatableList;
import com.momosoftworks.coldsweat.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public class InsulatorConfigPage extends AbstractElementConfigPage<InsulatorData, Item>
{
    private static final InsulatorData DEFAULT = new InsulatorData(new ItemRequirement(new NegatableList<>(), ItemRequirement.NONE.nbt()), Insulation.Slot.ITEM, Optional.empty(),
                                                                   List.of(new ConfiguredInsulation(new ResourceLocation(ColdSweat.MOD_ID, "neutral"), 1)));

    private final InsulatorData original;
    private Insulation.Slot slot;
    private Optional<Integer> slots;
    private final List<InsulationGroup> insulation = new ArrayList<>();

    public InsulatorConfigPage(AbstractConfigListPage<InsulatorData, Item> parentPage, @Nullable ConfigEntry<InsulatorData> entry, @Nullable InsulatorData data)
    {
        super(parentPage, new TranslatableComponent("cold_sweat.config.insulator.title"), entry,
              data == null ? new NegatableList<>() : data.item().merge(ItemRequirement::items),
              data == null || data.item().exclusions().isEmpty() && data.item().requirements().size() <= 1);
        this.original = data == null ? DEFAULT : data;
        this.slot = original.slot();
        this.slots = original.fixedSlots();
        // Combine consecutive cells of the same insulation
        for (ConfiguredInsulation configured : original.insulation())
        {
            InsulationGroup last = insulation.isEmpty() ? null : insulation.get(insulation.size() - 1);
            if (last != null && last.configured.equals(configured)) last.cells++;
            else insulation.add(new InsulationGroup(configured, 1));
        }
    }

    @Override
    protected String getElementName()
    {   return "item";
    }

    @Override
    protected void addOptions()
    {
        this.addButton("slot", Side.LEFT, () -> new TranslatableComponent("cold_sweat.config.insulator.slot").append(": ")
                                                         .append(new TranslatableComponent("cold_sweat.config.insulator.slot." + slot.getSerializedName())),
                       button ->
                       {
                           do slot = this.getNextCycle(slot);
                           while (slot == Insulation.Slot.CURIO && !CompatManager.isCuriosLoaded() && original.slot() != Insulation.Slot.CURIO);
                           this.init(this.minecraft, this.width, this.height);
                       }, false, false, false);

        this.addValidatedInput("slots", "cold_sweat.config.insulator.slots", slots.map(String::valueOf).orElse(""), 40, false, text ->
        {
            if (text.isBlank())
            {   slots = Optional.empty();
                return true;
            }
            int value = Integer.parseInt(text);
            if (value < (slot == Insulation.Slot.ITEM ? 1 : 0)) return false;
            slots = Optional.of(value);
            return true;
        });

        this.addDivider(Side.LEFT);
        this.addInsulationHeader();
        for (int i = 0; i < insulation.size(); i++)
        {   this.addInsulation(insulation.get(i), i);
        }
        this.addButton("add_insulation", Side.LEFT, () -> new TranslatableComponent("cold_sweat.config.insulator.add_insulation"), button ->
        {   this.pickType(new InsulationGroup(DEFAULT.insulation().get(0), 1));
        }, false, false, false);
    }

    // Shows how the insulation will look on the item
    @Override
    protected List<ClientTooltipComponent> getPreviewTooltip()
    {
        InsulatorData data = this.buildConfig();
        ItemStack stack = new ItemStack(previewElements.isEmpty() ? Items.LEATHER : previewElements.get(0));
        List<ClientTooltipComponent> tooltip = new ArrayList<>();
        if (data.hasRenderedInsulation())
        {   tooltip.add(new ClientInsulationTooltip(List.of(data), slot, stack, false));
        }
        tooltip.addAll(InsulationTooltipRenderer.getEffects(data.insulation(), stack));
        return tooltip;
    }

    // Labels the text boxes of each insulation entry
    private void addInsulationHeader()
    {
        ConfigLabel title = new ConfigLabel("", new TranslatableComponent("cold_sweat.config.insulator.insulation"), -6, 3);
        ConfigLabel amount = new ConfigLabel("", new TranslatableComponent("cold_sweat.config.insulator.amount"), title.x + title.getWidth() + 10, 3);
        ConfigLabel times = new ConfigLabel("", new TextComponent("x"), amount.x + amount.getWidth() + 7, 3);
        ConfigLabel cells = new ConfigLabel("", new TranslatableComponent("cold_sweat.config.insulator.cells"), times.x + times.getWidth() + 7, 3);

        List<AbstractWidget> widgets = new ArrayList<>();
        for (ConfigLabel label : List.of(amount, cells))
        {
            ConfigPanel panel = new ConfigPanel(font.lineHeight + 4);
            panel.x = label.x - 4;
            panel.y = 0;
            panel.setWidth(label.getWidth() + 7);
            widgets.add(panel);
        }
        widgets.addAll(List.of(title, amount, times, cells));
        this.addElement("insulation", Side.LEFT, font.lineHeight + 7, true, widgets);
    }

    private void addInsulation(InsulationGroup group, int index)
    {
        ConfigPanel panel = new ConfigPanel();
        Component typeId = new TextComponent(group.configured.getTypeId().toString());
        Button typeButton = new Button(3, 3, 18, 18, typeId, button -> this.pickType(group))
        {
            @Override
            public void renderButton(PoseStack poseStack, int mouseX, int mouseY, float partialTick)
            {
                GuiGraphics graphics = new GuiGraphics(poseStack);
                // Fit the button to the visible cells
                this.setWidth(InsulationTooltipRenderer.renderCells(graphics, font, group.configured, group.cells, this.x + 3, this.y + 3, 12) + 6);
                if (this.isHoveredOrFocused())
                {   graphics.renderOutline(this.x + 1, this.y + 1, this.width - 2, this.height - 2, 0xFFFFFFFF);
                }
            }
        };
        ConfigTextBox amountBox = this.createTextBox(new TranslatableComponent("cold_sweat.config.insulator.amount"), formatNumber(group.configured.getAmount()), 29,
                                               this.trackValidity("amount_" + index, text ->
        {
            double amount = Double.parseDouble(text);
            if (amount == 0 || !Double.isFinite(amount)) return false;
            group.configured = group.configured.withAmount(amount);
            return true;
        }));
        ConfigTextBox countBox = this.createTextBox(new TranslatableComponent("cold_sweat.config.insulator.cells"), String.valueOf(group.cells), 29,
                                              this.trackValidity("cells_" + index, text ->
        {
            int cells = Integer.parseInt(text);
            if (cells < 1 || cells > 100) return false;
            group.cells = cells;
            return true;
        }));
        Button removeButton = this.createRemoveButton(() -> insulation.remove(group));

        ConfigLabel times = new ConfigLabel("", new TextComponent("x"), 0, 8);
        amountBox.y = 3;
        countBox.y = 3;

        this.addElement("insulation_" + index, Side.LEFT, ConfigPanel.HEIGHT + 2, true, List.of(panel, typeButton, amountBox, countBox, removeButton, times),
                        // Types without an icon are identified by their ID
                        group.configured.isRendered() ? new Component[0] : new Component[] {typeId}).onResize(width ->
        {
            panel.setWidth(width);
            removeButton.x = width - 22;
            countBox.x = width - 54;
            times.x = width - 64;
            amountBox.x = width - 97;
        });
    }

    // Opens the type picker, and adds the insulation if it is new
    private void pickType(InsulationGroup group)
    {
        this.minecraft.pushGuiLayer(new InsulationTypePicker(group.getTypeOptions(), insulation.contains(group) ? group.configured : null, type ->
        {
            group.configured = type;
            if (!insulation.contains(group)) insulation.add(group);
            this.init(this.minecraft, this.width, this.height);
        }));
    }

    @Override
    protected InsulatorData buildConfig()
    {
        NegatableList<ItemRequirement> item = original.item();
        if (item.exclusions().isEmpty() && item.requirements().size() <= 1)
        {
            ItemRequirement requirement = item.first().orElse(ItemRequirement.NONE);
            NegatableList<Either<TagKey<Item>, Item>> targets = this.getTargets();
            item = targets.isEmpty() ? new NegatableList<>()
                 : new NegatableList<>(new ItemRequirement(targets, requirement.count(), requirement.durability(), requirement.enchantments(),
                                                           requirement.potion(), requirement.nbt(), requirement.predicate()));
        }
        List<ConfiguredInsulation> cells = insulation.stream().flatMap(group -> Stream.generate(() -> group.configured.withAmount(group.configured.getAmount())).limit(group.cells)).toList();
        return new InsulatorData(item, slot, slots, cells, original.entity(), original.hideIfUnmet(), original.hint(), original.requiredMods());
    }

    private static class InsulationGroup
    {
        private final ConfiguredInsulation original;
        private ConfiguredInsulation configured;
        private int cells;

        InsulationGroup(ConfiguredInsulation configured, int cells)
        {
            this.original = configured;
            this.configured = configured;
            this.cells = cells;
        }

        List<ConfiguredInsulation> getTypeOptions()
        {
            List<ResourceLocation> types = new ArrayList<>(ConfigSettings.INSULATION_TYPES.get().keySet());
            types.removeIf(type -> type.getPath().startsWith("legacy_insulator/"));
            if (!types.contains(original.getTypeId())) types.add(original.getTypeId());
            types.sort(ResourceLocation::compareNamespaced);
            // The original type may be defined inline or have NBT
            return types.stream().map(type -> type.equals(original.getTypeId()) ? original.withAmount(configured.getAmount()) : new ConfiguredInsulation(type, configured.getAmount())).toList();
        }
    }
}
