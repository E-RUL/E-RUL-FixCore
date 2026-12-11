package com.erul.fixcore.editor;

import betterquesting.api2.client.gui.misc.GuiRectangle;
import betterquesting.api2.client.gui.panels.content.PanelGeneric;
import betterquesting.api2.client.gui.themes.presets.PresetTexture;
import codechicken.nei.guihook.GuiContainerManager;
import java.util.Collections;
import java.util.List;
import net.minecraft.item.ItemStack;

final class QuestDropSlot extends PanelGeneric {
    private final ItemStack item;
    private final String instruction;

    QuestDropSlot(GuiRectangle bounds, ItemStack item, String instruction) {
        super(bounds, PresetTexture.ITEM_FRAME.getTexture());
        this.item = item == null ? null : item.func_77946_l();
        this.instruction = instruction;
    }

    @Override public void drawPanel(int x, int y, float tick) {
        super.drawPanel(x, y, tick);
        if (item != null && item.func_77973_b() != null) {
            GuiContainerManager.drawItem(getTransform().getX() + 2, getTransform().getY() + 2, item);
        }
    }

    @Override public List<String> getTooltip(int x, int y) {
        return getTransform().contains(x, y) ? Collections.singletonList(instruction) : Collections.emptyList();
    }
}
