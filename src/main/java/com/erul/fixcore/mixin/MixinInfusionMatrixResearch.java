package com.erul.fixcore.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "com.Nxer.TwistSpaceTechnology.common.machine.GT_TileEntity_IndustrialMagicMatrix", remap = false)
abstract class MixinInfusionMatrixResearch {
    @Inject(method = "isResearchComplete", at = @At("HEAD"), cancellable = true)
    private void erul$allowEmptyResearch(String key, CallbackInfoReturnable<Boolean> result) {
        if ("".equals(key)) result.setReturnValue(true);
    }
}
