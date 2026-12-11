package com.erul.fixcore.editor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import net.glease.tc4tweak.api.infusionrecipe.EnhancedInfusionRecipe;
import net.glease.tc4tweak.api.infusionrecipe.RecipeIngredient;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.api.aspects.AspectList;
import thaumcraft.api.crafting.InfusionRecipe;
import thaumcraft.api.research.ResearchCategories;

final class InfusionDraft {
    ItemStack center;
    ItemStack output;
    final List<ItemStack> ring = new ArrayList<>();
    AspectList aspects = new AspectList();
    int risk;
    String research = "";

    static boolean supports(InfusionRecipe recipe) {
        Class<?> type = recipe.getClass();
        return (type == InfusionRecipe.class || type == EnhancedInfusionRecipe.class)
            && recipe.getRecipeInput() != null && recipe.getRecipeOutput() instanceof ItemStack
            && recipe.getComponents() != null;
    }

    static InfusionDraft read(InfusionRecipe recipe) {
        InfusionDraft value = new InfusionDraft();
        value.center = one(recipe.getRecipeInput());
        value.output = one((ItemStack) recipe.getRecipeOutput());
        for (ItemStack component : recipe.getComponents()) value.ring.add(one(component));
        value.aspects = recipe.getAspects().copy();
        value.risk = recipe.getInstability();
        value.research = recipe.getResearch();
        return value;
    }

    InfusionRecipe build(InfusionRecipe original) {
        if (center == null || output == null) throw new IllegalArgumentException("请放入中心材料和产物");
        if (risk < 0) throw new IllegalArgumentException("风险值须为非负整数");
        if (!research.isEmpty() && ResearchCategories.getResearch(research) == null) {
            throw new IllegalArgumentException("找不到研究 " + research);
        }
        long total = 0;
        for (int amount : aspects.aspects.values()) {
            if (amount <= 0) throw new IllegalArgumentException("源质量须为正整数");
            total += amount;
        }
        if (total > Integer.MAX_VALUE) throw new IllegalArgumentException("源质总量超出范围");
        if (original instanceof EnhancedInfusionRecipe) {
            EnhancedInfusionRecipe enhanced = (EnhancedInfusionRecipe) original;
            List<RecipeIngredient> ingredients = new ArrayList<>();
            ItemStack[] old = original.getComponents();
            for (int i = 0; i < ring.size(); i++) {
                ItemStack stack = ring.get(i);
                if (stack == null) continue;
                ingredients.add(i < old.length && same(stack, old[i])
                    ? enhanced.getComponentsExt().get(i) : RecipeIngredient.item(true, one(stack)));
            }
            RecipeIngredient main = same(center, original.getRecipeInput()) ? enhanced.getCentral()
                : RecipeIngredient.item(true, one(center));
            return new EditedInfusion(research, one(output), risk, aspects.copy(), main, ingredients);
        }
        ItemStack[] components = ring.stream().filter(Objects::nonNull).map(InfusionDraft::one)
            .toArray(ItemStack[]::new);
        return new InfusionRecipe(research, one(output), risk, aspects.copy(), one(center), components);
    }

    static ItemStack one(ItemStack stack) {
        if (stack == null) return null;
        ItemStack copy = stack.func_77946_l();
        copy.field_77994_a = 1;
        return copy;
    }

    private static boolean same(ItemStack first, ItemStack second) {
        return first != null && second != null && first.func_77969_a(second)
            && ItemStack.func_77970_a(first, second);
    }

    NBTTagCompound toTag() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.func_74782_a("center", RecipeDraft.writeItems(Collections.singletonList(center)));
        tag.func_74782_a("output", RecipeDraft.writeItems(Collections.singletonList(one(output))));
        NBTTagList rows = new NBTTagList();
        // Empty positions keep untouched alternative ingredients tied to their original slots.
        for (ItemStack stack : ring) {
            NBTTagCompound row = new NBTTagCompound();
            row.func_74782_a("stack", RecipeDraft.writeItems(Collections.singletonList(stack)));
            rows.func_74742_a(row);
        }
        tag.func_74782_a("ring", rows);
        NBTTagCompound essentia = new NBTTagCompound();
        aspects.writeToNBT(essentia);
        tag.func_74782_a("aspects", essentia);
        tag.func_74768_a("risk", risk);
        tag.func_74778_a("research", research);
        return tag;
    }

    static InfusionDraft fromTag(NBTTagCompound tag) {
        InfusionDraft value = new InfusionDraft();
        value.center = one(readStack(tag, "center"));
        value.output = one(readStack(tag, "output"));
        NBTTagList rows = tag.func_150295_c("ring", 10);
        for (int i = 0; i < rows.func_74745_c(); i++) {
            value.ring.add(one(readStack(rows.func_150305_b(i), "stack")));
        }
        NBTTagList aspects = tag.func_74775_l("aspects").func_150295_c("Aspects", 10);
        for (int i = 0; i < aspects.func_74745_c(); i++) {
            NBTTagCompound entry = aspects.func_150305_b(i);
            String key = entry.func_74779_i("key");
            Aspect aspect = Aspect.getAspect(key);
            if (aspect == null) throw new IllegalArgumentException("找不到源质 " + key);
            value.aspects.add(aspect, entry.func_74762_e("amount"));
        }
        value.risk = tag.func_74762_e("risk");
        value.research = tag.func_74779_i("research");
        return value;
    }

    private static ItemStack readStack(NBTTagCompound owner, String key) {
        List<ItemStack> stacks = new ArrayList<>();
        RecipeDraft.readItems(owner.func_150295_c(key, 10), stacks);
        return stacks.isEmpty() ? null : stacks.get(0);
    }

    private static final class EditedInfusion extends EnhancedInfusionRecipe {
        EditedInfusion(String research, ItemStack output, int risk, AspectList aspects, RecipeIngredient center,
            List<RecipeIngredient> ring) {
            super(research, output, risk, aspects, center, ring);
        }
    }
}
