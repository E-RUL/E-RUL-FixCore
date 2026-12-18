package com.erul.fixcore.editor;

import betterquesting.api2.client.gui.controls.PanelButton;
import betterquesting.api2.client.gui.misc.GuiRectangle;
import betterquesting.api2.client.gui.misc.IGuiRect;
import betterquesting.api2.client.gui.panels.content.PanelGeneric;
import betterquesting.api2.client.gui.panels.content.PanelTextBox;
import betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import betterquesting.api2.client.gui.themes.presets.PresetTexture;
import codechicken.nei.LayoutManager;
import codechicken.nei.drawable.DrawableBuilder;
import codechicken.nei.drawable.DrawableResource;
import codechicken.nei.guihook.GuiContainerManager;
import com.gtnewhorizons.aspectrecipeindex.ModItems;
import com.gtnewhorizons.aspectrecipeindex.common.items.ItemAspect;
import com.gtnewhorizons.aspectrecipeindex.util.Util;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.FutureTask;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiYesNo;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import org.lwjgl.opengl.GL11;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.api.crafting.InfusionRecipe;
import thaumcraft.api.research.ResearchCategories;
import thaumcraft.api.research.ResearchItem;

final class InfusionWorkbench extends WorkbenchScreen {
    private static final Minecraft MC = Minecraft.func_71410_x();
    private static final int SLOT = 20;
    private static final int MAX_WIDTH = 288;
    private static final int MAX_HEIGHT = 330;
    private static final int TEXT = 0xFF404040;
    private static final String THAUMCRAFT_ART = "thaumcraft:textures/gui/gui_researchbook_overlay.png";
    private static final DrawableResource RECIPE_FRAME = new DrawableBuilder("nei:textures/gui/recipebg.png",
        5, 5, 174, 164).setSlices(4, 4, 4, 4).build();
    private static final DrawableResource INFUSION_GLYPHS = new DrawableBuilder(THAUMCRAFT_ART, 414, 156, 84, 84)
        .setTextureSize(512, 512).build();
    private static final DrawableResource OUTPUT_SIGIL = new DrawableBuilder(THAUMCRAFT_ART, 40, 6, 32, 34)
        .setTextureSize(512, 512).build();
    private static final DrawableResource EMPTY_SLOT = new DrawableBuilder("nei:textures/slot.png", 0, 0, 18, 18)
        .setTextureSize(18, 18).build();
    private final InfusionOverrides overrides;
    private final GuiScreen parent;
    private final List<InfusionSlot> slots = new ArrayList<>();
    private InfusionRecipe recipe;
    private InfusionDraft draft;
    private NBTTagCompound baseline;
    private PanelTextBox status;
    private String message;
    private WorkbenchField riskField;
    private WorkbenchField quantityField;
    private Aspect quantityAspect;
    private Aspect selectedAspect;
    private int ringPage;
    private int aspectPage;
    private FutureTask<InfusionRecipe> pending;
    private boolean reverting;

    InfusionWorkbench(GuiScreen parent, InfusionOverrides overrides) {
        super(parent);
        this.parent = parent;
        this.overrides = overrides;
        useMargins(false);
        message = overrides.notice();
        load(null);
    }

    private void load(InfusionRecipe value) {
        recipe = value;
        draft = value == null ? new InfusionDraft() : overrides.draft(value);
        while (draft.ring.size() < 4) draft.ring.add(null);
        baseline = draft.toTag();
        riskField = quantityField = null;
        ringPage = aspectPage = 0;
        selectedAspect = null;
    }

    @Override GuiRectangle neiFrame(int width, int height) {
        int w = Math.min(MAX_WIDTH, width - Math.min(112, width / 3));
        int h = Math.min(MAX_HEIGHT, height - 6);
        return new GuiRectangle((width - w) / 2, (height - h) / 2, w, h);
    }

    @Override public void initPanel() {
        String riskText = riskField == null ? Integer.toString(draft.risk) : riskField.getRawText();
        String amountText = quantityField != null && quantityAspect == selectedAspect ? quantityField.getRawText() : null;
        super.initPanel();
        slots.clear();
        GuiRectangle frame = neiFrame(getTransform().getWidth(), getTransform().getHeight());
        int panel = frame.getWidth(), top = frame.getY();
        int left = frame.getX(), right = left + panel, cx = left + panel / 2;
        // BQ draws larger depths first, so the frame and glyphs go behind the slots.
        addPanel(new PanelGeneric(new GuiRectangle(left, top, panel, frame.getHeight(), 4), null) {
            @Override public void drawPanel(int x, int y, float tick) {
                GL11.glColor4f(1, 1, 1, 1);
                RECIPE_FRAME.draw(left, top, panel, frame.getHeight());
                func_73734_a(left + 4, top + 4, right - 4, top + 21, 0xFFA0A0A0);
            }
        });
        button(left + 5, top + 4, 26, "‹", () -> navigate(() -> MC.func_147108_a(parent)));
        label(left + 36, top + 7, 62, "奥术注魔");
        button(right - 86, top + 4, 42, "选配方", () -> navigate(this::openPicker));
        button(right - 42, top + 4, 36, "新建", () -> navigate(() -> { load(null); initPanel(); }));

        int footer = top + frame.getHeight() - 21;
        int radius = Math.max(17, Math.min(75, (frame.getHeight() - 178) / 2));
        int ringY = top + 65 + radius;
        int riskY = ringY + radius + 15;
        addArt(INFUSION_GLYPHS, cx, ringY, Math.min(84, radius * 2 + 10), Math.min(84, radius * 2 + 10));
        addArt(OUTPUT_SIGIL, cx, top + 38, 30, 32);
        addItemSlot(cx, top + 38, draft.output, "产物 · 右键清空",
            stack -> draft.output = InfusionDraft.one(stack), () -> draft.output = null);
        addItemSlot(cx, ringY, draft.center, "中心材料 · 右键清空",
            stack -> draft.center = InfusionDraft.one(stack), () -> draft.center = null);
        addRing(left, right, cx, ringY, radius);
        addResearch(left, right, cx, top);

        label(cx - 36, riskY + 3, 33, "§c风险");
        riskField = new WorkbenchField(new GuiRectangle(cx - 9, riskY, 46, 17), riskText);
        riskField.setMaxLength(10);
        addPanel(riskField);
        addEssentia(left, right, riskY + 20);
        int quantityY = riskY + 42;
        quantityField = null;
        quantityAspect = selectedAspect;
        if (selectedAspect != null) {
            addQuantity(left, quantityY, panel, selectedAspect.getName(), amountText != null
                ? amountText : Integer.toString(draft.aspects.getAmount(selectedAspect)));
        }
        status = textBox(left + 5, footer - 13, panel - 10, message);
        addPanel(status);
        button(right - 46, footer, 40, "保存", () -> save(false));
        if (recipe != null && overrides.edited(recipe)) {
            button(right - 90, footer, 40, "撤销", () -> confirm("撤销这条已保存的修改？", () -> save(true)));
        }
    }

    private void addArt(DrawableResource sprite, int centerX, int centerY, int w, int h) {
        GuiRectangle area = new GuiRectangle(centerX - w / 2, centerY - h / 2, w, h, 3);
        addPanel(new PanelGeneric(area, null) {
            @Override public void drawPanel(int x, int y, float tick) {
                GL11.glColor4f(1, 1, 1, 1);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                GL11.glPushMatrix();
                GL11.glTranslatef(area.getX(), area.getY(), 0);
                GL11.glScalef((float) w / sprite.getWidth(), (float) h / sprite.getHeight(), 1);
                sprite.draw(0, 0);
                GL11.glPopMatrix();
                GL11.glDisable(GL11.GL_BLEND);
            }
        });
    }

    private void addResearch(int left, int right, int cx, int top) {
        ResearchItem research = ResearchCategories.getResearch(draft.research);
        if (research == null) label(left + 7, top + 31, Math.max(28, cx - left - 35), "无研究");
        else if (research.icon_item != null) {
            addSlot(box(left + 7, top + 26), research.icon_item, research.getName(), "", null, null);
        } else {
            label(left + 7, top + 31, Math.max(28, cx - left - 35), field_146289_q.func_78269_a(
                research.getName(), Math.max(27, cx - left - 37)));
        }
        button(right - 50, top + 26, 44, "研究", () -> {
            if (!collect()) return;
            MC.func_147108_a(new ResearchScreen(presentedScreen()));
        });
    }

    private void addRing(int left, int right, int cx, int cy, int radius) {
        int capacity = Math.min(16, Math.max(4, (int) (Math.PI / Math.asin(SLOT / (Math.sqrt(2) * radius)))));
        int last = (draft.ring.size() - 1) / capacity;
        ringPage = Math.min(last, Math.max(0, ringPage));
        int from = ringPage * capacity;
        int count = Math.min(capacity, draft.ring.size() - from);
        for (int i = 0; i < count; i++) {
            int index = from + i;
            double angle = 2 * Math.PI * i / count - Math.PI / 2;
            int x = cx + (int) Math.round(radius * Math.cos(angle));
            int y = cy + (int) Math.round(radius * Math.sin(angle));
            addItemSlot(x, y, draft.ring.get(index), "外围材料 · 右键清空",
                stack -> draft.ring.set(index, InfusionDraft.one(stack)), () -> draft.ring.set(index, null));
        }
        button(left + 7, cy + radius - 9, 19, "+", () -> change(() -> {
            draft.ring.add(null);
            ringPage = (draft.ring.size() - 1) / capacity;
        }));
        if (draft.ring.size() > 4 && draft.ring.get(draft.ring.size() - 1) == null) {
            button(left + 27, cy + radius - 9, 18, "−", () -> change(() ->
                draft.ring.remove(draft.ring.size() - 1)));
        }
        if (last > 0) {
            if (ringPage > 0) button(right - 47, cy + radius - 9, 18, "‹", () -> change(() -> ringPage--));
            if (ringPage < last) button(right - 27, cy + radius - 9, 18, "›", () -> change(() -> ringPage++));
        }
    }

    private void addEssentia(int left, int right, int y) {
        label(left + 8, y + 5, 26, "源质");
        int first = left + 34;
        int capacity = aspectsPerPage(right - left);
        List<Aspect> aspects = new ArrayList<>(draft.aspects.aspects.keySet());
        int last = aspects.size() / capacity;
        aspectPage = Math.min(last, Math.max(0, aspectPage));
        int from = aspectPage * capacity;
        int end = Math.min(aspects.size(), from + capacity);
        for (int i = from; i < end; i++) {
            Aspect aspect = aspects.get(i);
            int amount = draft.aspects.getAmount(aspect);
            ItemStack icon = new ItemStack(ModItems.itemAspect);
            ItemAspect.setAspect(icon, aspect);
            int x = first + (i - from) * 24;
            addSlot(box(x, y), icon, aspect.getName() + " × " + amount, Integer.toString(amount),
                () -> change(() -> selectedAspect = aspect),
                () -> {
                    draft.aspects.remove(aspect);
                    if (selectedAspect == aspect) selectedAspect = null;
                });
            dropTarget(box(x, y), this::dropEssentia);
        }
        if (end < from + capacity) {
            GuiRectangle add = box(first + (end - from) * 24, y);
            addSlot(add, null, "从 NEI 拖入源质图标或装有源质的容器", "+", null, null);
            dropTarget(add, this::dropEssentia);
        }
        if (aspectPage > 0) button(right - 39, y + 1, 16, "‹", () -> change(() -> aspectPage--));
        if (aspectPage < last) button(right - 22, y + 1, 16, "›", () -> change(() -> aspectPage++));
    }

    private void dropEssentia(ItemStack stack) {
        List<Aspect> aspects = Util.getEssentiaFromItem(stack);
        if (aspects.isEmpty()) {
            setStatus("请拖入源质图标或装有源质的容器");
            return;
        }
        change(() -> {
            for (Aspect aspect : aspects) {
                if (draft.aspects.getAmount(aspect) == 0) draft.aspects.add(aspect, 1);
            }
            selectedAspect = aspects.get(0);
            int index = new ArrayList<>(draft.aspects.aspects.keySet()).indexOf(selectedAspect);
            int width = neiFrame(getTransform().getWidth(), getTransform().getHeight()).getWidth();
            aspectPage = index / aspectsPerPage(width);
        });
    }

    private static int aspectsPerPage(int width) { return Math.max(1, (width - 73) / 24); }

    private void addQuantity(int left, int y, int width, String name, String amount) {
        label(left + 8, y + 3, 96, name + "数量");
        quantityField = new WorkbenchField(new GuiRectangle(left + 108, y, Math.min(62, width - 115), 17),
            amount);
        quantityField.setMaxLength(10);
        addPanel(quantityField);
    }

    private boolean collect() {
        if (pending != null) return false;
        try {
            int risk = riskField == null ? draft.risk : Integer.parseInt(riskField.getRawText().trim());
            int amount = quantityField == null ? 1 : Integer.parseInt(quantityField.getRawText().trim());
            if (risk < 0 || amount < 1) throw new NumberFormatException();
            draft.risk = risk;
            if (quantityField != null && selectedAspect != null) draft.aspects.aspects.put(selectedAspect, amount);
            return true;
        } catch (NumberFormatException failure) {
            setStatus("风险须为非负整数，源质量须为正整数");
            return false;
        }
    }

    private void change(Runnable action) {
        if (!collect()) return;
        action.run();
        riskField = quantityField = null;
        setStatus("");
        initPanel();
    }

    private void navigate(Runnable action) {
        if (pending != null) return;
        if (!collect() || !baseline.equals(draft.toTag())) confirm("放弃未保存的注魔配方？", action);
        else action.run();
    }

    private void confirm(String title, Runnable action) {
        MC.func_147108_a(new GuiYesNo((yes, id) -> {
            MC.func_147108_a(presentedScreen());
            if (yes) action.run();
        }, title, "", 0));
    }

    private void openPicker() {
        MC.func_147108_a(new Picker(presentedScreen()));
    }

    private void save(boolean revert) {
        if (pending != null || !EditorClient.canEditRecipes() || !revert && !collect()) return;
        InfusionRecipe previous = recipe;
        InfusionDraft value = InfusionDraft.fromTag(draft.toTag());
        reverting = revert;
        pending = EditorClient.submitInfusionEdit(() -> revert ? overrides.revert(previous) : overrides.save(previous, value));
        setStatus("正在保存注魔配方…");
    }

    @Override public void func_73876_c() {
        super.func_73876_c();
        if (pending == null || !pending.isDone()) return;
        try {
            load(pending.get());
            setStatus(reverting ? "NEI 已恢复。重启或重载配方后实装" : "NEI 已更新。重启或重载配方后实装");
            initPanel();
        } catch (ExecutionException failure) {
            Throwable cause = failure.getCause();
            setStatus("保存失败：" + (cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage()));
        } catch (CancellationException failure) {
            setStatus("世界已关闭");
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            setStatus("保存已中断");
        } finally {
            pending = null;
        }
    }

    @Override public void func_73869_a(char c, int key) {
        if (key == 1) navigate(() -> MC.func_147108_a(parent));
        else super.func_73869_a(c, key);
    }

    @Override boolean acceptDrop(int x, int y, ItemStack stack, int button) {
        return pending == null && super.acceptDrop(x, y, stack, button);
    }

    private void setStatus(String text) {
        message = text;
        if (status != null) status.setText(text);
    }

    private void button(int x, int y, int w, String title, Runnable run) {
        addPanel(new PanelButton(new GuiRectangle(x, y, w, 17), 0, title) {
            @Override public void drawPanel(int mx, int my, float tick) {
                GL11.glColor4f(1, 1, 1, 1);
                LayoutManager.drawButtonBackground(x, y, w, 17, true, getTransform().contains(mx, my) ? 2 : 1);
                int text = field_146289_q.func_78256_a(title);
                field_146289_q.func_78261_a(title, x + (w - text) / 2, y + 4, 0xFFFFFF);
            }
        }.setClickAction(button -> run.run()));
    }

    private void label(int x, int y, int w, String title) {
        addPanel(textBox(x, y, w, title));
    }

    private static PanelTextBox textBox(int x, int y, int w, String title) {
        return new PanelTextBox(new GuiRectangle(x, y, w, 12), title)
            .setColor(new GuiColorStatic(TEXT)).enableShadow(false);
    }

    private void addItemSlot(int x, int y, ItemStack stack, String hint, Consumer<ItemStack> drop, Runnable clear) {
        GuiRectangle position = box(x - SLOT / 2, y - SLOT / 2);
        addSlot(position, stack, hint, "", null, clear);
        dropTarget(position, item -> change(() -> drop.accept(item)));
    }

    private static GuiRectangle box(int x, int y) { return new GuiRectangle(x, y, SLOT, SLOT, 2); }

    private void addSlot(GuiRectangle position, ItemStack stack, String hint, String overlay, Runnable select,
        Runnable clear) {
        InfusionSlot slot = new InfusionSlot(position, stack, hint, overlay, select, clear);
        slots.add(slot);
        addPanel(slot);
    }

    @Override ItemStack stackAt(int x, int y) {
        for (InfusionSlot slot : slots) {
            if (slot.getTransform().contains(x, y)) return slot.stack;
        }
        return null;
    }

    @Override boolean clearSlot(int x, int y) {
        for (InfusionSlot slot : slots) {
            if (slot.clear != null && slot.getTransform().contains(x, y)) {
                if (pending == null && slot.stack != null) {
                    slot.clear.run();
                    setStatus("");
                    initPanel();
                }
                return true;
            }
        }
        return false;
    }

    private final class InfusionSlot extends PanelGeneric {
        final ItemStack stack;
        final String hint;
        final String overlay;
        final Runnable select;
        final Runnable clear;

        InfusionSlot(GuiRectangle position, ItemStack stack, String hint, String overlay, Runnable select,
            Runnable clear) {
            super(position, null);
            this.stack = stack;
            this.hint = hint;
            this.overlay = overlay;
            this.select = select;
            this.clear = clear;
        }

        @Override public void drawPanel(int x, int y, float tick) {
            IGuiRect bounds = getTransform();
            int left = bounds.getX(), top = bounds.getY();
            GL11.glColor4f(1, 1, 1, 1);
            if (stack == null) EMPTY_SLOT.draw(left + 1, top + 1);
            else GuiContainerManager.drawItem(left + 2, top + 2, stack);
            if (!overlay.isEmpty()) {
                int width = field_146289_q.func_78256_a(overlay);
                field_146289_q.func_78261_a(overlay, left + SLOT - width, top + SLOT - 9, 0xFFFFFF);
            }
        }

        @Override public boolean onMouseClick(int x, int y, int button) {
            if (button != 0 || select == null || !getTransform().contains(x, y)) return false;
            select.run();
            return true;
        }

        @Override public List<String> getTooltip(int x, int y) {
            // NEI displays native item tooltips. Keep instructional text on empty targets only.
            return stack == null && getTransform().contains(x, y) ? Collections.singletonList(hint)
                : Collections.emptyList();
        }
    }

    private final class Picker extends WorkbenchScreen {
        private final List<InfusionRecipe> all = overrides.recipes();
        private WorkbenchField search;
        private int page;
        private String query = "";
        private boolean edited;

        Picker(GuiScreen parent) {
            super(parent);
            useMargins(false);
            all.sort(Comparator.comparing(value -> ((ItemStack) value.getRecipeOutput()).func_82833_r()));
        }

        @Override public void initPanel() {
            super.initPanel();
            int width = getTransform().getWidth();
            background(4, 4, width - 8, getTransform().getHeight() - 8, PresetTexture.PANEL_MAIN);
            search = new WorkbenchField(new GuiRectangle(10, 10, width - 20, 20), query);
            addPanel(search.setWatermark("搜索产物、中心材料或物品 ID"));
            refresh();
        }

        @Override public void func_73876_c() {
            if (!query.equals(search.getRawText())) {
                query = search.getRawText();
                page = 0;
                refresh();
            }
        }

        private void refresh() { replaceSearchResults(this::addResults); }

        private void addResults() {
            int width = getTransform().getWidth(), height = getTransform().getHeight();
            int count = Math.max(1, (height - 67) / 21);
            WorkbenchSearch filter = new WorkbenchSearch(query);
            List<InfusionRecipe> results = new ArrayList<>();
            for (InfusionRecipe value : all) {
                if (edited && !overrides.edited(value)) continue;
                ItemStack output = (ItemStack) value.getRecipeOutput();
                ItemStack input = value.getRecipeInput();
                if (filter.matches(output.func_82833_r() + " " + input.func_82833_r(),
                    RecipeDraft.registeredName(output) + " " + RecipeDraft.registeredName(input))) results.add(value);
            }
            int last = Math.max(0, (results.size() - 1) / count);
            page = Math.min(last, Math.max(0, page));
            for (int i = page * count; i < Math.min(results.size(), (page + 1) * count); i++) {
                InfusionRecipe value = results.get(i);
                ItemStack output = (ItemStack) value.getRecipeOutput();
                String label = output.func_82833_r() + (overrides.edited(value) ? "  §a已编辑" : "");
                pickerButton(10, 35 + i % count * 21, width - 20,
                    field_146289_q.func_78269_a(label, width - 31), () -> {
                        load(value);
                        message = "";
                        displayParent();
                    });
            }
            pickerButton(10, height - 27, 40, "返回", this::displayParent);
            pickerButton(54, height - 27, 54, edited ? "全部配方" : "已编辑", () -> {
                edited = !edited;
                page = 0;
                refresh();
            });
            if (page > 0) pickerButton(width - 70, height - 27, 25, "‹", () -> { page--; refresh(); });
            if (page < last) pickerButton(width - 39, height - 27, 25, "›", () -> { page++; refresh(); });
            if (results.isEmpty()) addPanel(new PanelTextBox(new GuiRectangle(10, 39, width - 20, 16), "没有匹配的配方"));
        }

        private void pickerButton(int x, int y, int width, String text, Runnable action) {
            addPanel(new PanelButton(new GuiRectangle(x, y, width, 18), 0, text).setClickAction(button -> action.run()));
        }
    }

    private final class ResearchScreen extends WorkbenchScreen {
        ResearchScreen(GuiScreen parent) {
            super(parent);
            useMargins(false);
        }

        @Override public void initPanel() {
            super.initPanel();
            int width = getTransform().getWidth();
            int x = (width - Math.min(250, width - 12)) / 2;
            int w = width - 2 * x;
            background(x, 8, w, 94, PresetTexture.PANEL_MAIN);
            addPanel(new PanelTextBox(new GuiRectangle(x + 6, 13, w - 12, 18), "已有研究的键名，留空则无需研究"));
            WorkbenchField field = new WorkbenchField(new GuiRectangle(x + 6, 33, w - 12, 19), draft.research);
            addPanel(field);
            PanelTextBox notice = new PanelTextBox(new GuiRectangle(x + 6, 57, w - 12, 14), "");
            addPanel(notice);
            addPanel(new PanelButton(new GuiRectangle(x + 6, 77, 44, 18), 0, "返回")
                .setClickAction(button -> displayParent()));
            addPanel(new PanelButton(new GuiRectangle(x + w - 50, 77, 44, 18), 0, "应用").setClickAction(button -> {
                String key = field.getRawText().trim();
                if (!key.isEmpty() && ResearchCategories.getResearch(key) == null) {
                    notice.setText("找不到研究 " + key);
                    return;
                }
                draft.research = key;
                displayParent();
            }));
        }
    }
}
