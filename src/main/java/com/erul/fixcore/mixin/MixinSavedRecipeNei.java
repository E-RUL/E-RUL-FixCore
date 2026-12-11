package com.erul.fixcore.mixin;

import com.erul.fixcore.editor.EditorClient;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gregtech.api.recipe.RecipeCategory;
import gregtech.api.util.GTRecipe;
import gregtech.nei.GTNEIDefaultHandler;
import java.util.Collection;
import java.util.stream.Stream;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = GTNEIDefaultHandler.class, remap = false)
abstract class MixinSavedRecipeNei {
    @Shadow @Final protected RecipeCategory recipeCategory;

    @WrapOperation(method = "getCache", at = @At(value = "INVOKE", ordinal = 1,
        target = "Ljava/util/Collection;stream()Ljava/util/stream/Stream;"))
    private Stream<GTRecipe> erul$showSavedRecipes(Collection<GTRecipe> rows, Operation<Stream<GTRecipe>> original) {
        return original.call(EditorClient.neiRecipes(recipeCategory, rows));
    }
}
