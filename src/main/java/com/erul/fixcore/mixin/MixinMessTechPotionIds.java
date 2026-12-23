package com.erul.fixcore.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gadomancy registers late. Keep B's fixed IDs out of MessTech's saved-ID and fallback scans. */
@Pseudo
@Mixin(targets = "com.MessTech.common.potion.MTSustenanceEffects", remap = false)
abstract class MixinMessTechPotionIds {
    @Inject(method = "isAvailable(I)Z", at = @At("HEAD"), cancellable = true, require = 1)
    private static void erul$reserveGadomancy(int id, CallbackInfoReturnable<Boolean> callback) {
        if ((id >= 117 && id <= 119) || id == 124 || id == 126) {
            callback.setReturnValue(false);
        }
    }
}
