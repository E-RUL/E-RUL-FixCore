package com.erul.fixcore.mixin;

import com.erul.fixcore.editor.GtnlInfusionProjection;
import com.llamalad7.mixinextras.sugar.Local;
import com.science.gtnl.common.recipe.thaumcraft.TCRecipeTools;
import com.science.gtnl.common.recipe.thaumcraft.TCRecipeTools.InfusionCraftingRecipe;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import thaumcraft.api.ThaumcraftApi;
import thaumcraft.api.crafting.InfusionRecipe;

@Mixin(targets = "com.science.gtnl.common.recipe.thaumcraft.TCRecipeTools", remap = false)
abstract class MixinInfusionGtnlSources {
    private static final String CONVERT = "getInfusionCraftingRecipe()V";

    @Redirect(method = CONVERT, at = @At(value = "INVOKE",
        target = "Lthaumcraft/api/ThaumcraftApi;getCraftingRecipes()Ljava/util/List;"))
    private static List<Object> erul$recipes() {
        return GtnlInfusionProjection.recipes(ThaumcraftApi.getCraftingRecipes());
    }

    @Redirect(method = CONVERT, at = @At(value = "FIELD",
        target = "Lcom/science/gtnl/common/recipe/thaumcraft/TCRecipeTools;ICR:Lit/unimi/dsi/fastutil/objects/ObjectArrayList;"))
    private static ObjectArrayList<InfusionCraftingRecipe> erul$entries() {
        return GtnlInfusionProjection.entries(TCRecipeTools.ICR);
    }

    @Redirect(method = CONVERT, at = @At(value = "INVOKE",
        target = "Lit/unimi/dsi/fastutil/objects/ObjectArrayList;add(Ljava/lang/Object;)Z"))
    private static boolean erul$remember(ObjectArrayList<InfusionCraftingRecipe> entries, Object converted,
        @Local InfusionRecipe original) {
        InfusionCraftingRecipe row = (InfusionCraftingRecipe) converted;
        GtnlInfusionProjection.remember(original, row);
        return entries.add(row);
    }
}
