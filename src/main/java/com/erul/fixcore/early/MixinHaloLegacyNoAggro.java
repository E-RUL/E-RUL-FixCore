/*
 * Adapted from TenkeiTech 1.1.7 for E-RUL Halo.
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.erul.fixcore.early;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;

import org.spongepowered.asm.mixin.Mixin;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.erul.fixcore.halo.HaloHooks;

@Mixin(value=EntityCreature.class, remap=false)
public abstract class MixinHaloLegacyNoAggro {

    @Inject(method = "func_70784_b", at = @At("HEAD"), cancellable = true)
    private void erul$target(Entity target, CallbackInfo ci) {
        if (HaloHooks.hidden(target)) ci.cancel();
    }

    // TT can redirect the vanilla field write. Filter the search result before either writer runs.
    @ModifyExpressionValue(method="func_70626_be", require=1,
        at=@At(value="INVOKE", target="Lnet/minecraft/entity/EntityCreature;func_70782_k()Lnet/minecraft/entity/Entity;"))
    private Entity erul$legacyTarget(Entity target) {
        return HaloHooks.hidden(target) ? null : target;
    }
}
