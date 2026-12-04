package com.erul.fixcore.mixin;

import com.erul.fixcore.editor.EyeOfHarmonyConditions;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import gregtech.api.recipe.check.CheckRecipeResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import tectech.recipe.EyeOfHarmonyRecipe;

@Pseudo
@Mixin(targets = "tectech.thing.metaTileEntity.multi.MTEEyeOfHarmony", remap = false)
abstract class MixinEyeOfHarmonyConditions {
    private static final String PROCESS =
        "processRecipe(Ltectech/recipe/EyeOfHarmonyRecipe;)Lgregtech/api/recipe/check/CheckRecipeResult;";
    private static final String COMPRESSION = "Ltectech/recipe/EyeOfHarmonyRecipe;getSpacetimeCasingTierRequired()J";

    @Shadow private int timeAccelerationFieldMetadata;
    @Shadow private int stabilisationFieldMetadata;

    // The fourth getter call supplies the baseline for the native time calculation.
    @ModifyExpressionValue(method = PROCESS, at = {
        @At(value = "INVOKE", target = COMPRESSION, ordinal = 0),
        @At(value = "INVOKE", target = COMPRESSION, ordinal = 1),
        @At(value = "INVOKE", target = COMPRESSION, ordinal = 2)
    }, require = 3)
    private long erulfixcore$compressionRequirement(long original, EyeOfHarmonyRecipe recipe) {
        return EyeOfHarmonyConditions.compression(recipe, original);
    }

    // Check added requirements before the machine moves astral arrays out of its input bus.
    @Inject(method = PROCESS, at = @At("HEAD"), cancellable = true)
    private void erulfixcore$checkFieldTiers(EyeOfHarmonyRecipe recipe, CallbackInfoReturnable<CheckRecipeResult> callback) {
        CheckRecipeResult unmet = EyeOfHarmonyConditions.additionalCheck(recipe, timeAccelerationFieldMetadata,
            stabilisationFieldMetadata);
        if (unmet != null) callback.setReturnValue(unmet);
    }
}
