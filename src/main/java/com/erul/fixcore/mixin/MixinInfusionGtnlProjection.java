package com.erul.fixcore.mixin;

import com.erul.fixcore.editor.GtnlInfusionProjection;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import com.science.gtnl.common.recipe.thaumcraft.TCRecipeTools;
import com.science.gtnl.common.recipe.thaumcraft.TCRecipeTools.InfusionCraftingRecipe;
import com.science.gtnl.utils.recipes.RecipeBuilder;
import gregtech.api.recipe.RecipeMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "com.science.gtnl.common.recipe.gtnl.InfusionCraftingRecipes", remap = false)
abstract class MixinInfusionGtnlProjection {
    @WrapMethod(method = "loadRecipes")
    private void erul$track(Operation<Void> original) {
        GtnlInfusionProjection.convert(() -> original.call());
    }

    @Redirect(method = "loadRecipes", at = @At(value = "FIELD",
        target = "Lcom/science/gtnl/common/recipe/thaumcraft/TCRecipeTools;ICR:Lit/unimi/dsi/fastutil/objects/ObjectArrayList;"))
    private ObjectArrayList<InfusionCraftingRecipe> erul$entries() {
        return GtnlInfusionProjection.entries(TCRecipeTools.ICR);
    }

    @Redirect(method = "loadRecipes", at = @At(value = "INVOKE",
        target = "Lcom/science/gtnl/utils/recipes/RecipeBuilder;addTo(Lgregtech/api/recipe/RecipeMap;)Lcom/science/gtnl/utils/recipes/RecipeBuilder;"))
    private RecipeBuilder erul$register(RecipeBuilder builder, RecipeMap<?> target, @Local InfusionCraftingRecipe row) {
        return GtnlInfusionProjection.register(builder, target, row);
    }
}
