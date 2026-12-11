package com.erul.fixcore.mixin;

import com.erul.fixcore.editor.EyeOfHarmonyConditions;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import gregtech.nei.RecipeDisplayInfo;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import tectech.recipe.EyeOfHarmonyRecipe;

@Pseudo
@Mixin(targets = "tectech.recipe.EyeOfHarmonyFrontend$EyeOfHarmonySpecialValueFormatter", remap = false)
abstract class MixinEyeOfHarmonyNeiConditions {
    @ModifyExpressionValue(method = "format", at = @At(value = "INVOKE", target =
        "Ltectech/recipe/EyeOfHarmonyRecipe;getSpacetimeCasingTierRequired()J"))
    private long erulfixcore$showCompressionRequirement(long original, RecipeDisplayInfo display) {
        return EyeOfHarmonyConditions.neiCompression((EyeOfHarmonyRecipe) display.recipe.mSpecialItems, original);
    }

    @Inject(method = "format", at = @At("RETURN"))
    private void erulfixcore$showAdditionalFields(RecipeDisplayInfo display, CallbackInfoReturnable<List<String>> callback) {
        EyeOfHarmonyConditions.addNeiLines((EyeOfHarmonyRecipe) display.recipe.mSpecialItems, callback.getReturnValue());
    }
}
