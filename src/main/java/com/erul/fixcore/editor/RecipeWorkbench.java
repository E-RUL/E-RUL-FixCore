package com.erul.fixcore.editor;

import codechicken.nei.ItemPanels;
import codechicken.nei.NEIClientConfig;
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
import com.gtnewhorizons.modularui.api.drawable.IDrawable;
import com.gtnewhorizons.modularui.api.drawable.UITexture;
import com.gtnewhorizons.modularui.api.math.Pos2d;
import gregtech.api.recipe.BasicUIProperties;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTRecipe.RecipeAssemblyLine;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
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
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/** A client-only container so the original NEI side panels operate around the editable recipe. */
final class RecipeWorkbench extends GuiContainer
    implements IGuiClientSide, IGuiHandleMouseWheel {
    private static final int WIDTH = 196;
    private static final int SLOT_ROWS = 4;
    private static final int FALLBACK_COLUMNS = 4;
    private static final int FALLBACK_PAGE_SIZE = SLOT_ROWS * FALLBACK_COLUMNS;
    private static final int BAG_X = 17;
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
                if (slot == null) return false;
                editor.put(slot, stack);
                return true;
            }
        });
    }

    private enum Mode { RECIPE, RESEARCH, ITEM, MACHINES, FLUIDS, FILTER, CONFLICTS }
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
    private ItemStack sample;
    private boolean sampleHeld;
    private boolean customOnly;
    private boolean confirmDelete;
    private int recipeIndex;
    private int menuPage;
    private int slotPage;
    private int slotPages;
    private int numberY;
    private int bagY;
    private int slotTop;
    private boolean compact;
    private boolean nativeLayout;
    private String inputQuery = "";
    private String outputQuery = "";
    private String machineQuery = "";
    private String fluidQuery = "";
    private String message = "";
    private GuiTextField search;
    private GuiTextField inputSearch;
    private GuiTextField outputSearch;
    private GuiTextField ticks;
    private GuiTextField eut;
    private GuiTextField amount;
    private GuiTextField researchVoltage;
    private GuiTextField researchTime;
    private GuiTextField researchRate;
    private GuiTextField researchAmperage;
    private GuiTextField chance;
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
            if (candidate.getAllRecipes().stream().anyMatch(r -> RecipeDraft.supported(candidate, r))) maps.add(candidate);
        }
        maps.sort(Comparator.comparing(RecipeWorkbench::mapName));
        map = maps.contains(RecipeMaps.assemblerRecipes) ? RecipeMaps.assemblerRecipes
            : maps.stream().findFirst().orElse(null);
        if (map == null) mode = Mode.MACHINES;
        else refreshRecipes(null);
        message = overrides.notice();
    }

    @Override public void func_73866_w_() {
        field_146999_f = WIDTH;
        compact = field_146295_m < 306;
        slotTop = compact ? 43 : 61;
        numberY = compact ? 97 : 144;
        bagY = numberY + (compact ? 44 : 57);
        field_147000_g = bagY + (compact ? 77 : 80);
        EntityPlayer player = field_146297_k.field_71439_g;
        Container previous = player.field_71070_bA;
        try {
            super.func_73866_w_();
        } finally {
            player.field_71070_bA = previous;
        }
        field_147009_r = Math.max(0, (field_146295_m - field_147000_g - 22) / 2);
        backpack.arrange(bagY);
        refreshBackpack();
        Keyboard.enableRepeatEvents(true);
        rebuild();
    }

    @Override public void func_146281_b() {
        fields.forEach(field -> field.func_146195_b(false));
        Keyboard.enableRepeatEvents(false);
        // The preview has no server window or carried stack to return.
    }

    @Override public boolean func_73868_f() { return false; }

    private void rebuild() {
        fields.forEach(field -> field.func_146195_b(false));
        fields.clear();
        actions.clear();
        field_146292_n.clear();
        search = null;
        inputSearch = null;
        outputSearch = null;
        ticks = null;
        eut = null;
        amount = null;
        chance = null;
        if (mode == Mode.RECIPE) recipeControls();
        else if (mode == Mode.RESEARCH) researchControls();
        else if (mode == Mode.ITEM) itemControls();
        else if (mode == Mode.CONFLICTS) conflictControls();
        else menuControls();
    }

    private void recipeControls() {
        button(6, 5, 18, "‹", this::closeEditor);
        button(26, 5, 110, fit(mapName(map), 92) + "  ▾", () -> navigate(() -> openMenu(Mode.MACHINES)));
        button(138, 5, 52, "冲突检查", this::checkConflicts);
        button(6, 25, 18, "<", () -> navigate(() -> openIndex(recipeIndex - 1))).field_146124_l = recipeIndex > 0;
        button(26, 25, 18, ">", () -> navigate(() -> openIndex(recipeIndex + 1))).field_146124_l =
            recipeIndex + 1 < recipes.size();
        boolean assembly = map == RecipeMaps.assemblylineVisualRecipes;
        if (assembly) {
            button(86, 25, 51, "研究数据", () -> {
                if (!collect()) return;
                selected = null;
                openMenu(Mode.RESEARCH);
            }).field_146124_l = draft != null;
        } else {
            button(86, 25, 51, customOnly ? "自定义" : "全部配方", () -> navigate(() -> {
                customOnly = !customOnly;
                refreshRecipes(null);
                rebuild();
            }));
        }
        button(139, 25, 51, "＋ 新建", () -> navigate(() -> {
            loadDraft(new RecipeRef(null, null, null));
            message = assembly ? "加工配方和研究数据一起保存" : "将物品或流体放入配方槽";
            rebuild();
        }));
        if (compact) {
            button(46, 25, 38, "筛选", () -> navigate(() -> openMenu(Mode.FILTER)));
        } else {
            inputSearch = field(7, 44, 67, inputQuery, 96);
            outputSearch = field(79, 44, 67, outputQuery, 96);
            button(151, 43, 39, "筛选", this::search);
        }
        GhostSlot previous = selected;
        buildSlots();
        if (previous != null) {
            selected = slots.stream().filter(slot -> slot.group == previous.group && slot.index == previous.index)
                .findFirst().orElse(null);
        }
        if (draft == null) return;
        if (slotPages > 1) {
            button(80, slotTop + 21, 30, "槽" + (slotPage + 1), () -> {
                if (!collect()) return;
                slotPage = (slotPage + 1) % slotPages;
                selected = null;
                rebuild();
            });
        }
        ticks = field(26, numberY, 45, Integer.toString(draft.ticks), 10);
        eut = field(99, numberY, 46, Integer.toString(draft.eut), 10);
        button(149, numberY - 1, 41, assembly ? "一起保存" : "保存", this::save);
        button(6, numberY + 17, 44, "放弃", () -> {
            loadDraft(recipe);
            message = "已重新载入草稿";
            rebuild();
        });
        String restore = recipe.isOriginal() ? "恢复原配方" : confirmDelete ? "确认删除" : "删除";
        GuiButton delete = button(52, numberY + 17, 59, restore, this::restoreOrDelete);
        delete.field_146124_l = recipe.canRestoreOrDelete();
        if (selected != null) {
            int count = selected.count();
            if (count >= 0 && !selected.group.fluid) button(115, numberY + 17, 75, "物品设置", () -> {
                if (collect()) openMenu(Mode.ITEM);
            });
            else if (count >= 0) amount = field(130, numberY + 18, 60, Integer.toString(count), 10);
            else if (selected.group.fluid) button(115, numberY + 17, 75, "挑选流体", () -> openMenu(Mode.FLUIDS));
        }
    }

    private void itemControls() {
        button(6, 5, 18, "‹", this::returnFromItem);
        button(143, 5, 47, "完成", this::returnFromItem);
        amount = field(73, 31, 55, Integer.toString(selected.count()), 10);
        if (selected.group == Group.ITEM_IN) {
            button(130, 30, 60, "不消耗", () -> {
                amount.func_146180_a("0");
                returnFromItem();
            });
        }
        if (map != RecipeMaps.assemblylineVisualRecipes) {
            chance = field(73, 55, 55, chanceText(draft.chance(selected.group.output, selected.index)), 6);
        }
    }

    private void returnFromItem() {
        if (!collect()) return;
        mode = Mode.RECIPE;
        message = "物品设置已写入草稿";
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
        button(6, 5, 18, "‹", () -> {
            if (map == null) showParent();
            else { mode = Mode.RECIPE; rebuild(); }
        });
        boolean machines = mode == Mode.MACHINES;
        if (mode == Mode.FILTER) {
            inputSearch = field(47, 29, 142, inputQuery, 96);
            outputSearch = field(47, 50, 142, outputQuery, 96);
            button(142, 71, 48, "筛选", this::search);
            return;
        }
        search = field(7, 29, 132, machines ? machineQuery : fluidQuery, 96);
        button(142, 28, 48, "搜索", this::search);
        List<?> results = machines ? matchingMaps() : matchingFluids();
        int perPage = Math.max(1, (bagY - 80) / 18);
        int last = Math.max(0, (results.size() - 1) / perPage);
        menuPage = Math.max(0, Math.min(menuPage, last));
        for (int i = menuPage * perPage; i < Math.min(results.size(), (menuPage + 1) * perPage); i++) {
            Object result = results.get(i);
            int y = 50 + i % perPage * 18;
            if (machines) {
                RecipeMap<?> choice = (RecipeMap<?>) result;
                button(7, y, 182, fit(mapName(choice), 172), () -> switchMap(choice));
            } else {
                Fluid fluid = (Fluid) result;
                button(7, y, 182, fit(fluidName(fluid) + "  " + fluid.getName(), 172), () -> {
                    mode = Mode.RECIPE;
                    selected.putFluid(new FluidStack(fluid, 1000));
                    rebuild();
                });
            }
        }
        button(7, bagY - 24, 44, "上一页", () -> { menuPage--; rebuild(); }).field_146124_l = menuPage > 0;
        button(54, bagY - 24, 44, "下一页", () -> { menuPage++; rebuild(); }).field_146124_l = menuPage < last;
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
        if (map == RecipeMaps.assemblylineVisualRecipes) customOnly = false;
        refreshRecipes(null);
        rebuild();
    }

    private void search() {
        if (inputSearch != null) {
            navigate(() -> {
                inputQuery = inputSearch.func_146179_b().trim();
                outputQuery = outputSearch.func_146179_b().trim();
                mode = Mode.RECIPE;
                refreshRecipes(null);
                rebuild();
            });
        } else {
            String query = search.func_146179_b().trim();
            if (mode == Mode.MACHINES) machineQuery = query;
            else fluidQuery = query;
            menuPage = 0;
            rebuild();
        }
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

    private List<Fluid> matchingFluids() {
        List<Fluid> result = new ArrayList<>();
        for (Fluid fluid : FluidRegistry.getRegisteredFluids().values()) {
            if (matches(fluidName(fluid) + " " + fluid.getName(), fluidQuery)) result.add(fluid);
        }
        result.sort(Comparator.comparing((Fluid fluid) -> !fluid.getName().equalsIgnoreCase(fluidQuery))
            .thenComparing(Fluid::getName));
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
        } else {
            if (!customOnly) for (GTRecipe original : map.getAllRecipes()) {
                if (RecipeDraft.supported(map, original) && !overrides.isCustom(original)) {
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
                draft = new RecipeDraft();
            }
            if (map == RecipeMaps.assemblylineVisualRecipes && draft.research == null) {
                draft.research = new AssemblyResearch();
            }
        }
        baseline = draft == null ? null : draft.toTag();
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
        if (!collect()) return;
        if (draft != null && !baseline.equals(draft.toTag())) {
            message = "请先保存或放弃草稿";
            return;
        }
        next.run();
    }

    private void closeEditor() { navigate(this::showParent); }
    private void showParent() { field_146297_k.func_147108_a(parent); }

    private boolean collect() {
        if (mode == Mode.ITEM) {
            try {
                int count = Integer.parseInt(amount.func_146179_b().trim());
                int probability = chance == null ? RecipeDraft.CERTAIN
                    : new BigDecimal(chance.func_146179_b().trim()).movePointRight(2).intValueExact();
                if (count < (selected.group.output ? 1 : 0) || probability < 0 || probability > RecipeDraft.CERTAIN) {
                    throw new NumberFormatException();
                }
                selected.setCount(count);
                draft.setChance(selected.group.output, selected.index, probability);
                return true;
            } catch (IllegalArgumentException | ArithmeticException invalid) {
                message = "请输入有效数量和 0～100% 的概率";
                return false;
            }
        }
        if (mode == Mode.RESEARCH) return collectResearch();
        if (draft == null || mode != Mode.RECIPE || ticks == null) return true;
        try {
            int newTicks = Integer.parseInt(ticks.func_146179_b().trim());
            int newEut = Integer.parseInt(eut.func_146179_b().trim());
            if (amount != null && selected != null) {
                int n = Integer.parseInt(amount.func_146179_b().trim());
                if (n < (selected.group == Group.ITEM_IN ? 0 : 1)) throw new NumberFormatException();
                selected.setCount(n);
            }
            draft.ticks = newTicks;
            draft.eut = newEut;
            return true;
        } catch (NumberFormatException invalid) {
            message = "请输入有效的数量、耗时及 EU/t";
            return false;
        }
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
        if (!collect() || draft == null) return;
        if (!EditorClient.canEditRecipes()) { message = "请在单人世界保存"; return; }
        try {
            if (recipe.isOriginal()) {
                recipe.saveOverride(draft);
                baseline = draft.toTag();
            } else {
                UUID id = overrides.saveCustom(map, recipe.customId, draft);
                inputQuery = "";
                outputQuery = "";
                refreshRecipes(new RecipeRef(null, null, id));
            }
            mode = Mode.RECIPE;
            message = "已保存。重启游戏后生效";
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
                message = "已安排恢复原配方，重启后生效";
            } else {
                overrides.saveCustom(map, recipe.customId, null);
                refreshRecipes(null);
                message = "已删除自定义配方，重启后生效";
            }
            rebuild();
        } catch (IOException | RuntimeException failure) {
            message = "操作失败：" + failure.getMessage();
        }
    }

    private void buildSlots() {
        slots.clear();
        if (draft == null) return;
        BasicUIProperties ui = map.getFrontend().getUIProperties();
        int[] counts = {ui.maxItemInputs, ui.maxItemOutputs, ui.maxFluidInputs, ui.maxFluidOutputs};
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
        int rows = Math.min(SLOT_ROWS, (numberY - slotTop) / 18);
        int pageSize = Math.min(FALLBACK_PAGE_SIZE, rows * FALLBACK_COLUMNS);
        slotPages = Math.max(1, (Math.max(counts[0] + counts[2], counts[1] + counts[3]) + pageSize - 1) / pageSize);
        slotPage = Math.min(slotPage, slotPages - 1);
        for (Group group : Group.values()) {
            if (group == Group.RESEARCH) continue;
            int offset = group.fluid ? counts[group.output ? 1 : 0] : 0;
            for (int i = 0; i < counts[group.ordinal()]; i++) {
                int cell = offset + i - slotPage * pageSize;
                if (cell < 0 || cell >= pageSize) continue;
                slots.add(new GhostSlot(group, i, (group.output ? 112 : 8) + cell % FALLBACK_COLUMNS * 18,
                    slotTop + cell / FALLBACK_COLUMNS * 18));
            }
        }
    }

    private void addNative(List<GhostSlot> result, Group group, List<Pos2d> positions, int count) {
        for (int i = 0; i < Math.min(positions.size(), count); i++) {
            Pos2d pos = positions.get(i);
            result.add(new GhostSlot(group, i, pos.x + 10, pos.y + slotTop - 3));
        }
    }

    private boolean nativeSlotsFit(List<GhostSlot> candidates) {
        for (int i = 0; i < candidates.size(); i++) {
            GhostSlot a = candidates.get(i);
            if (a.x < 5 || a.x + 18 > WIDTH - 5 || a.y < slotTop || a.y + 18 > numberY - 2) return false;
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

    @Override protected void func_146284_a(GuiButton button) {
        if (button.field_146124_l && button.field_146127_k < actions.size()) actions.get(button.field_146127_k).run();
    }

    @Override protected void func_146976_a(float tick, int mouseX, int mouseY) {
        int x = field_147003_i;
        int y = field_147009_r;
        GL11.glColor4f(1, 1, 1, 1);
        RECIPE_FRAME.draw(x - 4, y - 4, WIDTH + 8, field_147000_g + 8);
        if (mode == Mode.RECIPE) {
            if (!compact) text((recipes.isEmpty() ? 0 : recipeIndex + 1) + "/" + recipes.size(), 48, 29);
            for (GhostSlot slot : slots) drawRecipeSlot(slot, tick);
            if (draft == null) text("没有匹配配方", 65, slotTop + 25);
            else {
                drawProgress(tick);
                text("刻", 8, numberY + 4);
                text("EU/t", 75, numberY + 4);
                if (amount != null) text("mB", 114, numberY + 22);
            }
        } else if (mode == Mode.ITEM) {
            text("物品设置", 30, 9);
            text("数量", 7, 35);
            if (chance != null) {
                text(selected.group.output ? "产出概率" : "消耗概率", 7, 59);
                text("%", 133, 59);
            }
            if (selected.group == Group.ITEM_IN) text("不消耗的物品仍需放入机器", 7, 82);
        } else if (mode == Mode.CONFLICTS) {
            text("配方池冲突检查", 30, 9);
            text(conflictReports.isEmpty() ? "未发现输入重合" : conflictReports.size()
                + (conflictReports.size() == RecipeConflictCheck.LIMIT ? "+" : "") + " 条可能重合", 7, 26);
            int pageSize = conflictsPerPage();
            for (int i = menuPage * pageSize; i < Math.min(conflictReports.size(), (menuPage + 1) * pageSize); i++) {
                text(fit(conflictReports.get(i), 182), 7, 38 + i % pageSize * 13);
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
            text(mode == Mode.MACHINES ? "选择机器" : mode == Mode.FLUIDS ? "选择流体" : "查找机器配方", 30, 9);
            if (mode == Mode.FILTER) {
                text("原料", 7, 33);
                text("产物", 7, 54);
                text("可搜物品、流体或注册名", 7, 75);
            }
        }
        fields.forEach(GuiTextField::func_146194_f);
        if (mode == Mode.RECIPE && !compact) {
            drawSearchHint(inputSearch, "原料名称", 11);
            drawSearchHint(outputSearch, "产物名称", 83);
        }
        if (mode == Mode.RECIPE || mode == Mode.RESEARCH || mode == Mode.ITEM) {
            text(fit(message, WIDTH - 12), 6, statusY());
        }
        if (!compact) text("背包 · 取样", BAG_X, bagY - 9);
        GL11.glColor4f(1, 1, 1, 1);
        NEI_BACKPACK.draw(x + BAG_X, y + bagY);
    }

    @Override public void func_73863_a(int mouseX, int mouseY, float tick) {
        super.func_73863_a(mouseX, mouseY, tick);
        if (mode == Mode.CONFLICTS) {
            int row = mouseY - field_147009_r - 38;
            int index = menuPage * conflictsPerPage() + row / 13;
            if (row >= 0 && row / 13 < conflictsPerPage() && index < conflictReports.size()
                && mouseX >= field_147003_i + 7 && mouseX <= field_147003_i + 189) {
                func_146279_a(conflictReports.get(index), mouseX, mouseY);
            }
            return;
        }
        if (sampleHeld && sample != null) {
            drawItem(sample, mouseX - 8, mouseY - 8);
            return;
        }
        if ((mode == Mode.RECIPE || mode == Mode.RESEARCH) && mouseX >= field_147003_i + 6 && mouseX < field_147003_i + WIDTH - 6
            && mouseY >= field_147009_r + statusY() && mouseY < field_147009_r + statusY() + 9
            && field_146289_q.func_78256_a(message) > WIDTH - 12) {
            func_146279_a(message, mouseX, mouseY);
            return;
        }
        GhostSlot slot = slotAt(mouseX, mouseY);
        if (slot != null) {
            ItemStack stack = slot.icon();
            String group = slot.group == Group.RESEARCH ? "研究样品"
                : (slot.group.output ? "输出" : "输入") + (slot.group.fluid ? "流体" : "物品");
            if (stack != null) {
                List<String> tip = new ArrayList<>();
                tip.add(stack.func_82833_r());
                tip.add(group + " · " + slot.count() + (slot.group.fluid ? " mB" : " 个"));
                if (!slot.group.fluid && slot.group != Group.RESEARCH) {
                    int probability = draft.chance(slot.group.output, slot.index);
                    if (slot.count() == 0) tip.add("不消耗");
                    else if (probability != RecipeDraft.CERTAIN) {
                        tip.add((slot.group.output ? "产出 " : "消耗 ") + chanceText(probability) + "%");
                    }
                }
                tip.add("点击选择 · 右键清空");
                func_146283_a(tip, mouseX, mouseY);
            } else func_146279_a(group + (slot.group.fluid ? " · 点击挑选流体" : " · 从 NEI 或背包拖入"),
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
        if (stack != null) drawItem(stack, x, y);
    }

    private void drawProgress(float tick) {
        if (slotPages > 1) return;
        BasicUIProperties ui = map.getFrontend().getUIProperties();
        if (!ui.useProgressBar || ui.progressBarTexture == null) return;
        int x = nativeLayout ? ui.progressBarPos.x + 10 : 83;
        int y = nativeLayout ? slotTop - 3 + ui.progressBarPos.y : slotTop + 17;
        int width = nativeLayout ? ui.progressBarSize.width : 25;
        int height = nativeLayout ? ui.progressBarSize.height : 16;
        if (x < 6 || x + width > WIDTH - 6 || y < slotTop || y + height > numberY) return;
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
        fields.forEach(field -> field.func_146192_a(x, y, button));
        boolean editing = (mode == Mode.RECIPE || mode == Mode.RESEARCH) && draft != null;
        if (button == 0 && editing && NEIClientConfig.isEnabled()) {
            ItemStack stack = ItemPanels.itemPanel.isVisible()
                ? ItemPanels.itemPanel.getStackMouseOverWithQuantity(x, y) : null;
            if (stack == null && ItemPanels.bookmarkPanel.isVisible()) {
                stack = ItemPanels.bookmarkPanel.getStackMouseOverWithQuantity(x, y);
            }
            if (stack != null) {
                pick(stack);
                return;
            }
        }
        GhostSlot slot = slotAt(x, y);
        if (slot != null) {
            if (!collect()) return;
            if (button == 1) {
                slot.clear();
                selected = null;
                sample = null;
                rebuild();
            } else if (button == 0 && sample != null) {
                put(slot, sample);
            } else if (button == 0) {
                selected = slot;
                rebuild();
            }
            return;
        }
        int bagIndex = bagAt(x, y);
        if (button == 0 && bagIndex >= 0 && editing) {
            ItemStack stack = bagItem(bagIndex);
            if (stack != null) pick(stack);
            return;
        }
        super.func_73864_a(x, y, button);
    }

    private void pick(ItemStack stack) {
        if (!collect()) return;
        sample = stack.func_77946_l();
        sampleHeld = true;
        message = "拖到配方槽，或点槽放入 " + stack.func_82833_r();
    }

    @Override protected void func_146286_b(int x, int y, int button) {
        if (sampleHeld && button == 0) {
            sampleHeld = false;
            GhostSlot slot = slotAt(x, y);
            if (slot != null) put(slot, sample);
            else if (selected != null) put(selected, sample);
            return;
        }
        super.func_146286_b(x, y, button);
    }

    private void put(GhostSlot slot, ItemStack stack) {
        if (!collect()) return;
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
            slot.putItem(stack);
        }
        sample = null;
        message = "已放入草稿。右键清空槽位";
        rebuild();
    }

    @Override protected void func_146984_a(Slot slot, int id, int button, int mode) {}

    @Override protected void func_73869_a(char character, int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            if (sample != null) { sample = null; sampleHeld = false; message = "已取消取样"; }
            else if (mode == Mode.ITEM) returnFromItem();
            else if (mode == Mode.RESEARCH) returnFromResearch();
            else if (mode != Mode.RECIPE && map != null) { mode = Mode.RECIPE; rebuild(); }
            else closeEditor();
            return;
        }
        for (GuiTextField field : fields) {
            if (!field.func_146206_l()) continue;
            if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
                if (field == search || field == inputSearch || field == outputSearch) search();
                else if (collect()) field.func_146195_b(false);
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
    }

    private void refreshBackpack() {
        for (int i = 0; i < 36; i++) backpack.refresh(i, bagItem(i));
    }

    @Override public void mouseScrolled(int scroll) {
        int x = Mouse.getEventX() * field_146294_l / field_146297_k.field_71443_c;
        int y = field_146295_m - Mouse.getEventY() * field_146295_m / field_146297_k.field_71440_d - 1;
        GhostSlot slot = slotAt(x, y);
        if (slot == null || slot.count() < 0 || scroll == 0 || !collect()) return;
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

    private static int bagX(int index) { return BAG_X + index % 9 * 18; }
    private static int bagOffsetY(int index) { return index < 9 ? 58 : (index / 9 - 1) * 18; }
    private int statusY() { return bagY - (compact ? 10 : 19); }

    private int bagAt(int x, int y) {
        x -= field_147003_i;
        y -= field_147009_r;
        for (int i = 0; i < 36; i++) {
            int row = bagY + bagOffsetY(i);
            if (x >= bagX(i) && x < bagX(i) + 18 && y >= row && y < row + 18) return i;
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

        RecipeRef(GTRecipe original, RecipeAssemblyLine assembly, UUID customId) {
            this.original = original;
            this.assembly = assembly;
            this.customId = customId;
        }

        boolean isOriginal() { return original != null || assembly != null; }

        boolean sameRecipe(RecipeRef other) {
            return isOriginal() ? original == other.original && assembly == other.assembly
                : customId.equals(other.customId);
        }

        boolean canRestoreOrDelete() {
            if (assembly != null) return overrides.saved(assembly);
            return original != null ? overrides.saved(map, original) : customId != null;
        }

        void saveOverride(RecipeDraft value) throws IOException {
            if (assembly != null) overrides.save(assembly, value);
            else overrides.save(map, original, value);
        }

        RecipeDraft read() {
            if (assembly != null) return overrides.draft(assembly);
            if (original != null) return overrides.draft(map, original);
            RecipeDraft saved = customId == null ? null : overrides.customDraft(map, customId);
            return saved == null ? new RecipeDraft() : saved;
        }

        boolean labelMatches(String input, String output) {
            if (input.isEmpty() && output.isEmpty()) return true;
            RecipeDraft value;
            try {
                value = assembly != null ? RecipeDraft.fromAssemblyLine(assembly)
                    : original == null ? read() : RecipeDraft.fromRecipe(original);
            } catch (IllegalArgumentException invalid) {
                return false;
            }
            boolean inputMatch = input.isEmpty() || value.itemInputs.stream().anyMatch(s -> itemMatch(s, input))
                || value.fluidInputs.stream().anyMatch(s -> fluidMatch(s, input))
                || assembly != null && assembly.mOreDictAlt != null && Arrays.stream(assembly.mOreDictAlt)
                    .filter(alternatives -> alternatives != null).flatMap(Arrays::stream)
                    .anyMatch(s -> s != null && itemMatch(s, input));
            return inputMatch && (output.isEmpty() || value.itemOutputs.stream().anyMatch(s -> itemMatch(s, output))
                || value.fluidOutputs.stream().anyMatch(s -> fluidMatch(s, output)));
        }
    }

    private static boolean itemMatch(ItemStack stack, String query) {
        return matches(stack.func_82833_r() + " " + RecipeDraft.itemId(stack), query);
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

        void arrange(int top) {
            field_75151_b.clear();
            field_75153_a.clear();
            for (int i = 0; i < samples.length; i++) {
                func_75146_a(new Slot(inventory, i, bagX(i) + 1, top + bagOffsetY(i) + 1) {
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
        int count() {
            if (group.fluid) {
                FluidStack stack = get(fluids());
                return stack == null ? -1 : stack.amount;
            }
            ItemStack stack = get(items());
            return stack == null ? -1 : stack.field_77994_a;
        }

        ItemStack icon() {
            if (!group.fluid) return get(items());
            FluidStack stack = get(fluids());
            return stack == null ? null : ItemFluidDisplay.createStack(stack);
        }

        void setCount(int n) {
            if (group.fluid) get(fluids()).amount = n;
            else get(items()).field_77994_a = n;
        }

        void clear() {
            if (group.fluid) set(fluids(), null);
            else {
                set(items(), null);
                if (group != Group.RESEARCH) draft.setChance(group.output, index, RecipeDraft.CERTAIN);
            }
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
