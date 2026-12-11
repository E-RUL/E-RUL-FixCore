package com.erul.fixcore.editor;

import betterquesting.api.utils.BigItemStack;
import betterquesting.api2.client.gui.controls.PanelButton;
import betterquesting.api2.client.gui.controls.PanelTextField;
import betterquesting.api2.client.gui.misc.GuiRectangle;
import betterquesting.api2.client.gui.panels.content.PanelTextBox;
import betterquesting.api2.client.gui.themes.presets.PresetTexture;
import betterquesting.client.gui2.editors.nbt.GuiItemSelection;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;

final class ItemListEditor extends WorkbenchScreen {
    private final List<BigItemStack> items;
    private int page;

    ItemListEditor(GuiScreen parent, List<BigItemStack> items) {
        super(parent);
        this.items = items;
        useMargins(false);
    }

    @Override public void initPanel() {
        super.initPanel();
        int w = getTransform().getWidth(), h = getTransform().getHeight();
        background(3, 3, w - 6, h - 6, PresetTexture.PANEL_MAIN);
        button(8, 8, 58, "返回草稿", this::displayParent);
        GuiRectangle add = new GuiRectangle(8, 31, 21, 21);
        addPanel(new QuestDropSlot(add, null, "从 NEI 拖入以添加物品"));
        dropTarget(add, stack -> {
            items.add(new BigItemStack(stack));
            page = Integer.MAX_VALUE;
            initPanel();
        });
        label(35, 36, w - 43, "拖入物品以添加");
        if (w >= 210) button(w - 74, 31, 66, "从快捷栏取样", this::addHotbar);

        int rows = Math.max(1, (h - 88) / 25);
        page = Math.max(0, Math.min(page, Math.max(0, (items.size() - 1) / rows)));
        for (int i = page * rows; i < Math.min(items.size(), (page + 1) * rows); i++) {
            int index = i;
            int y = 57 + (i % rows) * 25;
            BigItemStack item = items.get(i);
            ItemStack base = item.getBaseStack();
            GuiRectangle slot = new GuiRectangle(8, y, 21, 21);
            addPanel(new QuestDropSlot(slot, base, "拖入新品以替换，保留条目数量"));
            dropTarget(slot, stack -> {
                BigItemStack replacement = new BigItemStack(stack);
                replacement.stackSize = item.stackSize;
                items.set(index, replacement);
                initPanel();
            });
            String name = base == null || base.func_77973_b() == null ? "未知物品" : base.func_82833_r();
            label(34, y + 4, Math.max(1, w - 152), name + (item.HasTagCompound() ? " §d[NBT]" : ""));
            PanelTextField<String> quantity = new WorkbenchField(new GuiRectangle(w - 113, y + 1, 43, 19),
                Integer.toString(item.stackSize)).setMaxLength(10);
            quantity.setCallback(value -> {
                try {
                    int n = Integer.parseInt(value);
                    if (n > 0) item.stackSize = n;
                } catch (NumberFormatException ignored) {}
            });
            addPanel(quantity);
            button(w - 67, y + 1, 29, "NBT", () -> openDetails(index, item));
            button(w - 35, y + 1, 27, "删除", () -> {
                items.remove(index);
                initPanel();
            });
        }
        if (items.size() > rows) {
            button(8, h - 25, 54, "上一页", () -> { page--; initPanel(); });
            button(66, h - 25, 54, "下一页", () -> { page++; initPanel(); });
            label(126, h - 22, w - 134, "第 " + (page + 1) + " 页");
        }
    }

    private void openDetails(int index, BigItemStack item) {
        Minecraft.func_71410_x().func_147108_a(new GuiItemSelection(presentedScreen(), item.copy(), value -> {
            if (value != null) items.set(index, value.copy());
        }));
    }

    private void addHotbar() {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = Minecraft.func_71410_x().field_71439_g.field_71071_by.func_70301_a(i);
            if (stack != null) items.add(new BigItemStack(stack.func_77946_l()));
        }
        page = Integer.MAX_VALUE;
        initPanel();
    }

    private void button(int x, int y, int w, String text, Runnable action) {
        addPanel(new PanelButton(new GuiRectangle(x, y, w, 18), 0, text).setClickAction(button -> action.run()));
    }

    private void label(int x, int y, int width, String text) {
        addPanel(new PanelTextBox(new GuiRectangle(x, y, width, 16), text));
    }
}
