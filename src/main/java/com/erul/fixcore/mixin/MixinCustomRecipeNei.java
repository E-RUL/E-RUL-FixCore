package com.erul.fixcore.mixin;

import com.erul.fixcore.editor.CustomRecipeNei;
import gregtech.api.recipe.RecipeMapFrontend;
import gregtech.nei.RecipeDisplayInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RecipeMapFrontend.class, remap = false)
abstract class MixinCustomRecipeNei {
    @Inject(method = "drawSpecialInfo", at = @At("HEAD"))
    private void erulfixcore$drawCustomConditions(RecipeDisplayInfo display, CallbackInfo callback) {
        CustomRecipeNei.drawConditions(display);
    }
}
