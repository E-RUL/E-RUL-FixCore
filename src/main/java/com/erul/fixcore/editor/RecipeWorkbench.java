package com.erul.fixcore.editor;

import codechicken.nei.ItemPanels;
import codechicken.nei.ItemPanel.ItemPanelSlot;
import codechicken.nei.NEIClientConfig;
import codechicken.nei.NEIClientUtils;
import codechicken.nei.Button;
import codechicken.nei.api.API;
import codechicken.nei.api.INEIGuiHandler;
import codechicken.nei.VisiblityData;
import codechicken.nei.drawable.DrawableBuilder;
import codechicken.nei.drawable.DrawableResource;
import codechicken.nei.guihook.GuiContainerManager;
import codechicken.nei.guihook.IGuiClientSide;
import codechicken.nei.guihook.IGuiHandleMouseWheel;
import codechicken.nei.item.ItemFluidDisplay;
import codechicken.nei.recipe.StackInfo;
import codechicken.nei.recipe.Badge;
import codechicken.lib.vec.Rectangle4i;
import com.gtnewhorizons.modularui.api.drawable.IDrawable;
import com.gtnewhorizons.modularui.api.drawable.UITexture;
import com.gtnewhorizons.modularui.api.math.Pos2d;
import com.gtnewhorizon.cropsnh.api.ICropMutation;
import gregtech.api.recipe.BasicUIProperties;
import gregtech.api.enums.GTValues;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTRecipe.RecipeAssemblyLine;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/** A client-only container so the original NEI side panels operate around the editable recipe. */
final class RecipeWorkbench extends GuiContainer
    implements IGuiClientSide, IGuiHandleMouseWheel {
    private static final int MIN_WIDTH = 196;
    private static final long SEARCH_DELAY_NANOS = 150_000_000L;
    private static final DrawableResource RECIPE_FRAME = new DrawableBuilder("nei:textures/gui/recipebg.png",
        0, 0, 184, 174).setSlices(9, 9, 9, 9).build();
    private static final DrawableResource NEI_SLOT = new DrawableBuilder("nei:textures/slot.png",
        0, 0, 18, 18).setTextureSize(18, 18).build();
    private static final DrawableResource NEI_BACKPACK = new DrawableBuilder("nei:textures/gui/inv.png",
        30, 121, 162, 76).build();

    static void registerNei() {
        API.registerNEIGuiHandler(new INEIGuiHandler() {
            @Override public VisiblityData modifyVisiblity(GuiContainer gui, VisiblityData data) {
                if (gui instanceof RecipeWorkbench) {
                    data.enableDeleteMode = false;
                    data.showUtilityButtons = false;
                    data.showSearchSection = true;
                }
                return data;
            }

            @Override public boolean handleDragNDrop(GuiContainer gui, int x, int y, ItemStack stack, int button) {
                if (!(gui instanceof RecipeWorkbench)) return false;
                RecipeWorkbench editor = (RecipeWorkbench) gui;
                GhostSlot slot = editor.slotAt(x, y);
                if (slot == null || !editor.editable() || editor.pendingNavigation != null) return false;
                editor.put(slot, stack);
                return true;
            }
        });
    }

    private enum Mode { RECIPE, RESEARCH, MACHINES, FILTER, CONFLICTS, VOLTAGES, CONDITIONS }
    private enum Group {
        ITEM_IN(false, false), ITEM_OUT(false, true), FLUID_IN(true, false), FLUID_OUT(true, true), RESEARCH(false, false);
        final boolean fluid;
        final boolean output;
        Group(boolean fluid, boolean output) {
            this.fluid = fluid;
            this.output = output;
        }
    }

    private final GuiScreen parent;
    private final RecipeOverrides overrides;
    private final BackpackPreview backpack;
    private final List<RecipeMap<?>> maps = new ArrayList<>();
    private final List<RecipeRef> recipes = new ArrayList<>();
    private final List<GhostSlot> slots = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private final List<GuiTextField> fields = new ArrayList<>();
    private RecipeMap<?> map;
    private Mode mode = Mode.RECIPE;
    private RecipeRef recipe;
    private RecipeDraft draft;
    private NBTTagCompound baseline;
    private GhostSlot selected;
    private ItemStack dragSource;
    private int dragX;
    private int dragY;
    private boolean dragging;
    private boolean customOnly;
    private boolean confirmDelete;
    private int recipeIndex;
    private int menuPage;
    private int slotPage;
    private int slotPages;
    private int numberY;
    private int bagY;
    private int slotTop;
    private int width;
    private int bagLeft;
    private int itemY;
    private boolean compact;
    private boolean nativeLayout;
    private boolean assemblyLayout;
    private String inputQuery = "";
    private String outputQuery = "";
    private String machineQuery = "";
    private String inputText = "";
    private String outputText = "";
    private String machineText = "";
    private long searchAt;
    private boolean searchBlocked;
    private String message = "";
    private GuiTextField search;
    private GuiTextField inputSearch;
    private GuiTextField outputSearch;
    private GuiTextField ticks;
    private GuiTextField eut;
    private GuiTextField voltage;
    private GuiTextField amperage;
    private boolean directPower;
    private int powerVoltage;
    private int powerAmperage = 1;
    private GuiTextField amount;
    private GuiTextField researchVoltage;
    private GuiTextField researchTime;
    private GuiTextField researchRate;
    private GuiTextField researchAmperage;
    private GuiTextField chance;
    private GuiButton outputChance;
    private final Map<Integer, Integer> positiveInputCounts = new HashMap<>();
    private final Map<RecipeCondition, GuiTextField> conditionFields = new EnumMap<>(RecipeCondition.class);
    private final Map<RecipeCondition, RecipeConditionSlider> conditionSliders = new EnumMap<>(RecipeCondition.class);
    private RecipeConditionSlider draggedCondition;
    private Runnable pendingNavigation;
    private GuiButton discardNavigation;
    private GuiButton cancelNavigation;
    private Map<RecipeCondition, Integer> baseConditions = new EnumMap<>(RecipeCondition.class);
    private List<String> conflictReports = new ArrayList<>();

    RecipeWorkbench(GuiScreen parent, RecipeOverrides overrides) {
        super(new BackpackPreview());
        backpack = (BackpackPreview) field_147002_h;
        this.parent = parent;
        this.overrides = overrides;
        for (RecipeMap<?> candidate : RecipeMap.ALL_RECIPE_MAPS.values()) {
            if (candidate == RecipeMaps.assemblylineVisualRecipes) {
                if (RecipeAssemblyLine.sAssemblylineRecipes.stream().anyMatch(AssemblyLineOverrides::supported)) {
                    maps.add(candidate);
                }
                continue;
            }
            if (AssemblyLineOverrides.MATRIX_MAP.equals(candidate.unlocalizedName)) continue;
            if (candidate.getAllRecipes().stream().anyMatch(r -> visibleRecipe(candidate, r))) maps.add(candidate);
        }
        maps.sort(Comparator.comparing(RecipeWorkbench::mapName));
        map = maps.contains(RecipeMaps.assemblerRecipes) ? RecipeMaps.assemblerRecipes
            : maps.stream().findFirst().orElse(null);
        if (map == null) mode = Mode.MACHINES;
        else refreshRecipes(null);
        message = overrides.notice();
    }

    @Override public void func_73866_w_() {
        width = Math.max(MIN_WIDTH, Math.min(318, field_146294_l - 150));
        field_146999_f = width;
        compact = field_146295_m < 295;
        slotTop = compact ? 44 : 63;
        field_147000_g = Math.max(210, field_146295_m - (compact ? 22 : 38));
        bagY = field_147000_g - 78;
        bagLeft = (width - 162) / 2;
        numberY = bagY - (compact ? 69 : 79);
        itemY = numberY + 37;
        EntityPlayer player = field_146297_k.field_71439_g;
        Container previous = player.field_71070_bA;
        try {
            super.func_73866_w_();
        } finally {
            player.field_71070_bA = previous;
        }
        field_147009_r = Math.max(0, (field_146295_m - field_147000_g - 22) / 2);
        backpack.arrange(bagLeft, bagY);
        refreshBackpack();
        Keyboard.enableRepeatEvents(true);
        rebuild();
        if (pendingNavigation != null) layoutNavigationPrompt();
    }

    @Override public void func_146281_b() {
        clearDrag();
        fields.forEach(field -> field.func_146195_b(false));
        Keyboard.enableRepeatEvents(false);
        // The preview has no server window or carried stack to return.
    }

    @Override public boolean func_73868_f() { return false; }

    private void rebuild() {
        captureSearchText();
        rebuild(false);
    }

    private void rebuild(boolean keepSearchFields) {
        fields.forEach(field -> {
            if (!keepSearchFields || !isSearchField(field)) field.func_146195_b(false);
        });
        fields.clear();
        actions.clear();
        field_146292_n.clear();
        if (!keepSearchFields) {
            search = null;
            inputSearch = null;
            outputSearch = null;
        }
        ticks = null;
        eut = null;
        voltage = null;
        amperage = null;
        amount = null;
        chance = null;
        outputChance = null;
        conditionFields.clear();
        conditionSliders.clear();
        draggedCondition = null;
        if (mode == Mode.RECIPE) recipeControls();
        else if (mode == Mode.RESEARCH) researchControls();
        else if (mode == Mode.CONFLICTS) conflictControls();
        else if (mode == Mode.VOLTAGES) voltageControls();
        else if (mode == Mode.CONDITIONS) conditionControls();
        else menuControls();
    }

    private void recipeControls() {
        button(6, 5, 18, "‹", this::closeEditor);
        button(26, 5, width - 86, fit(mapName(map), width - 104) + "  ▾", () -> navigate(() -> openMenu(Mode.MACHINES)));
        if (baseConditions.isEmpty()) {
            button(width - 58, 5, 52, "冲突检查", this::checkConflicts).field_146124_l = editable() && !cropBreeder();
        } else {
            button(width - 58, 5, 52, "特殊条件", () -> {
                if (collect()) openMenu(Mode.CONDITIONS);
            });
        }
        button(6, 25, 18, "<", () -> navigate(() -> openIndex(recipeIndex - 1))).field_146124_l = recipeIndex > 0;
        button(26, 25, 18, ">", () -> navigate(() -> openIndex(recipeIndex + 1))).field_146124_l =
            recipeIndex + 1 < recipes.size();
        boolean assembly = map == RecipeMaps.assemblylineVisualRecipes;
        if (assembly) {
            button(width - 110, 25, 51, "研究数据", () -> {
                if (!collect()) return;
                selected = null;
                openMenu(Mode.RESEARCH);
            }).field_146124_l = draft != null;
        } else {
            button(width - 110, 25, 51, customOnly ? "自定义" : "全部配方", () -> navigate(() -> {
                customOnly = !customOnly;
                refreshRecipes(null);
                rebuild();
            })).field_146124_l = map != null && RecipeDraft.supportsMap(map);
        }
        button(width - 57, 25, 51, "＋ 新建", () -> navigate(() -> {
            loadDraft(new RecipeRef(null, null, null));
            message = assembly ? "加工配方和研究数据一起保存" : "将物品或流体放入配方槽";
            rebuild();
        })).field_146124_l = assembly || map != null && RecipeDraft.supportsMap(map)
            && !map.getBackend().getProperties().specialSlotSensitive;
        if (compact) {
            button(46, 25, 38, "筛选", () -> navigate(() -> openMenu(Mode.FILTER)));
        } else {
            int searchWidth = (width - 19) / 2;
            inputSearch = searchField(inputSearch, 7, 44, searchWidth, inputText);
            outputSearch = searchField(outputSearch, 12 + searchWidth, 44, searchWidth, outputText);
        }
        GhostSlot previous = selected;
        buildSlots();
        if (previous != null) {
            selected = slots.stream().filter(slot -> slot.group == previous.group && slot.index == previous.index)
                .findFirst().orElse(null);
        }
        if (draft == null) return;
        if (slotPages > 1) {
            int pageY = numberY - slotTop >= 46 ? slotTop + 21 : slotTop;
            button(width / 2 - 17, pageY, 34, (slotPage + 1) + "/" + slotPages, () -> {
                if (!collect()) return;
                slotPage = (slotPage + 1) % slotPages;
                selected = null;
                rebuild();
            });
        }
        if (!editable()) return;
        int powerWidth = (width - 141) / 2;
        ticks = field(22, numberY, 36, Integer.toString(draft.ticks), 10);
        if (directPower) {
            eut = field(86, numberY, width - 141, Integer.toString(draft.eut), 10);
        } else {
            voltage = field(71, numberY, powerWidth, Integer.toString(powerVoltage), 10);
            amperage = field(84 + powerWidth, numberY, width - 139 - powerWidth,
                Integer.toString(powerAmperage), 10);
        }
        button(width - 51, numberY - 1, 45, assembly ? "一起保存" : "保存", this::save);
        button(6, numberY + 17, 44, "放弃", () -> {
            loadDraft(recipe);
            message = "已重新载入草稿";
            rebuild();
        });
        String restore = recipe.isOriginal() ? "恢复原配方" : confirmDelete ? "确认删除" : "删除";
        GuiButton delete = button(52, numberY + 17, 59, restore, this::restoreOrDelete);
        delete.field_146124_l = recipe.canRestoreOrDelete();
        if (!directPower) button(113, numberY + 17, 29, "选压", () -> {
            if (collect()) openMenu(Mode.VOLTAGES);
        });
        button(width - 54, numberY + 17, 48, directPower ? "V × A" : "EU/t", () -> {
            if (!collect()) return;
            directPower = !directPower;
            rebuild();
        });
        if (selected != null) {
            int count = selected.count();
            if (count >= 0 && canEditSlot(selected) && !cropParent(selected)) {
                amount = field(36, itemY, 45, Integer.toString(count), 10);
                if (!assembly && !cropBreeder() && selected.hasChance()) {
                    if (selected.group.output) {
                        String label = "产出概率 " + chanceText(selected.chance()) + "%";
                        outputChance = button(84, itemY - 1, 92, label, this::editOutputChance);
                    } else {
                        chance = field(112, itemY, 31, chanceText(selected.chance()), 6);
                    }
                }
                if (selected.group == Group.ITEM_IN) {
                    button(148, itemY - 1, 42, count == 0 ? "恢复消耗" : "不消耗", this::toggleConsumption);
                }
            }
        }
    }

    private void editOutputChance() {
        if (!collect()) return;
        outputChance.field_146125_m = false;
        chance = field(112, itemY, 31, chanceText(selected.chance()), 6);
        chance.func_146195_b(true);
    }

    private void toggleConsumption() {
        if (!collect()) return;
        int count = selected.count();
        if (count > 0) {
            positiveInputCounts.put(selected.index, count);
            selected.setCount(0);
        } else {
            selected.setCount(positiveInputCounts.getOrDefault(selected.index, originalInputCount()));
        }
        rebuild();
    }

    private int originalInputCount() {
        ItemStack original = null;
        if (cropBreeder()) {
            int index = selected.index - draft.breeding.parents;
            if (index < draft.breeding.catalysts.size()) original = draft.breeding.catalysts.get(index).get(0);
        } else if (recipe.original != null) {
            original = overrides.originalItemInput(recipe.original, selected.index);
        } else if (recipe.assembly != null && selected.index < recipe.assembly.mInputs.length) {
            original = recipe.assembly.mInputs[selected.index];
        }
        ItemStack current = selected.item();
        if (original != null && original.func_77969_a(current)
            && ItemStack.func_77970_a(original, current)) return Math.max(1, original.field_77994_a);
        return 1;
    }

    private int voltagesPerPage() { return Math.max(1, (bagY - 62) / 18); }

    private void voltageControls() {
        button(6, 5, 18, "‹", this::returnToRecipe);
        int rows = voltagesPerPage();
        int size = Math.min(GTValues.VN.length, Math.min(GTValues.VP.length, GTValues.V.length));
        int columnWidth = (width - 64) / 2;
        long limit = Integer.MAX_VALUE / powerAmperage;
        for (int i = menuPage * rows; i < Math.min(size, (menuPage + 1) * rows); i++) {
            int y = 35 + i % rows * 18;
            long recipeVoltage = GTValues.VP[i];
            long nominalVoltage = GTValues.V[i];
            button(50, y, columnWidth, Long.toString(recipeVoltage), () -> chooseVoltage(recipeVoltage))
                .field_146124_l = recipeVoltage > 0 && recipeVoltage <= limit;
            button(53 + columnWidth, y, columnWidth, Long.toString(nominalVoltage), () -> chooseVoltage(nominalVoltage))
                .field_146124_l = nominalVoltage > 0 && nominalVoltage <= limit;
        }
        button(7, bagY - 24, 44, "上一页", () -> { menuPage--; rebuild(); }).field_146124_l = menuPage > 0;
        button(54, bagY - 24, 44, "下一页", () -> { menuPage++; rebuild(); }).field_146124_l =
            (menuPage + 1) * rows < size;
    }

    private void chooseVoltage(long value) {
        int chosen = Math.toIntExact(value);
        draft.eut = multiplyPower(chosen, powerAmperage);
        powerVoltage = chosen;
        returnToRecipe();
    }

    private int conditionsPerPage() { return Math.max(1, (bagY - 70) / 32); }

    private List<RecipeCondition> visibleConditions() {
        List<RecipeCondition> conditions = new ArrayList<>(baseConditions.keySet());
        int start = menuPage * conditionsPerPage();
        return conditions.subList(start, Math.min(conditions.size(), start + conditionsPerPage()));
    }

    private void conditionControls() {
        button(6, 5, 18, "‹", this::returnToRecipe);
        boolean eye = eyeOfHarmony();
        if (eye) {
            button(width - 105, 5, 52, "恢复条件", this::restoreEyeConditions)
                .field_146124_l = overrides.savedEyeConditions(map, recipe.original);
            button(width - 50, 5, 44, "保存", this::saveEyeConditions);
        } else if (editable()) {
            button(width - 105, 5, 52, "冲突检查", this::checkConflicts);
            button(width - 50, 5, 44, "保存", this::save);
        }
        int y = 29;
        for (RecipeCondition condition : visibleConditions()) {
            int value = conditionValue(condition);
            if (editable() || eye) {
                boolean enabled = value > condition.minimum;
                List<RecipeConditionSlider.Choice> choices = RecipeConditionSlider.choices(map, condition);
                if (enabled) {
                    if (choices.isEmpty()) {
                        conditionFields.put(condition, field(width - 110, y, 53, Integer.toString(value), 10));
                    } else {
                        conditionSliders.put(condition, new RecipeConditionSlider(condition, field_147003_i + 7,
                            field_147009_r + y, width - 64, value, choices, next -> setCondition(condition, next)));
                    }
                }
                button(width - 51, y - 1, 45, enabled ? "停用" : "启用", () -> {
                    if (!collect()) return;
                    int current = conditionValue(condition);
                    int next = current > condition.minimum ? -current
                        : current < 0 ? -current : choices.isEmpty() ? condition.minimum + 1 : choices.get(0).value;
                    setCondition(condition, next);
                    rebuild();
                });
            }
            y += 32;
        }
        button(7, bagY - 38, 44, "上一页", () -> {
            if (collect()) { menuPage--; rebuild(); }
        }).field_146124_l = menuPage > 0;
        button(54, bagY - 38, 44, "下一页", () -> {
            if (collect()) { menuPage++; rebuild(); }
        }).field_146124_l = (menuPage + 1) * conditionsPerPage() < baseConditions.size();
    }

    private int conditionValue(RecipeCondition condition) {
        return draft.conditions.getOrDefault(condition, baseConditions.get(condition));
    }

    private void setCondition(RecipeCondition condition, int value) {
        if (value == baseConditions.get(condition)) draft.conditions.remove(condition);
        else draft.conditions.put(condition, value);
    }

    private boolean collectConditions() {
        Map<RecipeCondition, Integer> values = new EnumMap<>(RecipeCondition.class);
        try {
            conditionFields.forEach((condition, field) -> {
                int value = Integer.parseInt(field.func_146179_b().trim());
                if (value <= condition.minimum) {
                    throw new IllegalArgumentException(condition.label + "必须大于 " + condition.minimum);
                }
                condition.validate(value);
                values.put(condition, value);
            });
        } catch (NumberFormatException invalid) {
            message = "条件等级须为整数";
            return false;
        } catch (IllegalArgumentException invalid) {
            message = invalid.getMessage();
            return false;
        }
        values.forEach(this::setCondition);
        return true;
    }

    private void returnToRecipe() {
        if (!collect()) return;
        mode = Mode.RECIPE;
        rebuild();
    }

    private void checkConflicts() {
        if (!collect()) return;
        try {
            RecipeDraft changed = draft != null && !baseline.equals(draft.toTag()) ? draft : null;
            conflictReports = overrides.checkConflicts(map, recipe == null ? null : recipe.original,
                recipe == null ? null : recipe.assembly, recipe == null ? null : recipe.customId, changed);
            openMenu(Mode.CONFLICTS);
        } catch (RuntimeException invalid) {
            message = "检查失败：" + invalid.getMessage();
        }
    }

    private int conflictsPerPage() { return Math.max(1, (bagY - 61) / 13); }

    private void conflictControls() {
        button(6, 5, 18, "‹", () -> { mode = Mode.RECIPE; rebuild(); });
        int pageSize = conflictsPerPage();
        button(7, bagY - 24, 44, "上一页", () -> { menuPage--; rebuild(); }).field_146124_l = menuPage > 0;
        button(54, bagY - 24, 44, "下一页", () -> { menuPage++; rebuild(); }).field_146124_l =
            (menuPage + 1) * pageSize < conflictReports.size();
    }

    private static String chanceText(int value) {
        return BigDecimal.valueOf(value, 2).stripTrailingZeros().toPlainString();
    }

    private void researchControls() {
        AssemblyResearch research = draft.research;
        button(6, 5, 18, "‹", this::returnFromResearch);
        button(130, 5, 60, "一起保存", this::save);
        slots.clear();
        GhostSlot sampleSlot = new GhostSlot(Group.RESEARCH, 0, 7, 29);
        slots.add(sampleSlot);
        selected = sampleSlot;
        if (sampleSlot.count() >= 0) amount = field(67, 30, 35, Integer.toString(sampleSlot.count()), 4);
        button(112, 29, 78, research.station ? "TecTech 研究站" : "GT 扫描仪", () -> {
            if (!collect()) return;
            research.station = !research.station;
            rebuild();
        }).field_146124_l = !recipe.isOriginal() && recipe.customId == null;
        researchVoltage = field(81, 52, 108, Integer.toString(research.voltage), 10);
        researchTime = field(81, 70, 108, research.station ? Long.toString(research.computation)
            : Integer.toString(research.ticks), 19);
        if (research.station) {
            researchRate = field(81, 88, 108, Long.toString(research.computationRate), 15);
            researchAmperage = field(81, 106, 108, Integer.toString(research.amperage), 5);
        }
    }

    private void returnFromResearch() {
        if (!collect()) return;
        mode = Mode.RECIPE;
        selected = null;
        rebuild();
    }

    private void menuControls() {
        button(6, 5, 18, "‹", this::leaveSearchMenu);
        if (mode == Mode.FILTER) {
            inputSearch = searchField(inputSearch, 47, 29, width - 54, inputText);
            outputSearch = searchField(outputSearch, 47, 50, width - 54, outputText);
            button(width - 73, 71, 66, "查看配方", this::leaveSearchMenu);
            return;
        }
        if (EditorClient.hasInfusions()) {
            button(width - 66, 5, 60, "奥术注魔", () -> EditorClient.openInfusions(this));
        }
        search = searchField(search, 7, 29, width - 14, machineText);
        List<RecipeMap<?>> results = matchingMaps();
        int perPage = Math.max(1, (bagY - 80) / 18);
        int last = Math.max(0, (results.size() - 1) / perPage);
        menuPage = Math.max(0, Math.min(menuPage, last));
        for (int i = menuPage * perPage; i < Math.min(results.size(), (menuPage + 1) * perPage); i++) {
            RecipeMap<?> choice = results.get(i);
            int y = 50 + i % perPage * 18;
            button(7, y, width - 14, fit(mapName(choice), width - 24), () -> switchMap(choice));
        }
        button(7, bagY - 24, 44, "上一页", () -> { menuPage--; rebuild(); }).field_146124_l = menuPage > 0;
        button(54, bagY - 24, 44, "下一页", () -> { menuPage++; rebuild(); }).field_146124_l = menuPage < last;
    }

    private void leaveSearchMenu() {
        if (mode == Mode.FILTER) updateSearch(true);
        if (map == null) showParent();
        else {
            mode = Mode.RECIPE;
            rebuild();
        }
    }

    private void openMenu(Mode next) {
        mode = next;
        menuPage = 0;
        rebuild();
    }

    private void switchMap(RecipeMap<?> choice) {
        map = choice;
        mode = Mode.RECIPE;
        inputQuery = "";
        outputQuery = "";
        inputText = "";
        outputText = "";
        searchBlocked = false;
        if (!RecipeDraft.supportsMap(map) || map == RecipeMaps.assemblylineVisualRecipes) customOnly = false;
        refreshRecipes(null);
        rebuild();
    }

    private void captureSearchText() {
        String input = inputSearch == null ? inputText : inputSearch.func_146179_b();
        String output = outputSearch == null ? outputText : outputSearch.func_146179_b();
        String machine = search == null ? machineText : search.func_146179_b();
        if (!inputText.equals(input) || !outputText.equals(output) || !machineText.equals(machine)) {
            inputText = input;
            outputText = output;
            machineText = machine;
            searchAt = System.nanoTime() + SEARCH_DELAY_NANOS;
        }
    }

    private void updateSearch(boolean immediate) {
        if (pendingNavigation != null || search == null && inputSearch == null) return;
        captureSearchText();
        if (!immediate && System.nanoTime() - searchAt < 0) return;
        if (search != null) {
            String query = machineText.trim();
            if (machineQuery.equals(query)) return;
            machineQuery = query;
            menuPage = 0;
        } else {
            String input = inputText.trim();
            String output = outputText.trim();
            searchBlocked = false;
            if (inputQuery.equals(input) && outputQuery.equals(output)) return;
            if (!collect() || baseline != null && !baseline.equals(snapshot())) {
                searchBlocked = true;
                searchAt = System.nanoTime() + SEARCH_DELAY_NANOS;
                return;
            }
            inputQuery = input;
            outputQuery = output;
            refreshRecipes(null);
        }
        rebuild(true);
    }

    private boolean isSearchField(GuiTextField field) {
        return field == search || field == inputSearch || field == outputSearch;
    }

    private List<RecipeMap<?>> matchingMaps() {
        List<RecipeMap<?>> result = new ArrayList<>();
        for (RecipeMap<?> choice : maps) {
            String names = mapName(choice) + " " + choice.unlocalizedName;
            if (choice == RecipeMaps.assemblylineVisualRecipes) {
                names += " 装配线加工 Assembly Line";
                for (String shared : new String[] { AssemblyLineOverrides.MATRIX_MAP, AssemblyLineProjection.MEGA_MAP,
                    AssemblyLineProjection.DEEP_SEIKO_MAP }) {
                    if (RecipeMap.ALL_RECIPE_MAPS.containsKey(shared)) {
                        names += " " + StatCollector.func_74838_a(shared) + " " + shared;
                    }
                }
            }
            if (matches(names, machineQuery)) result.add(choice);
        }
        return result;
    }

    private void refreshRecipes(RecipeRef keep) {
        recipes.clear();
        for (UUID id : overrides.customIds(map)) addIfMatching(new RecipeRef(null, null, id));
        if (map == RecipeMaps.assemblylineVisualRecipes) {
            for (RecipeAssemblyLine original : RecipeAssemblyLine.sAssemblylineRecipes) {
                if (AssemblyLineOverrides.supported(original) && !overrides.isCustom(original)) {
                    addIfMatching(new RecipeRef(null, original, null));
                }
            }
        } else if (cropBreeder()) {
            CropBreedingOverrides.previews(map.getAllRecipes()).forEach((mutation, preview) ->
                addIfMatching(new RecipeRef(preview, null, null, mutation)));
        } else {
            if (!customOnly) for (GTRecipe original : map.getAllRecipes()) {
                if (visibleRecipe(map, original) && !overrides.isCustom(original)) {
                    addIfMatching(new RecipeRef(original, null, null));
                }
            }
        }
        recipeIndex = 0;
        for (int i = 0; keep != null && i < recipes.size(); i++) {
            RecipeRef ref = recipes.get(i);
            if (keep.sameRecipe(ref)) {
                recipeIndex = i;
                break;
            }
        }
        loadDraft(recipes.isEmpty() ? null : recipes.get(recipeIndex));
    }

    private static boolean visibleRecipe(RecipeMap<?> map, GTRecipe recipe) {
        if (map.unlocalizedName.startsWith("cropsnh.recipes.")) return true;
        return RecipeDraft.supported(map, recipe) || recipe.mEnabled && !recipe.mHidden
            && map.getFrontend().getNEIProperties().registerNEI;
    }

    private boolean cropBreeder() { return map != null && CropBreedingOverrides.MAP.equals(map.unlocalizedName); }

    private boolean eyeOfHarmony() {
        return recipe != null && EyeOfHarmonyConditions.supports(map, recipe.original);
    }

    private boolean editable() { return draft != null && recipe != null && recipe.editable(); }

    private boolean cropParent(GhostSlot slot) {
        return slot != null && draft != null && draft.breeding != null && slot.group == Group.ITEM_IN
            && slot.index < draft.breeding.parents;
    }

    private boolean canEditSlot(GhostSlot slot) {
        return editable() && (!cropBreeder() || slot.group == Group.ITEM_IN);
    }

    private NBTTagCompound snapshot() {
        if (eyeOfHarmony()) return RecipeCondition.toTag(draft.conditions);
        return cropBreeder() ? CropBreedingOverrides.changes(recipe.mutation, draft) : draft.toTag();
    }

    private void addIfMatching(RecipeRef ref) {
        if (ref.labelMatches(inputQuery, outputQuery)) recipes.add(ref);
    }

    private void loadDraft(RecipeRef ref) {
        recipe = ref;
        draft = null;
        if (ref != null) {
            try {
                draft = ref.read();
            } catch (IllegalArgumentException invalid) {
                message = invalid.getMessage();
                draft = ref.mutation == null ? null : CropBreedingOverrides.draft(ref.original, ref.mutation);
            }
            if (draft != null && map == RecipeMaps.assemblylineVisualRecipes && draft.research == null) {
                draft.research = new AssemblyResearch();
            }
        }
        if (draft == null || ref.assembly != null || cropBreeder()) baseConditions = new EnumMap<>(RecipeCondition.class);
        else if (eyeOfHarmony()) baseConditions = EyeOfHarmonyConditions.defaults(ref.original);
        else baseConditions = overrides.conditions(map, ref.original);
        positiveInputCounts.clear();
        baseline = draft != null && (editable() || eyeOfHarmony()) ? snapshot() : null;
        if (draft != null) splitPower();
        selected = null;
        slotPage = 0;
        confirmDelete = false;
    }

    private void openIndex(int index) {
        if (index < 0 || index >= recipes.size()) return;
        recipeIndex = index;
        loadDraft(recipes.get(index));
        rebuild();
    }

    private void navigate(Runnable next) {
        if (!collect() || baseline != null && !baseline.equals(snapshot())) {
            pendingNavigation = next;
            layoutNavigationPrompt();
            return;
        }
        next.run();
    }

    private void layoutNavigationPrompt() {
        int x = field_147003_i + width / 2;
        int y = field_147009_r + (slotTop + numberY) / 2;
        discardNavigation = new GuiButton(0, x - 76, y, 74, 17, "放弃并继续");
        cancelNavigation = new GuiButton(1, x + 2, y, 74, 17, "继续编辑");
    }

    private void finishNavigation(boolean discard) {
        Runnable next = pendingNavigation;
        pendingNavigation = null;
        if (discard) {
            loadDraft(recipe);
            message = "已放弃未保存的修改";
            next.run();
        }
    }

    private void closeEditor() { navigate(this::showParent); }
    private void showParent() { field_146297_k.func_147108_a(parent); }

    private boolean collect() {
        if (mode == Mode.RESEARCH) return collectResearch();
        if (mode == Mode.CONDITIONS) return collectConditions();
        if (!editable() || mode != Mode.RECIPE || ticks == null) return true;
        try {
            int newTicks = Integer.parseInt(ticks.func_146179_b().trim());
            int v = voltage == null ? 0 : Integer.parseInt(voltage.func_146179_b().trim());
            int a = amperage == null ? 0 : Integer.parseInt(amperage.func_146179_b().trim());
            int newEut = eut != null ? Integer.parseInt(eut.func_146179_b().trim())
                : v == powerVoltage && a == powerAmperage ? draft.eut : multiplyPower(v, a);
            int quantity = amount == null ? 0 : Integer.parseInt(amount.func_146179_b().trim());
            int probability = chance == null ? RecipeDraft.CERTAIN
                : new BigDecimal(chance.func_146179_b().trim()).movePointRight(2).intValueExact();
            if (amount != null && quantity < (selected.group == Group.ITEM_IN ? 0 : 1)
                || probability < 0 || probability > RecipeDraft.CERTAIN) throw new NumberFormatException();
            if (amount != null) {
                int previous = selected.count();
                if (selected.group == Group.ITEM_IN && previous > 0 && quantity == 0) {
                    positiveInputCounts.put(selected.index, previous);
                }
                selected.setCount(quantity);
            }
            if (chance != null) selected.setChance(probability);
            boolean changedPower = draft.eut != newEut;
            draft.ticks = newTicks;
            draft.eut = newEut;
            if (eut == null) {
                powerVoltage = v;
                powerAmperage = a;
            } else if (changedPower) splitPower();
            return true;
        } catch (IllegalArgumentException | ArithmeticException invalid) {
            message = "数量、耗时和功率须有效，概率为 0～100%";
            return false;
        }
    }

    static int multiplyPower(int voltage, int amps) {
        if (voltage < 1 || amps < 1) throw new IllegalArgumentException();
        return Math.multiplyExact(voltage, amps);
    }

    private void splitPower() {
        int amps = Math.max(1, map.getAmperage());
        powerAmperage = draft.eut % amps == 0 ? amps : 1;
        powerVoltage = draft.eut / powerAmperage;
    }

    private boolean collectResearch() {
        AssemblyResearch research = draft.research;
        try {
            int voltage = Integer.parseInt(researchVoltage.func_146179_b().trim());
            int quantity = amount == null ? 1 : Integer.parseInt(amount.func_146179_b().trim());
            if (quantity < 1) throw new NumberFormatException();
            if (research.station) {
                long computation = Long.parseLong(researchTime.func_146179_b().trim());
                long rate = Long.parseLong(researchRate.func_146179_b().trim());
                int amperage = Integer.parseInt(researchAmperage.func_146179_b().trim());
                research.computation = computation;
                research.computationRate = rate;
                research.amperage = amperage;
            } else {
                research.ticks = Integer.parseInt(researchTime.func_146179_b().trim());
            }
            research.voltage = voltage;
            if (amount != null) selected.setCount(quantity);
            return true;
        } catch (NumberFormatException invalid) {
            message = "请输入有效的研究数量和参数";
            return false;
        }
    }

    private void save() {
        if (!collect() || !editable()) return;
        if (!EditorClient.canEditRecipes()) { message = "请在单人世界保存"; return; }
        try {
            if (recipe.isOriginal()) {
                recipe.saveOverride(draft);
                baseline = snapshot();
            } else {
                UUID id = overrides.saveCustom(map, recipe.customId, draft);
                captureSearchText();
                if (inputQuery.equals(inputText.trim()) && outputQuery.equals(outputText.trim())) {
                    inputText = "";
                    outputText = "";
                }
                inputSearch = null;
                outputSearch = null;
                inputQuery = "";
                outputQuery = "";
                refreshRecipes(new RecipeRef(null, null, id));
            }
            mode = Mode.RECIPE;
            message = "已保存。重启或重载配方后实装";
            rebuild();
        } catch (IOException | RuntimeException failure) {
            message = "保存失败：" + failure.getMessage();
        }
    }

    private void saveEyeConditions() {
        if (collect()) writeEyeConditions(draft.conditions);
    }

    private void restoreEyeConditions() { writeEyeConditions(java.util.Collections.emptyMap()); }

    private void writeEyeConditions(Map<RecipeCondition, Integer> conditions) {
        if (!EditorClient.canEditRecipes()) { message = "请在单人世界保存"; return; }
        try {
            overrides.saveEyeConditions(map, recipe.original, conditions);
            mode = Mode.RECIPE;
            loadDraft(recipe);
            message = "已保存。重启或重载配方后实装";
            rebuild();
        } catch (IOException | RuntimeException failure) {
            message = "保存失败：" + failure.getMessage();
        }
    }

    private void restoreOrDelete() {
        if (!EditorClient.canEditRecipes()) { message = "请在单人世界修改"; return; }
        if (!recipe.isOriginal() && !confirmDelete) {
            confirmDelete = true;
            message = "再次点击确认删除这条自定义配方";
            rebuild();
            return;
        }
        try {
            if (recipe.isOriginal()) {
                recipe.saveOverride(null);
                loadDraft(recipe);
                message = "已保存恢复。重启或重载配方后实装";
            } else {
                overrides.saveCustom(map, recipe.customId, null);
                refreshRecipes(null);
                message = "已保存删除。重启或重载配方后实装";
            }
            rebuild();
        } catch (IOException | RuntimeException failure) {
            message = "操作失败：" + failure.getMessage();
        }
    }

    private void buildSlots() {
        slots.clear();
        assemblyLayout = false;
        if (draft == null) return;
        BasicUIProperties ui = map.getFrontend().getUIProperties();
        int[] counts = {Math.max(ui.maxItemInputs, draft.itemInputs.size()),
            Math.max(ui.maxItemOutputs, draft.itemOutputs.size()), Math.max(ui.maxFluidInputs, draft.fluidInputs.size()),
            Math.max(ui.maxFluidOutputs, draft.fluidOutputs.size())};
        if (map == RecipeMaps.assemblylineVisualRecipes && numberY - slotTop >= 76
            && draft.itemInputs.size() <= 16 && draft.itemOutputs.size() <= 1
            && draft.fluidInputs.size() <= 4 && draft.fluidOutputs.isEmpty()) {
            assemblyLayout = true;
            nativeLayout = false;
            slotPages = 1;
            int left = (width - 154) / 2;
            int top = assemblySlotTop();
            for (int i = 0; i < 16; i++) {
                slots.add(new GhostSlot(Group.ITEM_IN, i, left + i % 4 * 18, top + i / 4 * 18));
            }
            for (int i = 0; i < 4; i++) {
                slots.add(new GhostSlot(Group.FLUID_IN, i, left + 76, top + i * 18));
            }
            slots.add(new GhostSlot(Group.ITEM_OUT, 0, left + 136, top + 27));
            return;
        }
        if (draft.breeding != null) counts[0] = CropBreedingOverrides.inputSlots(draft);
        List<GhostSlot> nativeSlots = new ArrayList<>();
        if (numberY - slotTop >= 78) {
            addNative(nativeSlots, Group.ITEM_IN, map.getFrontend().getItemInputPositions(counts[0]), counts[0]);
            addNative(nativeSlots, Group.ITEM_OUT, map.getFrontend().getItemOutputPositions(counts[1]), counts[1]);
            addNative(nativeSlots, Group.FLUID_IN, map.getFrontend().getFluidInputPositions(counts[2]), counts[2]);
            addNative(nativeSlots, Group.FLUID_OUT, map.getFrontend().getFluidOutputPositions(counts[3]), counts[3]);
        }
        nativeLayout = nativeSlots.size() == counts[0] + counts[1] + counts[2] + counts[3] && nativeSlotsFit(nativeSlots);
        if (nativeLayout) {
            slotPages = 1;
            slots.addAll(nativeSlots);
            return;
        }
        int columns = Math.max(1, (width - 48) / 36);
        int rows = Math.max(1, (numberY - slotTop - 1) / 18);
        int pageSize = rows * columns;
        slotPages = Math.max(1, (Math.max(counts[0] + counts[2], counts[1] + counts[3]) + pageSize - 1) / pageSize);
        slotPage = Math.min(slotPage, slotPages - 1);
        for (Group group : Group.values()) {
            if (group == Group.RESEARCH) continue;
            int offset = group.fluid ? counts[group.output ? 1 : 0] : 0;
            for (int i = 0; i < counts[group.ordinal()]; i++) {
                int cell = offset + i - slotPage * pageSize;
                if (cell < 0 || cell >= pageSize) continue;
                slots.add(new GhostSlot(group, i, (group.output ? width - 8 - columns * 18 : 8) + cell % columns * 18,
                    slotTop + cell / columns * 18));
            }
        }
    }

    private int assemblySlotTop() {
        return slotTop + (numberY - slotTop - 76) / 2;
    }

    private void addNative(List<GhostSlot> result, Group group, List<Pos2d> positions, int count) {
        for (int i = 0; i < Math.min(positions.size(), count); i++) {
            Pos2d pos = positions.get(i);
            result.add(new GhostSlot(group, i, pos.x + (width - 176) / 2, pos.y + slotTop - 3));
        }
    }

    private boolean nativeSlotsFit(List<GhostSlot> candidates) {
        for (int i = 0; i < candidates.size(); i++) {
            GhostSlot a = candidates.get(i);
            if (a.x < 5 || a.x + 18 > width - 5 || a.y < slotTop || a.y + 18 > numberY - 2) return false;
            for (int j = 0; j < i; j++) {
                GhostSlot b = candidates.get(j);
                if (Math.abs(a.x - b.x) < 17 && Math.abs(a.y - b.y) < 17) return false;
            }
        }
        return true;
    }

    private GuiButton button(int x, int y, int w, String text, Runnable action) {
        GuiButton button = new GuiButton(actions.size(), field_147003_i + x, field_147009_r + y, w, 17, text) {
            private final Button texture = new Button(text) {
                @Override public boolean onButtonPress(boolean rightClick) { return false; }
            };

            @Override public void func_146112_a(Minecraft mc, int mouseX, int mouseY) {
                if (!field_146125_m) return;
                texture.x = field_146128_h;
                texture.y = field_146129_i;
                texture.w = field_146120_f;
                texture.h = field_146121_g;
                texture.state = field_146124_l ? 0 : 2;
                texture.draw(mouseX, mouseY);
            }
        };
        actions.add(action);
        field_146292_n.add(button);
        return button;
    }

    private GuiTextField field(int x, int y, int w, String text, int length) {
        GuiTextField field = new GuiTextField(field_146289_q, field_147003_i + x, field_147009_r + y, w, 15);
        field.func_146203_f(length);
        field.func_146180_a(text);
        fields.add(field);
        return field;
    }

    private GuiTextField searchField(GuiTextField existing, int x, int y, int w, String text) {
        if (existing == null) return field(x, y, w, text, 96);
        fields.add(existing);
        return existing;
    }

    @Override protected void func_146284_a(GuiButton button) {
        if (button.field_146124_l && button.field_146127_k < actions.size()) actions.get(button.field_146127_k).run();
    }

    @Override protected void func_146976_a(float tick, int mouseX, int mouseY) {
        int x = field_147003_i;
        int y = field_147009_r;
        GL11.glColor4f(1, 1, 1, 1);
        RECIPE_FRAME.draw(x - 4, y - 4, width + 8, field_147000_g + 8);
        if (mode == Mode.RECIPE) {
            if (!compact) text((recipes.isEmpty() ? 0 : recipeIndex + 1) + "/" + recipes.size(), 48, 29);
            for (GhostSlot slot : slots) drawRecipeSlot(slot, tick);
            if (draft == null) text("没有匹配配方", 65, slotTop + 25);
            else {
                drawProgress(tick);
                text("刻", 8, numberY + 4);
                if (editable()) {
                    if (directPower) text("EU/t", 61, numberY + 4);
                    else {
                        text("V", 61, numberY + 4);
                        text("A", 74 + (width - 141) / 2, numberY + 4);
                    }
                    if (amount != null) text(selected.group.fluid ? "mB" : "数量", 7, itemY + 4);
                    if (chance != null) {
                        text("概率", 84, itemY + 4);
                        text("%", 143, itemY + 4);
                    } else if (cropParent(selected)) text("亲本种子 · 从 NEI 或背包换入", 7, itemY + 4);
                    else if (cropBreeder() && selected == null) text("选择亲本或催化剂槽", 7, itemY + 4);
                    if (width >= 265) text(draft.eut + " EU/t", 149, numberY + 21);
                } else {
                    text(draft.ticks + "    " + draft.eut + " EU/t", 26, numberY + 4);
                    text(eyeOfHarmony() ? "在「特殊条件」中修改场发生器等级" : "此机器的配方由模组专用逻辑处理",
                        7, numberY + 23);
                }
            }
        } else if (mode == Mode.CONFLICTS) {
            text("配方池冲突检查", 30, 9);
            text(conflictReports.isEmpty() ? "未发现输入重合" : conflictReports.size()
                + (conflictReports.size() == RecipeConflictCheck.LIMIT ? "+" : "") + " 条可能重合", 7, 26);
            int pageSize = conflictsPerPage();
            for (int i = menuPage * pageSize; i < Math.min(conflictReports.size(), (menuPage + 1) * pageSize); i++) {
                text(fit(conflictReports.get(i), width - 14), 7, 38 + i % pageSize * 13);
            }
        } else if (mode == Mode.VOLTAGES) {
            text("GT 电压等级", 30, 9);
            text("等级", 7, 23);
            text("配方电压（V）", 53, 23);
            text("额定电压（V）", 56 + (width - 64) / 2, 23);
            int rows = voltagesPerPage();
            int size = Math.min(GTValues.VN.length, Math.min(GTValues.VP.length, GTValues.V.length));
            for (int i = menuPage * rows; i < Math.min(size, (menuPage + 1) * rows); i++) {
                text(GTValues.VN[i], 7, 39 + i % rows * 18);
            }
        } else if (mode == Mode.CONDITIONS) {
            text("特殊条件", 30, 9);
            int yRow = 29;
            for (RecipeCondition condition : visibleConditions()) {
                RecipeConditionSlider slider = conditionSliders.get(condition);
                if (slider == null) text(condition.label, 7, yRow + 4);
                else slider.func_146112_a(field_146297_k, mouseX, mouseY);
                text(fit(condition.description(conditionValue(condition)), width - 14), 7, yRow + 19);
                yRow += 32;
            }
        } else if (mode == Mode.RESEARCH) {
            AssemblyResearch research = draft.research;
            text("装配线研究数据", 30, 9);
            text("样品 ×", 30, 34);
            text("研究 EU/t", 7, 56);
            text(research.station ? "总算力" : "耗时（刻）", 7, 74);
            if (research.station) {
                text("算力/秒", 7, 92);
                text("电流（A）", 7, 110);
            }
            drawRecipeSlot(slots.get(0), tick);
        } else {
            text(mode == Mode.MACHINES ? "选择机器" : "查找机器配方", 30, 9);
            if (mode == Mode.FILTER) {
                text("原料", 7, 33);
                text("产物", 7, 54);
                text("匹配 " + recipes.size() + " 条配方", 7, 75);
            }
        }
        fields.forEach(GuiTextField::func_146194_f);
        if (mode == Mode.RECIPE && !compact) {
            drawSearchHint(inputSearch, "原料名称", 11);
            drawSearchHint(outputSearch, "产物名称", 16 + (width - 19) / 2);
        }
        if (mode == Mode.RECIPE || mode == Mode.RESEARCH || mode == Mode.CONDITIONS) {
            String status = mode == Mode.RECIPE && searchBlocked ? "草稿待保存，筛选暂缓" : message;
            text(fit(status, width - 12), 6, statusY());
        }
        if (!compact) text("背包 · 拖入配方槽", bagLeft, bagY - 9);
        GL11.glColor4f(1, 1, 1, 1);
        NEI_BACKPACK.draw(x + bagLeft, y + bagY);
    }

    @Override public void func_73863_a(int mouseX, int mouseY, float tick) {
        super.func_73863_a(mouseX, mouseY, tick);
        if (pendingNavigation != null) {
            int x = field_147003_i + width / 2;
            int y = field_147009_r + (slotTop + numberY) / 2;
            func_73734_a(field_147003_i, field_147009_r, field_147003_i + width,
                field_147009_r + field_147000_g, 0x80000000);
            GL11.glColor4f(1, 1, 1, 1);
            RECIPE_FRAME.draw(x - 86, y - 23, 172, 48);
            text("放弃未保存的配方修改？", width / 2 - 76, (slotTop + numberY) / 2 - 15);
            discardNavigation.func_146112_a(field_146297_k, mouseX, mouseY);
            cancelNavigation.func_146112_a(field_146297_k, mouseX, mouseY);
            return;
        }
        if (mode == Mode.CONFLICTS) {
            int row = mouseY - field_147009_r - 38;
            int index = menuPage * conflictsPerPage() + row / 13;
            if (row >= 0 && row / 13 < conflictsPerPage() && index < conflictReports.size()
                && mouseX >= field_147003_i + 7 && mouseX <= field_147003_i + width - 7) {
                func_146279_a(conflictReports.get(index), mouseX, mouseY);
            }
            return;
        }
        if (dragging) {
            drawItem(dragSource.func_77946_l(), mouseX - 8, mouseY - 8);
            return;
        }
        if ((mode == Mode.RECIPE || mode == Mode.RESEARCH) && mouseX >= field_147003_i + 6 && mouseX < field_147003_i + width - 6
            && mouseY >= field_147009_r + statusY() && mouseY < field_147009_r + statusY() + 9
            && field_146289_q.func_78256_a(message) > width - 12) {
            func_146279_a(message, mouseX, mouseY);
            return;
        }
        GhostSlot slot = slotAt(mouseX, mouseY);
        if (slot != null) {
            ItemStack stack = slot.icon();
            String group = cropParent(slot) ? "亲本种子" : cropBreeder() && slot.group == Group.ITEM_IN ? "杂交催化剂"
                : slot.group == Group.RESEARCH ? "研究样品"
                : (slot.group.output ? "输出" : "输入") + (slot.group.fluid ? "流体" : "物品");
            if (stack != null) {
                List<String> tip = new ArrayList<>();
                tip.add(stack.func_82833_r());
                tip.add(group + " · " + slot.count() + (slot.group.fluid ? " mB" : " 个"));
                if (slot.hasChance()) {
                    int probability = slot.chance();
                    if (slot.count() == 0) tip.add("不消耗");
                    else if (probability != RecipeDraft.CERTAIN) {
                        tip.add((slot.group.output ? "产出 " : "消耗 ") + chanceText(probability) + "%");
                    }
                }
                if (canEditSlot(slot)) tip.add(cropParent(slot) ? "从 NEI 或背包换入种子" : "点击选择 · 右键清空");
                if (cropBreeder() && slot.group == Group.ITEM_IN && !cropParent(slot)) {
                    CropBreedingOverrides.addCatalystTooltip(draft, slot.index, tip);
                    if (slot.count() > 0) tip.add("按数量扣除。此催化剂没有扣除概率");
                }
                if (cropBreeder() && slot.group == Group.ITEM_OUT) {
                    tip.add("种子产出概率由培育机等级决定");
                }
                func_146283_a(tip, mouseX, mouseY);
            } else func_146279_a(group + (!canEditSlot(slot) ? "" : " · 从 NEI 或背包拖入"),
                mouseX, mouseY);
        }
    }

    private void drawSlot(int x, int y) {
        GL11.glColor4f(1, 1, 1, 1);
        NEI_SLOT.draw(field_147003_i + x, field_147009_r + y);
    }

    private void drawRecipeSlot(GhostSlot slot, float tick) {
        drawSlot(slot.x, slot.y);
        int x = field_147003_i + slot.x + 1;
        int y = field_147009_r + slot.y + 1;
        BasicUIProperties ui = map.getFrontend().getUIProperties();
        IDrawable overlay = ui.getOverlayForSlot(slot.index, slot.group.fluid, slot.group.output, false);
        if (overlay != null) overlay.draw(x, y, 16, 16, tick);
        if (slot == selected) func_73734_a(x, y, x + 16, y + 16, 0x65a0ddff);
        ItemStack stack = slot.icon();
        if (stack != null) {
            drawItem(stack, x, y);
            if (slot.hasChance()) {
                int probability = slot.chance();
                Badge badge = !slot.group.output && slot.count() == 0 ? Badge.notConsumed()
                    : probability == RecipeDraft.CERTAIN ? null
                    : slot.group.output ? Badge.outputChance(probability / 10000f) : Badge.consumeChance(probability / 10000f);
                if (badge != null) badge.draw(new Rectangle4i(x, y, 16, 16));
            }
        }
    }

    private void drawProgress(float tick) {
        if (slotPages > 1) return;
        BasicUIProperties ui = map.getFrontend().getUIProperties();
        if (!ui.useProgressBar || ui.progressBarTexture == null) return;
        int x = nativeLayout ? ui.progressBarPos.x + (width - 176) / 2 : (width - 25) / 2;
        int y = nativeLayout ? slotTop - 3 + ui.progressBarPos.y : slotTop + 17;
        int width = nativeLayout ? ui.progressBarSize.width : 25;
        int height = nativeLayout ? ui.progressBarSize.height : 16;
        if (assemblyLayout) {
            x = (this.width - 154) / 2 + 101;
            y = assemblySlotTop() + 28;
        }
        if (x < 6 || x + width > this.width - 6 || y < slotTop || y + height > numberY) return;
        for (GhostSlot slot : slots) {
            if (x < slot.x + 18 && slot.x < x + width && y < slot.y + 18 && slot.y < y + height) return;
        }
        UITexture texture = ui.progressBarTexture.get().getSubArea(0, 0.5f, 1, 1);
        texture.draw(field_147003_i + x, field_147009_r + y, width, height, tick);
    }

    private void drawItem(ItemStack stack, int x, int y) {
        GuiContainerManager.drawItem(x, y, stack);
    }

    private void text(String value, int x, int y) {
        field_146289_q.func_78276_b(value, field_147003_i + x, field_147009_r + y, 0x303030);
    }

    private void drawSearchHint(GuiTextField field, String value, int x) {
        if (!field.func_146206_l() && field.func_146179_b().isEmpty()) {
            field_146289_q.func_78276_b(value, field_147003_i + x, field_147009_r + 48, 0xaaaaaa);
        }
    }

    @Override protected void func_73864_a(int x, int y, int button) {
        if (pendingNavigation != null) {
            if (button != 0) return;
            boolean discard = discardNavigation.func_146116_c(field_146297_k, x, y);
            if (discard || cancelNavigation.func_146116_c(field_146297_k, x, y)) {
                finishNavigation(discard);
            }
            return;
        }
        fields.forEach(field -> field.func_146192_a(x, y, button));
        if (button == 0) {
            clearDrag();
            for (RecipeConditionSlider slider : conditionSliders.values()) {
                if (slider.func_146116_c(field_146297_k, x, y)) {
                    draggedCondition = slider;
                    return;
                }
            }
            for (Object entry : field_146292_n) {
                GuiButton control = (GuiButton) entry;
                if (control.func_146116_c(field_146297_k, x, y)) {
                    control.func_146113_a(field_146297_k.func_147118_V());
                    func_146284_a(control);
                    return;
                }
            }
        }
        boolean editing = (mode == Mode.RECIPE || mode == Mode.RESEARCH) && editable();
        if (button == 0 && editing && NEIClientConfig.isEnabled()) {
            if (NEIClientUtils.altKey() && ItemPanels.itemPanel.isVisible()) {
                ItemPanelSlot group = ItemPanels.itemPanel.getSlotMouseOver(x, y);
                if (group != null && group.groupIndex >= 0 && ItemPanels.itemPanel.handleClick(x, y, button)) return;
            }
            ItemStack stack = ItemPanels.itemPanel.isVisible()
                ? ItemPanels.itemPanel.getStackMouseOverWithQuantity(x, y) : null;
            if (stack == null && ItemPanels.bookmarkPanel.isVisible()) {
                stack = ItemPanels.bookmarkPanel.getStackMouseOverWithQuantity(x, y);
            }
            if (stack != null) {
                startDrag(stack, x, y);
                return;
            }
        }
        GhostSlot slot = slotAt(x, y);
        if (slot != null) {
            if (!canEditSlot(slot)) return;
            if (!collect()) return;
            if (button == 1) {
                if (cropParent(slot)) return;
                slot.clear();
                if (slot.group == Group.ITEM_IN) positiveInputCounts.remove(slot.index);
                selected = null;
                rebuild();
            } else if (button == 0) {
                selected = slot;
                rebuild();
            }
            return;
        }
        int bagIndex = bagAt(x, y);
        if (button == 0 && bagIndex >= 0 && editing) {
            ItemStack stack = bagItem(bagIndex);
            if (stack != null) startDrag(stack, x, y);
            return;
        }
        // Delegate clicks outside editor controls to the original NEI/container hooks.
        super.func_73864_a(x, y, button);
    }

    @Override protected void func_146286_b(int x, int y, int button) {
        if (pendingNavigation != null) return;
        if (button == 0 && draggedCondition != null) {
            draggedCondition.func_146118_a(x, y);
            draggedCondition = null;
            return;
        }
        if (dragSource != null && button == 0) {
            ItemStack stack = dragSource;
            GhostSlot slot = dragging ? slotAt(x, y) : null;
            clearDrag();
            if (slot != null) put(slot, stack);
            return;
        }
        super.func_146286_b(x, y, button);
    }

    @Override protected void func_146273_a(int x, int y, int button, long elapsed) {
        if (pendingNavigation != null) return;
        if (button == 0 && draggedCondition != null) {
            draggedCondition.mouseDragged(x, y);
        } else if (button == 0 && dragSource != null) {
            if (Math.max(Math.abs(x - dragX), Math.abs(y - dragY)) >= 4) dragging = true;
        } else {
            super.func_146273_a(x, y, button, elapsed);
        }
    }

    private void startDrag(ItemStack stack, int x, int y) {
        dragSource = stack.func_77946_l();
        dragX = x;
        dragY = y;
    }

    private void clearDrag() {
        dragSource = null;
        dragging = false;
    }

    private void put(GhostSlot slot, ItemStack stack) {
        if (!canEditSlot(slot) || !collect()) return;
        if (slot.group.fluid) {
            FluidStack fluid = StackInfo.getFluid(stack);
            if (fluid == null) {
                message = "请选择流体图标或有内容的流体容器";
                return;
            }
            slot.putFluid(fluid);
        } else {
            if (StackInfo.isFluidDisplayItem(stack)) {
                message = "流体图标请放到流体槽";
                return;
            }
            if (cropParent(slot)) {
                stack = CropBreedingOverrides.parentSeed(stack);
                if (stack == null) { message = "亲本槽需要可识别的 CropsNH 种子"; return; }
            }
            slot.putItem(stack);
            if (slot.group == Group.ITEM_IN) positiveInputCounts.remove(slot.index);
        }
        message = "已放入草稿。右键清空槽位";
        rebuild();
    }

    @Override protected void func_146984_a(Slot slot, int id, int button, int mode) {}

    @Override protected void func_73869_a(char character, int key) {
        if (pendingNavigation != null) {
            if (key == Keyboard.KEY_ESCAPE) finishNavigation(false);
            return;
        }
        if (key == Keyboard.KEY_ESCAPE) {
            if (dragSource != null) clearDrag();
            else if (mode == Mode.RESEARCH) returnFromResearch();
            else if (mode == Mode.CONDITIONS) returnToRecipe();
            else if (mode != Mode.RECIPE && map != null) leaveSearchMenu();
            else closeEditor();
            return;
        }
        for (GuiTextField field : fields) {
            if (!field.func_146206_l()) continue;
            if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
                if (isSearchField(field)) updateSearch(true);
                else if (collect()) {
                    if (field == chance && outputChance != null) rebuild();
                    else field.func_146195_b(false);
                }
            } else {
                field.func_146201_a(character, key);
            }
            return;
        }
        // Retain NEI bindings over its panels and prevent vanilla container hotbar actions.
        if (key != field_146297_k.field_71474_y.field_151445_Q.func_151463_i()) super.func_73869_a(character, key);
    }

    @Override public void func_73876_c() {
        super.func_73876_c();
        refreshBackpack();
        fields.forEach(GuiTextField::func_146178_a);
        updateSearch(false);
    }

    private void refreshBackpack() {
        for (int i = 0; i < 36; i++) backpack.refresh(i, bagItem(i));
    }

    @Override public void mouseScrolled(int scroll) {
        if (pendingNavigation != null) return;
        int x = Mouse.getEventX() * field_146294_l / field_146297_k.field_71443_c;
        int y = field_146295_m - Mouse.getEventY() * field_146295_m / field_146297_k.field_71440_d - 1;
        for (RecipeConditionSlider slider : conditionSliders.values()) {
            if (slider.mouseScrolled(x, y, scroll)) return;
        }
        GhostSlot slot = slotAt(x, y);
        if (slot == null || !canEditSlot(slot) || cropParent(slot) || slot.count() < 0 || scroll == 0 || !collect()) return;
        long value = (long) slot.count() + Integer.signum(scroll) * (func_146272_n() ? 64 : 1);
        slot.setCount((int) Math.max(slot.group == Group.ITEM_IN ? 0 : 1, Math.min(Integer.MAX_VALUE, value)));
        selected = slot;
        rebuild();
    }

    private GhostSlot slotAt(int x, int y) {
        if (mode != Mode.RECIPE && mode != Mode.RESEARCH) return null;
        for (GhostSlot slot : slots) if (slot.under(x - field_147003_i, y - field_147009_r)) return slot;
        return null;
    }

    private static int bagX(int left, int index) { return left + index % 9 * 18; }
    private static int bagOffsetY(int index) { return index < 9 ? 58 : (index / 9 - 1) * 18; }
    private int statusY() { return bagY - (compact ? 10 : 19); }

    private int bagAt(int x, int y) {
        x -= field_147003_i;
        y -= field_147009_r;
        for (int i = 0; i < 36; i++) {
            int row = bagY + bagOffsetY(i);
            if (x >= bagX(bagLeft, i) && x < bagX(bagLeft, i) + 18 && y >= row && y < row + 18) return i;
        }
        return -1;
    }

    private ItemStack bagItem(int index) {
        return field_146297_k.field_71439_g == null ? null
            : field_146297_k.field_71439_g.field_71071_by.func_70301_a(index);
    }

    private String fit(String value, int width) {
        return field_146289_q.func_78256_a(value) <= width ? value : field_146289_q.func_78269_a(value, width - 8) + "…";
    }

    private static String mapName(RecipeMap<?> map) {
        return map == RecipeMaps.assemblylineVisualRecipes ? "普通装配线" : StatCollector.func_74838_a(map.unlocalizedName);
    }
    private static String fluidName(Fluid fluid) { return fluid.getLocalizedName(new FluidStack(fluid, 1)); }
    private static boolean matches(String text, String query) {
        return text.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
    }

    private final class RecipeRef {
        final GTRecipe original;
        final RecipeAssemblyLine assembly;
        final UUID customId;
        final ICropMutation mutation;

        RecipeRef(GTRecipe original, RecipeAssemblyLine assembly, UUID customId) {
            this(original, assembly, customId, null);
        }

        RecipeRef(GTRecipe original, RecipeAssemblyLine assembly, UUID customId, ICropMutation mutation) {
            this.original = original;
            this.assembly = assembly;
            this.customId = customId;
            this.mutation = mutation;
        }

        boolean isOriginal() { return original != null || assembly != null; }

        boolean editable() {
            if (mutation != null) return CropBreedingOverrides.editable(mutation);
            return original == null || RecipeDraft.supported(map, original);
        }

        boolean sameRecipe(RecipeRef other) {
            return isOriginal() ? original == other.original && assembly == other.assembly
                : customId.equals(other.customId);
        }

        boolean canRestoreOrDelete() {
            if (mutation != null) return overrides.savedBreeding(map, mutation);
            if (assembly != null) return overrides.saved(assembly);
            return original != null ? overrides.saved(map, original) : customId != null;
        }

        void saveOverride(RecipeDraft value) throws IOException {
            if (mutation != null) overrides.saveBreeding(map, original, mutation, value);
            else if (assembly != null) overrides.save(assembly, value);
            else overrides.save(map, original, value);
        }

        RecipeDraft read() {
            if (mutation != null) return overrides.breedingDraft(map, original, mutation);
            if (assembly != null) return overrides.draft(assembly);
            if (EyeOfHarmonyConditions.supports(map, original)) return overrides.eyeDraft(map, original);
            if (original != null) return editable() ? overrides.draft(map, original) : RecipeDraft.preview(map, original);
            RecipeDraft saved = customId == null ? null : overrides.customDraft(map, customId);
            return saved == null ? new RecipeDraft() : saved;
        }

        boolean labelMatches(String input, String output) {
            if (input.isEmpty() && output.isEmpty()) return true;
            RecipeDraft value;
            try {
                value = mutation != null ? read() : assembly != null ? RecipeDraft.fromAssemblyLine(assembly)
                    : original == null ? read() : editable() ? RecipeDraft.fromRecipe(original) : RecipeDraft.preview(map, original);
            } catch (IllegalArgumentException invalid) {
                return false;
            }
            boolean inputMatch = input.isEmpty() || value.itemInputs.stream().anyMatch(s -> s != null && itemMatch(s, input))
                || value.fluidInputs.stream().anyMatch(s -> fluidMatch(s, input))
                || value.breeding != null && value.breeding.catalysts.stream().flatMap(List::stream)
                    .anyMatch(s -> itemMatch(s, input))
                || assembly != null && assembly.mOreDictAlt != null && Arrays.stream(assembly.mOreDictAlt)
                    .filter(alternatives -> alternatives != null).flatMap(Arrays::stream)
                    .anyMatch(s -> s != null && itemMatch(s, input));
            return inputMatch && (output.isEmpty() || value.itemOutputs.stream().anyMatch(s -> itemMatch(s, output))
                || value.fluidOutputs.stream().anyMatch(s -> fluidMatch(s, output)));
        }
    }

    private static boolean itemMatch(ItemStack stack, String query) {
        if (stack.func_77973_b() == null) return false;
        String registeredName = RecipeDraft.registeredName(stack);
        if (registeredName != null && matches(registeredName, query)) return true;
        // Some mod items use the damage value as an array index when building their display name.
        if (stack.func_77960_j() == OreDictionary.WILDCARD_VALUE) {
            stack = stack.func_77946_l();
            stack.func_77964_b(0);
        }
        try {
            return matches(stack.func_82833_r() + " " + registeredName, query);
        } catch (RuntimeException invalidDisplayName) {
            return false;
        }
    }

    private static boolean fluidMatch(FluidStack stack, String query) {
        return matches(fluidName(stack.getFluid()) + " " + stack.getFluid().getName(), query);
    }

    private static final class BackpackPreview extends Container {
        private final ItemStack[] samples = new ItemStack[36];
        private final InventoryBasic inventory = new InventoryBasic("E-RUL", false, 36) {
            @Override public ItemStack func_70301_a(int index) { return samples[index]; }
        };

        @Override public boolean func_75145_c(EntityPlayer player) { return true; }

        void arrange(int left, int top) {
            field_75151_b.clear();
            field_75153_a.clear();
            for (int i = 0; i < samples.length; i++) {
                func_75146_a(new Slot(inventory, i, bagX(left, i) + 1, top + bagOffsetY(i) + 1) {
                    @Override public boolean func_82869_a(EntityPlayer player) { return false; }
                    @Override public boolean func_75214_a(ItemStack stack) { return false; }
                });
            }
        }

        void refresh(int index, ItemStack real) {
            if (!ItemStack.func_77989_b(samples[index], real)) {
                samples[index] = real == null ? null : real.func_77946_l();
            }
        }
    }

    private final class GhostSlot {
        final Group group;
        final int index;
        final int x;
        final int y;

        GhostSlot(Group group, int index, int x, int y) {
            this.group = group;
            this.index = index;
            this.x = x;
            this.y = y;
        }

        boolean under(int px, int py) { return px >= x && px < x + 18 && py >= y && py < y + 18; }
        List<ItemStack> items() {
            if (group == Group.RESEARCH) return draft.research.samples;
            return group.output ? draft.itemOutputs : draft.itemInputs;
        }
        List<FluidStack> fluids() { return group.output ? draft.fluidOutputs : draft.fluidInputs; }
        ItemStack item() { return get(items()); }
        boolean hasChance() { return group != Group.RESEARCH && (!group.fluid || group.output); }
        int chance() {
            return group.fluid ? draft.fluidOutputChance(index) : draft.chance(group.output, index);
        }

        void setChance(int probability) {
            if (group.fluid) draft.setFluidOutputChance(index, probability);
            else draft.setChance(group.output, index, probability);
        }

        int count() {
            if (group.fluid) {
                FluidStack stack = get(fluids());
                return stack == null ? -1 : stack.amount;
            }
            ItemStack stack = get(items());
            return stack == null ? -1 : stack.field_77994_a;
        }

        ItemStack icon() {
            if (!group.fluid) {
                ItemStack stack = item();
                // Item renderers may lazily write data to the stack they display.
                return stack == null ? null : stack.func_77946_l();
            }
            FluidStack stack = get(fluids());
            return stack == null ? null : ItemFluidDisplay.createStack(stack);
        }

        void setCount(int n) {
            if (group.fluid) get(fluids()).amount = n;
            else get(items()).field_77994_a = n;
        }

        void clear() {
            if (group.fluid) set(fluids(), null);
            else set(items(), null);
            if (hasChance()) setChance(RecipeDraft.CERTAIN);
        }

        void putItem(ItemStack from) {
            ItemStack stack = from.func_77946_l();
            stack.field_77994_a = Math.max(group.output ? 1 : 0, stack.field_77994_a);
            selected = this;
            set(items(), stack);
        }

        void putFluid(FluidStack from) {
            FluidStack stack = from.copy();
            stack.amount = Math.max(1, stack.amount);
            selected = this;
            set(fluids(), stack);
        }

        private <T> T get(List<T> values) {
            return index < values.size() ? values.get(index) : null;
        }

        private <T> void set(List<T> values, T value) {
            while (values.size() <= index) values.add(null);
            values.set(index, value);
        }
    }
}
