package com.erul.fixcore.editor;

import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.BasicUIProperties;
import gregtech.api.recipe.RecipeMapBackend;
import gregtech.api.recipe.RecipeMapBackendProperties;
import gregtech.api.recipe.maps.AssemblerBackend;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTRecipe.RecipeAssemblyLine;
import cpw.mods.fml.common.registry.GameData;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fluids.FluidStack;

/** A detached, serializable snapshot of the fields the workstation can edit. */
final class RecipeDraft {
    static final int CERTAIN = 10000;
    final List<ItemStack> itemInputs = new ArrayList<>();
    final List<ItemStack> itemOutputs = new ArrayList<>();
    final List<FluidStack> fluidInputs = new ArrayList<>();
    final List<FluidStack> fluidOutputs = new ArrayList<>();
    final Map<Integer, Integer> inputChances = new HashMap<>();
    final Map<Integer, Integer> outputChances = new HashMap<>();
    final Map<Integer, Integer> fluidOutputChances = new HashMap<>();
    final Map<RecipeCondition, Integer> conditions = new EnumMap<>(RecipeCondition.class);
    int ticks = 20;
    int eut = 30;
    AssemblyResearch research;
    CropBreedingOverrides.Breeding breeding;

    static boolean supported(RecipeMap<?> map, GTRecipe recipe) {
        return recipe.getClass() == GTRecipe.class && recipe.mEnabled && !recipe.mFakeRecipe
            && !recipe.mHidden && supportsMap(map)
            && recipe.getRecipeCategory() != null && recipe.mSpecialItems == null
            && validItems(recipe.mInputs) && validItems(recipe.mOutputs)
            && (recipe.mAltFluidInputs == null || recipe.mAltFluidInputs.length == 0)
            && validChances(recipe.mInputChances) && validChances(recipe.mOutputChances)
            && plainChances(recipe.mFluidInputChances) && validChances(recipe.mFluidOutputChances)
            && noGaps(recipe.mInputs) && noGaps(recipe.mOutputs)
            && noGaps(recipe.mFluidInputs) && noGaps(recipe.mFluidOutputs);
    }

    static boolean supportsMap(RecipeMap<?> map) {
        Class<?> backend = map.getBackend().getClass();
        return backend == RecipeMapBackend.class || backend == AssemblerBackend.class;
    }

    static boolean validItems(ItemStack[] items) {
        if (items != null) for (ItemStack item : items) {
            if (item != null && registeredName(item) == null) return false;
        }
        return true;
    }

    static boolean noGaps(Object[] values) {
        if (values == null) return true;
        boolean empty = false;
        for (Object value : values) {
            if (value == null) empty = true;
            else if (empty) return false;
        }
        return true;
    }

    private static boolean plainChances(int[] chances) {
        if (chances != null) {
            for (int chance : chances) {
                if (chance != 10000) return false;
            }
        }
        return true;
    }

    private static boolean validChances(int[] chances) {
        if (chances != null) for (int chance : chances) {
            if (chance < 0 || chance > CERTAIN) return false;
        }
        return true;
    }

    static RecipeDraft fromRecipe(GTRecipe recipe) {
        RecipeDraft draft = fromFields(recipe.mInputs, recipe.mOutputs, recipe.mFluidInputs, recipe.mFluidOutputs,
            recipe.mDuration, recipe.mEUt);
        for (int i = 0; i < draft.itemInputs.size(); i++) draft.setChance(false, i, recipe.getInputChance(i));
        for (int i = 0; i < draft.itemOutputs.size(); i++) draft.setChance(true, i, recipe.getOutputChance(i));
        for (int i = 0; i < draft.fluidOutputs.size(); i++) draft.setFluidOutputChance(i, recipe.getFluidOutputChance(i));
        return draft;
    }

    static RecipeDraft preview(RecipeMap<?> map, GTRecipe recipe) {
        gregtech.api.recipe.NEIRecipeProperties nei = map.getFrontend().getNEIProperties();
        RecipeDraft draft = fromFields(nei.itemInputsGetter.apply(recipe), nei.itemOutputsGetter.apply(recipe),
            nei.fluidInputsGetter.apply(recipe), nei.fluidOutputsGetter.apply(recipe), recipe.mDuration, recipe.mEUt);
        for (int i = 0; i < draft.itemInputs.size(); i++) draft.setChance(false, i, recipe.getInputChance(i));
        for (int i = 0; i < draft.itemOutputs.size(); i++) draft.setChance(true, i, recipe.getOutputChance(i));
        return draft;
    }

    int chance(boolean output, int index) {
        return (output ? outputChances : inputChances).getOrDefault(index, CERTAIN);
    }

    void setChance(boolean output, int index, int chance) {
        setChance(output ? outputChances : inputChances, index, chance);
    }

    int fluidOutputChance(int index) {
        return fluidOutputChances.getOrDefault(index, CERTAIN);
    }

    void setFluidOutputChance(int index, int chance) {
        setChance(fluidOutputChances, index, chance);
    }

    private static void setChance(Map<Integer, Integer> chances, int index, int chance) {
        if (chance == CERTAIN) chances.remove(index);
        else chances.put(index, chance);
    }

    private static int[] compactChances(List<?> stacks, Map<Integer, Integer> chances, int size) {
        if (chances.isEmpty()) return null;
        int[] values = new int[size];
        int next = 0;
        for (int i = 0; i < stacks.size(); i++) {
            if (stacks.get(i) == null) continue;
            int chance = chances.getOrDefault(i, CERTAIN);
            if (chance < 0 || chance > CERTAIN) throw new IllegalArgumentException("概率必须在 0% 到 100% 之间");
            values[next++] = chance;
        }
        return values;
    }

    static RecipeDraft fromAssemblyLine(RecipeAssemblyLine recipe) {
        return fromFields(recipe.mInputs, new ItemStack[] { recipe.mOutput }, recipe.mFluidInputs, null,
            recipe.mDuration, recipe.mEUt);
    }

    private static RecipeDraft fromFields(ItemStack[] inputs, ItemStack[] outputs, FluidStack[] fluidsIn,
        FluidStack[] fluidsOut, int ticks, int eut) {
        RecipeDraft draft = new RecipeDraft();
        draft.ticks = ticks;
        draft.eut = eut;
        if (inputs != null) for (ItemStack stack : inputs) {
            if (stack != null) draft.itemInputs.add(stack.func_77946_l());
        }
        if (outputs != null) for (ItemStack stack : outputs) {
            if (stack != null) draft.itemOutputs.add(stack.func_77946_l());
        }
        if (fluidsIn != null) for (FluidStack stack : fluidsIn) {
            if (stack != null) draft.fluidInputs.add(stack.copy());
        }
        if (fluidsOut != null) for (FluidStack stack : fluidsOut) {
            if (stack != null) draft.fluidOutputs.add(stack.copy());
        }
        return draft;
    }

    GTRecipe replacement(RecipeMap<?> map, GTRecipe original) {
        BasicUIProperties limits = map.getFrontend().getUIProperties();
        RecipeMapBackendProperties minimum = map.getBackend().getProperties();
        ItemStack[] inputs = itemInputs.stream().filter(Objects::nonNull).map(ItemStack::func_77946_l)
            .toArray(ItemStack[]::new);
        ItemStack[] outputs = itemOutputs.stream().filter(Objects::nonNull).map(ItemStack::func_77946_l)
            .toArray(ItemStack[]::new);
        FluidStack[] fluidsIn = fluidInputs.stream().filter(Objects::nonNull).map(FluidStack::copy)
            .toArray(FluidStack[]::new);
        FluidStack[] fluidsOut = fluidOutputs.stream().filter(Objects::nonNull).map(FluidStack::copy)
            .toArray(FluidStack[]::new);
        if (inputs.length > limits.maxItemInputs || outputs.length > limits.maxItemOutputs
            || fluidsIn.length > limits.maxFluidInputs || fluidsOut.length > limits.maxFluidOutputs) {
            throw new IllegalArgumentException("条目数量超出此配方类型的槽位上限");
        }
        if (inputs.length < minimum.minItemInputs || fluidsIn.length < minimum.minFluidInputs) {
            throw new IllegalArgumentException("没有达到此配方类型的最低输入要求");
        }
        if ((inputs.length == 0 && fluidsIn.length == 0) || (outputs.length == 0 && fluidsOut.length == 0)) {
            throw new IllegalArgumentException("至少需要一项输入和一项输出");
        }
        if (ticks < 1 || eut < 1) throw new IllegalArgumentException("耗时和 EU/t 必须为正整数");
        for (ItemStack stack : inputs) if (stack.field_77994_a < 0) {
            throw new IllegalArgumentException("输入物品数量至少为 0");
        }
        for (ItemStack stack : outputs) if (stack.field_77994_a < 1) {
            throw new IllegalArgumentException("输出物品数量必须为正整数");
        }
        for (FluidStack stack : fluidsIn) if (stack.amount < 1) {
            throw new IllegalArgumentException("输入流体量必须为正整数");
        }
        for (FluidStack stack : fluidsOut) if (stack.amount < 1) {
            throw new IllegalArgumentException("输出流体量必须为正整数");
        }
        GTRecipe updated = original == null
            ? new GTRecipe(false, new ItemStack[0], new ItemStack[0], null, null, null, null, null,
                new FluidStack[0], new FluidStack[0], ticks, eut, 0)
            : original.copy();
        updated.setInputs(inputs);
        updated.setOutputs(outputs);
        updated.setFluidInputs(fluidsIn);
        updated.setFluidOutputs(fluidsOut);
        updated.setInputChances(compactChances(itemInputs, inputChances, inputs.length));
        updated.setOutputChances(compactChances(itemOutputs, outputChances, outputs.length));
        updated.mFluidInputChances = null;
        updated.setFluidOutputChances(compactChances(fluidOutputs, fluidOutputChances, fluidsOut.length));
        updated.setDuration(ticks).setEUt(eut);
        if (original == null) {
            RecipeCondition.resolve(map, null, conditions).forEach((condition, value) -> condition.apply(updated, value));
            updated.setRecipeCategory(map.getDefaultRecipeCategory());
            for (ItemStack stack : inputs) if (stack.func_77978_p() != null) updated.isNBTSensitive = true;
            updated.setNeiDesc(CustomRecipeNei.LABEL);
        }
        return updated;
    }

    NBTTagCompound toTag() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.func_74768_a("ticks", ticks);
        tag.func_74768_a("eut", eut);
        tag.func_74782_a("itemInputs", writeItems(itemInputs));
        tag.func_74782_a("itemOutputs", writeItems(itemOutputs));
        tag.func_74782_a("fluidInputs", writeFluids(fluidInputs));
        tag.func_74782_a("fluidOutputs", writeFluids(fluidOutputs));
        writeChances(tag, "inputChances", itemInputs, inputChances);
        writeChances(tag, "outputChances", itemOutputs, outputChances);
        writeChances(tag, "fluidOutputChances", fluidOutputs, fluidOutputChances);
        if (research != null) tag.func_74782_a("research", research.toTag());
        if (!conditions.isEmpty()) tag.func_74782_a("conditions", RecipeCondition.toTag(conditions));
        return tag;
    }

    // An override of amounts or outputs must inherit the current pack's duration.
    void inheritDuration(NBTTagCompound key, int currentTicks) {
        if (ticks == key.func_74775_l("recipe").func_74762_e("ticks")) ticks = currentTicks;
    }

    static RecipeDraft fromTag(NBTTagCompound data) {
        RecipeDraft draft = new RecipeDraft();
        draft.ticks = data.func_74762_e("ticks");
        draft.eut = data.func_74762_e("eut");
        readItems(data.func_150295_c("itemInputs", 10), draft.itemInputs);
        readItems(data.func_150295_c("itemOutputs", 10), draft.itemOutputs);
        readFluids(data.func_150295_c("fluidInputs", 10), draft.fluidInputs);
        readFluids(data.func_150295_c("fluidOutputs", 10), draft.fluidOutputs);
        readChances(draft.inputChances, data.func_74759_k("inputChances"), draft.itemInputs.size());
        readChances(draft.outputChances, data.func_74759_k("outputChances"), draft.itemOutputs.size());
        readChances(draft.fluidOutputChances, data.func_74759_k("fluidOutputChances"), draft.fluidOutputs.size());
        if (data.func_150297_b("research", 10)) draft.research = AssemblyResearch.fromTag(data.func_74775_l("research"));
        RecipeCondition.readTag(data.func_74775_l("conditions"), draft.conditions);
        return draft;
    }

    private static void writeChances(NBTTagCompound tag, String key, List<?> stacks, Map<Integer, Integer> chances) {
        if (chances.isEmpty()) return;
        int size = (int) stacks.stream().filter(Objects::nonNull).count();
        tag.func_74783_a(key, compactChances(stacks, chances, size));
    }

    private static void readChances(Map<Integer, Integer> target, int[] chances, int size) {
        for (int i = 0; i < Math.min(chances.length, size); i++) {
            if (chances[i] < 0 || chances[i] > CERTAIN) throw new IllegalArgumentException("配方文件含无效概率");
            setChance(target, i, chances[i]);
        }
    }

    static NBTTagList writeItems(List<ItemStack> items) {
        NBTTagList list = new NBTTagList();
        for (ItemStack stack : items) {
            if (stack == null) continue;
            NBTTagCompound row = new NBTTagCompound();
            row.func_74778_a("item", itemId(stack));
            row.func_74768_a("damage", stack.func_77960_j());
            if (stack.func_77978_p() != null) row.func_74782_a("tag", stack.func_77978_p().func_74737_b());
            row.func_74768_a("amount", stack.field_77994_a);
            list.func_74742_a(row);
        }
        return list;
    }

    static void readItems(NBTTagList rows, List<ItemStack> items) {
        for (int i = 0; i < rows.func_74745_c(); i++) {
            NBTTagCompound row = rows.func_150305_b(i);
            String id = row.func_74779_i("item");
            Item item = GameData.getItemRegistry().getRaw(id);
            if (item == null) throw new IllegalArgumentException("找不到物品 " + id);
            ItemStack stack = new ItemStack(item, row.func_74762_e("amount"), row.func_74762_e("damage"));
            if (row.func_150297_b("tag", 10)) {
                stack.func_77982_d((NBTTagCompound) row.func_74775_l("tag").func_74737_b());
            }
            items.add(stack);
        }
    }

    static String itemId(ItemStack stack) {
        String name = registeredName(stack);
        if (name == null) throw new IllegalArgumentException("配方包含未注册的物品");
        return name;
    }

    static String registeredName(ItemStack stack) {
        return Item.field_150901_e.func_148750_c(stack.func_77973_b());
    }

    private static NBTTagList writeFluids(List<FluidStack> fluids) {
        NBTTagList list = new NBTTagList();
        for (FluidStack stack : fluids) {
            if (stack != null) list.func_74742_a(stack.writeToNBT(new NBTTagCompound()));
        }
        return list;
    }

    private static void readFluids(NBTTagList rows, List<FluidStack> fluids) {
        for (int i = 0; i < rows.func_74745_c(); i++) {
            FluidStack stack = FluidStack.loadFluidStackFromNBT(rows.func_150305_b(i));
            if (stack == null) throw new IllegalArgumentException("配方引用了未安装的流体");
            fluids.add(stack);
        }
    }
}
