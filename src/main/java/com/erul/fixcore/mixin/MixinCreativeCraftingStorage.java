package com.erul.fixcore.mixin;

import appeng.api.config.Actionable;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.storage.data.IAEStack;
import appeng.me.cache.CraftingGridCache;
import com.erul.fixcore.ae.CreativeCraftingOrder.ReplenishmentSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CraftingGridCache.class, remap = false)
public abstract class MixinCreativeCraftingStorage {
    @Inject(method = "injectItems", at = @At("HEAD"), cancellable = true)
    private void erul$routeReplenishmentToStorage(IAEStack<?> input, Actionable action, BaseActionSource source,
        CallbackInfoReturnable<IAEStack<?>> cir) {
        // Leave this insertion for ME storage instead of filling another order already running on a CPU.
        if (source instanceof ReplenishmentSource) cir.setReturnValue(input);
    }
}
