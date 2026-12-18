/*
 * Adapted from TenkeiTech 1.1.7 for E-RUL Halo.
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.erul.fixcore.early;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.erul.fixcore.halo.HaloHooks;

@Mixin(value=EntityLiving.class, remap=false)
public abstract class MixinHaloNoAggro {

    @Inject(method = "func_70624_b", at = @At("HEAD"), cancellable = true)
    private void erul$target(EntityLivingBase target, CallbackInfo ci) {
        if (HaloHooks.hidden(target)) ci.cancel();
    }
}
