/*
 * Adapted from TenkeiTech 1.1.7 for E-RUL Halo.
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.erul.fixcore.halo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.github.vfyjxf.nee.config.NEEConfig;
import com.github.vfyjxf.nee.processor.GregTech5RecipeProcessor;
import com.github.vfyjxf.nee.processor.IRecipeProcessor;
import com.github.vfyjxf.nee.processor.RecipeProcessor;
import com.github.vfyjxf.nee.utils.ItemUtils;

import codechicken.nei.PositionedStack;
import codechicken.nei.item.ItemFluidDisplay;
import codechicken.nei.recipe.IRecipeHandler;
import gregtech.api.enums.CondensateType;
import gregtech.api.recipe.RecipeCategory;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.util.AssemblyLineUtils;
import gregtech.api.util.GTUtility;
import tectech.recipe.TecTechRecipeMaps;

final class HaloRecipes extends GregTech5RecipeProcessor {
    private HaloRecipes() { super(true); }

    static void install() {
        List<IRecipeProcessor> processors = RecipeProcessor.recipeProcessors;
        for (int i = 0; i < processors.size(); i++) {
            IRecipeProcessor processor = processors.get(i);
            if (processor instanceof HaloRecipes) return;
            if (processor instanceof GregTech5RecipeProcessor) {
                processors.add(i, new HaloRecipes());
                return;
            }
        }
        org.apache.logging.log4j.LogManager.getLogger("erulfixcore").warn("全息环未找到 NEI 的 GT 样板处理器");
    }

    static Item markerItem() {
        // Only the machine that understands the marker can supply the registered item.
        return GameRegistry.findItem("tenkeitech", "pattern_catalyst_marker");
    }

    @Override
    public List<PositionedStack> getRecipeInput(IRecipeHandler recipe, int recipeIndex, String identifier) {
        Minecraft minecraft = Minecraft.func_71410_x();
        if (minecraft.field_71439_g == null) return Collections.emptyList();
        Halo.Session session = Halo.session(minecraft.field_71439_g);
        if (session == null) return Collections.emptyList();
        Settings settings = session.settings;
        boolean preserveCircuits = settings.on(Ability.CIRCUIT);
        Item marker = settings.on(Ability.CATALYST) ? markerItem() : null;
        boolean recordCatalysts = marker != null;
        RecipeCategory category = RecipeCategory.ALL_RECIPE_CATEGORIES.get(identifier);
        boolean replaceCondensate = settings.on(Ability.FLUID) && category != null
            && category.recipeMap == TecTechRecipeMaps.condensateAssemblingRecipes;
        boolean filterCutterFluids = settings.on(Ability.CUTTER) && category != null && isCutterRecipeMap(category.recipeMap);
        if (!preserveCircuits && !recordCatalysts && !replaceCondensate && !filterCutterFluids)
            // NEE tries the next registered processor when a processor returns no inputs.
            // Calling super here would still consume the recipe ahead of other integrations.
            return Collections.emptyList();

        List<PositionedStack> recipeInputs = new ArrayList<>();
        for (PositionedStack positionedStack : recipe.getIngredientStacks(recipeIndex)) {
            if (positionedStack == null || positionedStack.item == null) continue;
            if (filterCutterFluids && ItemUtils.getFluidFromDisplayStack(positionedStack.item) != null) continue;

            PositionedStack copy = positionedStack.copy();
            if (replaceCondensate) replaceCondensateWithSource(copy);
            if (copy.item.field_77994_a == 0) {
                if (preserveCircuits && preserveProgrammedCircuit(copy)) {
                    copy.item.field_77994_a = 1;
                } else if (isProgrammedCircuit(copy.item)) {
                    if (NEEConfig.includeNonConsumableIngredients) copy.item.field_77994_a = 1;
                    else continue;
                } else if (recordCatalysts && isAssemblyLineDataStick(copy.item)) {
                    continue;
                } else if (recordCatalysts && ItemUtils.getFluidFromDisplayStack(copy.item) == null
                    && copy.item.func_77973_b() != GameRegistry.findItem("tenkeitech", "universal_wand")
                    && copy.item.func_77973_b() != marker) {
                    replaceWithCatalystMarker(copy, marker);
                } else if (NEEConfig.includeNonConsumableIngredients) {
                    copy.item.field_77994_a = 1;
                } else {
                    continue;
                }
            }
            recipeInputs.add(copy);
        }
        return recipeInputs;
    }

    private static boolean isCutterRecipeMap(gregtech.api.recipe.RecipeMap<?> recipeMap) {
        return recipeMap == RecipeMaps.cutterRecipes || recipeMap == RecipeMaps.cutterFakeRecipes;
    }

    private static void replaceCondensateWithSource(PositionedStack positionedStack) {
        // GT recipe overlays use NEI fluid display items in the fixed RC-2 dependencies.
        FluidStack displayed = ItemUtils.getFluidFromDisplayStack(positionedStack.item);
        if (displayed == null || displayed.getFluid() == null || displayed.amount <= 0) return;

        CondensateType type = CondensateType.getCondensateType(displayed.getFluid());
        if (type == null) return;
        FluidStack source = type.getSourceFluid();
        if (source == null || source.getFluid() == null) return;
        source = source.copy();
        source.amount = displayed.amount;

        ItemStack replacement = ItemFluidDisplay.createStack(source);
        if (replacement == null) return;
        positionedStack.item = replacement;
        positionedStack.items = new ItemStack[] { replacement.func_77946_l() };
    }

    private static void replaceWithCatalystMarker(PositionedStack stack, Item marker) {
        ItemStack normalized = stack.item.func_77946_l();
        normalized.field_77994_a = 1;
        NBTTagCompound payload = new NBTTagCompound();
        payload.func_74768_a("schemaVersion", 1);
        payload.func_74782_a("catalyst", GTUtility.saveItem(normalized));
        NBTTagCompound tag = new NBTTagCompound();
        tag.func_74782_a("tenkeitechCatalystMarker", payload);
        stack.item = new ItemStack(marker, 1);
        stack.item.func_77982_d(tag);
        stack.items = new ItemStack[] { stack.item.func_77946_l() };
    }

    private static boolean preserveProgrammedCircuit(PositionedStack positionedStack) {
        if (!isProgrammedCircuit(positionedStack.item)) return false;

        positionedStack.item.field_77994_a = Math.max(1, positionedStack.item.field_77994_a);
        if (positionedStack.items != null) {
            for (ItemStack permutation : positionedStack.items) {
                if (isProgrammedCircuit(permutation)) {
                    permutation.field_77994_a = Math.max(1, permutation.field_77994_a);
                }
            }
        }
        return true;
    }

    private static boolean isProgrammedCircuit(ItemStack stack) {
        return stack != null && GTUtility.isAnyIntegratedCircuit(stack);
    }

    private static boolean isAssemblyLineDataStick(ItemStack stack) {
        if (stack == null || stack.func_77973_b() == null) return false;
        ItemStack identity = stack.func_77946_l();
        identity.field_77994_a = 1;
        return AssemblyLineUtils.isItemDataStick(identity);
    }
}
