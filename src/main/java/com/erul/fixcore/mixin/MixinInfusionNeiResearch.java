package com.erul.fixcore.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "com.gtnewhorizons.aspectrecipeindex.util.Util", remap = false)
abstract class MixinInfusionNeiResearch {
    @Inject(method = "shouldShowRecipe", at = @At("HEAD"), cancellable = true)
    private static void erul$showWithoutResearch(String key, CallbackInfoReturnable<Boolean> result) {
        if ("".equals(key)) result.setReturnValue(true);
    }
}
