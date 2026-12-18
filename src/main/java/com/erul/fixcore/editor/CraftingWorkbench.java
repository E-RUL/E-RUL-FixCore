package com.erul.fixcore.editor;

import betterquesting.api2.client.gui.controls.PanelButton;
import betterquesting.api2.client.gui.misc.GuiRectangle;
import betterquesting.api2.client.gui.panels.content.PanelGeneric;
import betterquesting.api2.client.gui.panels.content.PanelTextBox;
import betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import codechicken.nei.LayoutManager;
import codechicken.nei.drawable.DrawableBuilder;
import codechicken.nei.drawable.DrawableResource;
import codechicken.nei.guihook.GuiContainerManager;
import com.dreammaster.recipes.ShapedUniversalRecipe;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiYesNo;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.oredict.OreDictionary;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

final class CraftingWorkbench extends WorkbenchScreen {
    private static final Minecraft MC = Minecraft.func_71410_x();
    private static final DrawableResource FRAME = new DrawableBuilder("nei:textures/gui/recipebg.png",
        5, 5, 174, 164).setSlices(4, 4, 4, 4).build();
    private static final DrawableResource SLOT = new DrawableBuilder("nei:textures/slot.png",
        0, 0, 18, 18).setTextureSize(18, 18).build();
    private final GuiScreen parent;
    private final CraftingOverrides overrides;
    private final List<Cell> cells = new ArrayList<>();
    private final List<CraftingOverrides.Row> matches = new ArrayList<>();
    private List<CraftingOverrides.Row> rows;
    private CraftingOverrides.Row row;
    private CraftingDraft draft;
    private NBTTagCompound baseline;
    private WorkbenchField input;
    private WorkbenchField output;
    private WorkbenchField amount;
    private WorkbenchField ore;
    private PanelTextBox status;
    private String inputQuery = "";
    private String outputQuery = "";
    private String message;
    private ItemStack backpackSample;
    private int selected;
    private int index;
    private boolean editedOnly;
    private FutureTask<?> pending;
    private Consumer<Object> complete;

    CraftingWorkbench(GuiScreen parent, CraftingOverrides overrides) {
        super(parent);
        useMargins(false);
        this.parent = parent;
        this.overrides = overrides;
        rows = overrides.rows();
        filter();
    }

    @Override GuiRectangle neiFrame(int width, int height) {
        int w = Math.min(302, Math.max(220, width - Math.min(126, width / 3)));
        w = Math.min(w, width);
        int h = Math.min(278, height);
        return new GuiRectangle((width - w) / 2, (height - h) / 2, w, h);
    }

    @Override public void initPanel() {
        String amountText = amount == null ? Integer.toString(draft.output == null ? 1 : draft.output.field_77994_a)
            : amount.getRawText();
        String inputText = input == null ? inputQuery : input.getRawText();
        String outputText = output == null ? outputQuery : output.getRawText();
        super.initPanel();
        cells.clear();
        GuiRectangle frame = neiFrame(getTransform().getWidth(), getTransform().getHeight());
        int x = frame.getX() + 6, y = frame.getY() + 5, w = frame.getWidth() - 12, right = x + w;
        int h = frame.getHeight();
        boolean compact = h < 231;
        addPanel(new PanelGeneric(new GuiRectangle(frame.getX(), frame.getY(), frame.getWidth(), h, 4), null) {
            @Override public void drawPanel(int mx, int my, float tick) {
                GL11.glColor4f(1, 1, 1, 1);
                FRAME.draw(frame.getX(), frame.getY(), frame.getWidth(), h);
            }
        });
        button(x, y, 18, "‹", () -> navigate(() -> MC.func_147108_a(parent)));
        label(x + 23, y + 4, 95, "工作台合成配方");
        button(right - 116, y, 48, editedOnly ? "已修改" : "全部配方", () -> navigate(() -> {
            editedOnly = !editedOnly;
            filter();
            initPanel();
        }));
        button(right - 65, y, 65, "＋ 新建", () -> navigate(() -> show(null)));
        int half = (w - 49) / 2;
        input = field(x, y + 20, half, inputText, 96);
        output = field(x + half + 3, y + 20, w - half - 48, outputText, 96);
        button(right - 42, y + 20, 42, "搜索", () -> navigate(() -> {
            inputQuery = input.getRawText().trim();
            outputQuery = output.getRawText().trim();
            filter();
            initPanel();
        }));
        label(x + 2, y + 38, half, "材料名称");
        label(x + half + 5, y + 38, half, "产物名称");
        button(x, y + 53, 16, "<", () -> navigate(() -> step(-1)));
        button(x + 19, y + 53, 16, ">", () -> navigate(() -> step(1)));
        label(x + 40, y + 57, 83, row == null ? "新配方" : (index + 1) + "/" + matches.size());
        button(right - 111, y + 53, 56, draft.shapeless ? "无序" : "有序", () -> {
            if (row != null && CraftingDraft.fixedType(row.original)) {
                setStatus("这条配方需要保留原有的有序或无序规则");
            } else change(() -> draft.shapeless = !draft.shapeless);
        });
        if (!draft.shapeless) {
            button(right - 52, y + 53, 52, draft.mirrored ? "可镜像" : "固定方向", () -> {
                if (row != null && row.original instanceof ShapedUniversalRecipe) {
                    setStatus("此 GTNH 配方只支持固定方向");
                } else change(() -> draft.mirrored = !draft.mirrored);
            });
        }

        int gridX = frame.getX() + (frame.getWidth() - 110) / 2;
        int gridY = y + 73;
        for (int i = 0; i < 9; i++) recipeCell(i, gridX + i % 3 * 18, gridY + i / 3 * 18);
        label(gridX + 59, gridY + 21, 22, "→");
        recipeCell(9, gridX + 85, gridY + 18);
        label(gridX + 84, gridY + 39, 20, "数量");
        amount = field(gridX + 106, gridY + 37, 25, amountText, 3);

        int toolsY = gridY + 57;
        ore = field(x, toolsY, w - 65, selected >= 0 && draft.grid[selected] instanceof String
            ? (String) draft.grid[selected] : "", 96);
        button(right - 62, toolsY, 62, "设词典材料", () -> {
            String name = ore.getRawText().trim();
            if (selected < 0) setStatus("先点击一个材料槽，再输入矿物词典名称");
            else if (!OreDictionary.doesOreNameExist(name)) setStatus("找不到矿物词典条目 " + name);
            else change(() -> draft.grid[selected] = name);
        });
        button(x, toolsY + 20, 45, "查冲突", this::checkConflicts);
        button(x + 48, toolsY + 20, 36, "放弃", () -> navigate(() -> show(row)));
        if (row != null) {
            if (overrides.edited(row) && row.original != null) {
                button(x + 87, toolsY + 20, 32, "还原", () -> confirm("还原原配方？", () -> save(null, true)));
            }
            if (!overrides.removed(row)) {
                button(right - 88, toolsY + 20, 42, row.original == null ? "删除" : "停用",
                    () -> confirm("移除这条合成配方？", () -> save(null, false)));
            }
        }
        button(right - 42, toolsY + 20, 42, "保存", () -> { if (collect()) save(draft, false); });
        status = label(x, toolsY + 40, w, message.isEmpty() && overrides.removed(row) ? "这条配方已停用" : message);
        if (!compact) addBackpack(frame, toolsY + 55);
        else if (message.isEmpty()) setStatus("从 NEI 拖入物品，右键清空槽位");
    }

    private void addBackpack(GuiRectangle frame, int y) {
        int x = frame.getX() + (frame.getWidth() - 162) / 2;
        label(x, y, 170, "背包 · 拖入配方槽");
        for (int i = 0; i < 36; i++) {
            int slot = (i + 9) % 36;
            int row = i / 9;
            int first = y + 11 + row * 18;
            if (first + 18 > frame.getY() + frame.getHeight()) break;
            ItemStack stack = MC.field_71439_g.field_71071_by.func_70301_a(slot);
            addCell(new Cell(x + i % 9 * 18, first, stack, -1, "背包", stack == null ? null : () ->
                backpackSample = stack.func_77946_l()));
        }
    }

    private void recipeCell(int slot, int x, int y) {
        Object value = slot == 9 ? draft.output : draft.grid[slot];
        String hint = slot == 9 ? "产物 · 从 NEI 或背包拖入" : value instanceof String
            ? "矿物词典 · " + value : "材料 · 从 NEI 或背包拖入";
        Cell cell = new Cell(x, y, CraftingDraft.sample(value), slot, hint, () -> {
            if (backpackSample != null) {
                ItemStack stack = backpackSample;
                backpackSample = null;
                put(slot, stack);
            } else if (slot < 9) change(() -> selected = slot);
        });
        addCell(cell);
        dropTarget(cell.area, stack -> put(slot, stack));
    }

    private void addCell(Cell cell) {
        cells.add(cell);
        addPanel(cell);
    }

    private void put(int slot, ItemStack sample) {
        change(() -> {
            ItemStack copy = sample.func_77946_l();
            if (slot == 9) draft.output = copy;
            else {
                copy.field_77994_a = 1;
                draft.grid[slot] = copy;
                selected = slot;
            }
        });
    }

    @Override public boolean onMouseRelease(int x, int y, int button) {
        if (button == 0 && backpackSample != null) {
            for (Cell cell : cells) {
                if (cell.slot < 0 || !cell.area.contains(x, y)) continue;
                ItemStack stack = backpackSample;
                backpackSample = null;
                put(cell.slot, stack);
                return true;
            }
        }
        return super.onMouseRelease(x, y, button);
    }

    @Override ItemStack stackAt(int x, int y) {
        for (Cell cell : cells) if (cell.area.contains(x, y)) return cell.stack;
        return null;
    }

    @Override boolean clearSlot(int x, int y) {
        for (Cell cell : cells) {
            if (cell.slot < 0 || !cell.area.contains(x, y)) continue;
            change(() -> {
                if (cell.slot == 9) draft.output = null;
                else {
                    draft.grid[cell.slot] = null;
                    selected = cell.slot;
                }
            });
            return true;
        }
        backpackSample = null;
        return false;
    }

    @Override boolean acceptDrop(int x, int y, ItemStack stack, int button) {
        return pending == null && EditorClient.canEditRecipes() && super.acceptDrop(x, y, stack, button);
    }

    private void filter() {
        matches.clear();
        message = overrides.notice();
        List<CraftingOverrides.Row> partial = new ArrayList<>();
        String inputName = inputQuery.toLowerCase(Locale.ROOT);
        String outputName = outputQuery.toLowerCase(Locale.ROOT);
        boolean searching = !inputName.isEmpty() || !outputName.isEmpty();
        for (CraftingOverrides.Row value : rows) {
            if (editedOnly && !overrides.edited(value)) continue;
            CraftingDraft recipe = searching ? overrides.forSearch(value) : value.base;
            if (!outputName.isEmpty() && !matches(recipe.output, outputName)
                && (recipe == value.base || !matches(value.base.output, outputName))) continue;
            if (!inputName.isEmpty()) {
                boolean found = false;
                for (Object material : recipe.grid) {
                    if (material instanceof String && ((String) material).toLowerCase(Locale.ROOT).contains(inputName)
                        || matches(CraftingDraft.sample(material), inputName)) {
                        found = true;
                        break;
                    }
                }
                if (!found) continue;
            }
            if (outputName.isEmpty() || displayName(recipe.output).equals(outputName)) matches.add(value);
            else partial.add(value);
        }
        matches.addAll(partial);
        index = 0;
        load(matches.isEmpty() ? null : matches.get(0));
        if (message.isEmpty() && matches.isEmpty() && searching) message = "没有匹配的配方";
    }

    private static boolean matches(ItemStack item, String needle) {
        if (item == null) return false;
        String id = RecipeDraft.registeredName(item);
        return displayName(item).contains(needle) || id != null && id.toLowerCase(Locale.ROOT).contains(needle);
    }

    private static String displayName(ItemStack item) {
        try {
            return item.func_82833_r().toLowerCase(Locale.ROOT);
        } catch (RuntimeException invalidDisplayName) {
            return "";
        }
    }

    private void load(CraftingOverrides.Row recipe) {
        row = recipe;
        draft = recipe == null ? new CraftingDraft() : overrides.draft(recipe);
        baseline = draft.toTag();
        selected = -1;
        amount = null;
        backpackSample = null;
    }

    private void show(CraftingOverrides.Row recipe) {
        load(recipe);
        initPanel();
    }

    private void step(int delta) {
        int next = index + delta;
        if (next < 0 || next >= matches.size()) return;
        index = next;
        show(matches.get(index));
    }

    private boolean collect() {
        if (draft.output == null || amount == null) return true;
        try {
            int quantity = Integer.parseInt(amount.getRawText().trim());
            if (quantity < 1 || quantity > draft.output.func_77976_d()) throw new NumberFormatException();
            draft.output.field_77994_a = quantity;
            return true;
        } catch (NumberFormatException failure) {
            setStatus("产物数量须在 1–" + draft.output.func_77976_d() + " 之间");
            return false;
        }
    }

    private void change(Runnable action) {
        if (pending != null || !EditorClient.canEditRecipes() || !collect()) return;
        action.run();
        amount = null;
        initPanel();
    }

    private void navigate(Runnable action) {
        if (pending != null) return;
        if (!collect() || !baseline.equals(draft.toTag())) confirm("放弃未保存的修改？", action);
        else action.run();
    }

    private void confirm(String text, Runnable action) {
        MC.func_147108_a(new GuiYesNo((yes, id) -> {
            MC.func_147108_a(presentedScreen());
            if (yes) action.run();
        }, text, "", 0));
    }

    private void save(CraftingDraft value, boolean restore) {
        if (pending != null || !EditorClient.canEditRecipes()) return;
        CraftingOverrides.Row target = row;
        CraftingDraft snapshot = value == null ? null : CraftingDraft.fromTag(value.toTag());
        complete = result -> {
            CraftingOverrides.Row saved = (CraftingOverrides.Row) result;
            rows = overrides.rows();
            filter();
            for (int i = 0; saved != null && i < matches.size(); i++) {
                CraftingOverrides.Row candidate = matches.get(i);
                if (saved.original != null ? saved.original == candidate.original : saved.id.equals(candidate.id)) {
                    index = i;
                    load(candidate);
                    break;
                }
            }
            setStatus("已保存。NEI 已更新，重载或重新进入世界后实装");
            initPanel();
        };
        pending = EditorClient.submitInfusionEdit(() -> overrides.save(target, snapshot, restore));
        setStatus("正在保存…");
    }

    private void checkConflicts() {
        if (pending != null || !EditorClient.canEditRecipes() || !collect()) return;
        CraftingOverrides.Row target = row;
        CraftingDraft value = CraftingDraft.fromTag(draft.toTag());
        net.minecraft.server.integrated.IntegratedServer server = MC.func_71401_C();
        int dimension = MC.field_71439_g.field_71093_bK;
        complete = result -> setStatus((String) result);
        pending = EditorClient.submitInfusionEdit(() -> overrides.conflict(target, value, server.func_71218_a(dimension)));
        setStatus("正在检查冲突…");
    }

    @Override public void func_73876_c() {
        super.func_73876_c();
        if (pending == null || !pending.isDone()) return;
        try {
            complete.accept(pending.get());
        } catch (ExecutionException failure) {
            Throwable cause = failure.getCause();
            setStatus("操作失败：" + (cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage()));
        } catch (CancellationException failure) {
            setStatus("世界已关闭");
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            setStatus("操作已中断");
        } finally {
            pending = null;
        }
    }

    @Override public void func_73869_a(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) navigate(() -> MC.func_147108_a(parent));
        else super.func_73869_a(c, key);
    }

    private void setStatus(String text) {
        message = text;
        if (status != null) status.setText(text);
    }

    private void button(int x, int y, int width, String text, Runnable action) {
        addPanel(new PanelButton(new GuiRectangle(x, y, width, 17), 0, text) {
            @Override public void drawPanel(int mx, int my, float tick) {
                GL11.glColor4f(1, 1, 1, 1);
                LayoutManager.drawButtonBackground(x, y, width, 17, true, getTransform().contains(mx, my) ? 2 : 1);
                func_73732_a(field_146289_q, text, x + width / 2, y + 4, 0xFFFFFF);
            }
        }.setClickAction(button -> { if (pending == null) action.run(); }));
    }

    private PanelTextBox label(int x, int y, int width, String text) {
        PanelTextBox label = new PanelTextBox(new GuiRectangle(x, y, width, 12), text)
            .setColor(new GuiColorStatic(0xFF404040)).enableShadow(false);
        addPanel(label);
        return label;
    }

    private WorkbenchField field(int x, int y, int width, String text, int maxLength) {
        WorkbenchField field = new WorkbenchField(new GuiRectangle(x, y, width, 17), text);
        field.setMaxLength(maxLength);
        addPanel(field);
        return field;
    }

    private final class Cell extends PanelGeneric {
        final GuiRectangle area;
        final ItemStack stack;
        final int slot;
        final String hint;
        final Runnable click;

        Cell(int x, int y, ItemStack stack, int slot, String hint, Runnable click) {
            super(new GuiRectangle(x, y, 18, 18, 2), null);
            area = new GuiRectangle(x, y, 18, 18);
            this.stack = stack;
            this.slot = slot;
            this.hint = hint;
            this.click = click;
        }

        @Override public void drawPanel(int mx, int my, float tick) {
            int x = area.getX(), y = area.getY();
            GL11.glColor4f(1, 1, 1, 1);
            SLOT.draw(x, y);
            if (stack != null) GuiContainerManager.drawItem(x + 1, y + 1, stack);
            if (slot >= 0 && slot < 9 && selected == slot) {
                func_73734_a(x, y, x + 18, y + 1, 0xFF2A82BB);
                func_73734_a(x, y + 17, x + 18, y + 18, 0xFF2A82BB);
            }
        }

        @Override public boolean onMouseClick(int x, int y, int button) {
            if (button != 0 || click == null || pending != null || !area.contains(x, y)) return false;
            click.run();
            return true;
        }

        @Override public List<String> getTooltip(int x, int y) {
            return stack == null && area.contains(x, y) ? Collections.singletonList(hint) : Collections.emptyList();
        }
    }
}
