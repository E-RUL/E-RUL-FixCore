package com.erul.fixcore.editor;

import gregtech.api.recipe.RecipeMap;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTRecipe.RecipeAssemblyLine;
import gregtech.api.util.GTUtility;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/** Read-only check for two recipes that can accept the same supplied ingredients. */
final class RecipeConflictCheck {
    static final int LIMIT = 60;
    final List<String> reports = new ArrayList<>();
    private final IdentityHashMap<GTRecipe, Set<GTRecipe>> pairs = new IdentityHashMap<>();

    void regular(RecipeMap<?> map, List<GTRecipe> planned, Set<GTRecipe> replaced) {
        for (GTRecipe draft : planned) {
            for (GTRecipe other : map.getAllRecipes()) {
                if (reports.size() == LIMIT) return;
                if (eligible(other) && !replaced.contains(other)) {
                    compare(draft, other, accepts(other, draft), accepts(draft, other));
                }
            }
            for (GTRecipe other : planned) {
                if (reports.size() == LIMIT) return;
                if (draft != other) compare(draft, other, accepts(other, draft), accepts(draft, other));
            }
        }
        for (GTRecipe supplied : map.getAllRecipes()) {
            if (reports.size() == LIMIT) return;
            if (!eligible(supplied) || replaced.contains(supplied)) continue;
            try (Stream<GTRecipe> matches = map.findRecipeQuery().items(stock(supplied.mInputs))
                .fluids(supplied.mFluidInputs).voltage(Long.MAX_VALUE).caching(false).findAll()) {
                matches.filter(other -> supplied != other && eligible(other) && !replaced.contains(other))
                    .limit(LIMIT - reports.size()).forEach(other -> compare(supplied, other, true, accepts(supplied, other)));
            }
        }
    }

    static ItemStack[] stock(ItemStack[] source) {
        if (source == null) return new ItemStack[0];
        ItemStack[] result = source;
        for (int i = 0; i < source.length; i++) {
            if (source[i] != null && source[i].field_77994_a == 0) {
                if (result == source) result = source.clone();
                result[i] = result[i].func_77946_l();
                result[i].field_77994_a = 1;
            }
        }
        return result;
    }

    private static boolean eligible(GTRecipe recipe) {
        return recipe.mEnabled && !recipe.mFakeRecipe && recipe.mSpecialItems == null;
    }

    static boolean accepts(GTRecipe recipe, GTRecipe supplied) {
        return recipe.isRecipeInputEqual(false, false, supplied.mFluidInputs, stock(supplied.mInputs));
    }

    private void compare(GTRecipe first, GTRecipe second, boolean secondMatches, boolean firstMatches) {
        if ((!firstMatches && !secondMatches) || reports.size() == LIMIT) return;
        if (!pairs.computeIfAbsent(first, unused -> new HashSet<>()).add(second)) return;
        pairs.computeIfAbsent(second, unused -> new HashSet<>()).add(first);
        String a = output(first);
        String b = output(second);
        if (firstMatches && secondMatches) reports.add(a + " / " + b + "：输入重合");
        else reports.add(secondMatches ? a + " 的供料也能做 " + b : b + " 的供料也能做 " + a);
    }

    void assembly(List<RecipeAssemblyLine> pool, List<RecipeAssemblyLine> priorities) {
        Set<RecipeAssemblyLine> checked = Collections.newSetFromMap(new IdentityHashMap<>());
        for (RecipeAssemblyLine first : priorities) {
            for (RecipeAssemblyLine second : pool) {
                if (reports.size() == LIMIT) return;
                if (first == second || checked.contains(second) || first.mOutput == null || second.mOutput == null) continue;
                if (acceptsOrdered(second, first)) reports.add(first.mOutput.func_82833_r() + " 的供料也能做 "
                    + second.mOutput.func_82833_r() + "（两种数据均可用时）");
                else if (acceptsOrdered(first, second)) reports.add(second.mOutput.func_82833_r() + " 的供料也能做 "
                    + first.mOutput.func_82833_r() + "（两种数据均可用时）");
            }
            checked.add(first);
        }
    }

    private static boolean acceptsOrdered(RecipeAssemblyLine required, RecipeAssemblyLine supplied) {
        if (required.mInputs == null || supplied.mInputs == null || required.mInputs.length > supplied.mInputs.length) return false;
        for (int i = 0; i < required.mInputs.length; i++) {
            ItemStack stack = supplied.mInputs[i];
            if (stack == null || required.mInputs[i] == null) return false;
            ItemStack[] alternatives = required.mOreDictAlt != null && i < required.mOreDictAlt.length
                ? required.mOreDictAlt[i] : null;
            int amount = RecipeAssemblyLine.getMatchedIngredientAmount(stack, required.mInputs[i], alternatives);
            if (amount < 0 || amount > Math.max(1, stack.field_77994_a)) return false;
        }
        if (required.mFluidInputs != null) for (FluidStack fluid : required.mFluidInputs) {
            if (fluid == null) continue;
            long available = 0;
            if (supplied.mFluidInputs != null) for (FluidStack stack : supplied.mFluidInputs) {
                if (stack != null && fluid.isFluidEqual(stack)) available += stack.amount;
            }
            if (available < fluid.amount) return false;
        }
        return true;
    }

    private static String output(GTRecipe recipe) {
        if (recipe.mOutputs != null) for (ItemStack stack : recipe.mOutputs) {
            if (GTUtility.isStackValid(stack)) return stack.func_82833_r();
        }
        if (recipe.mFluidOutputs != null) for (FluidStack fluid : recipe.mFluidOutputs) {
            if (fluid != null) return fluid.getLocalizedName();
        }
        return "无显示产物";
    }
}
