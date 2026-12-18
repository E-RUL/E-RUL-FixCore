/*
 * Adapted from TenkeiTech 1.1.7 for E-RUL Halo.
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.erul.fixcore.early;

import com.erul.fixcore.halo.Halo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=PlayerControllerMP.class, remap=false, priority=1100)
abstract class MixinHaloBlockReach {
    @Inject(method="func_78757_d()F", at=@At("HEAD"), cancellable=true, require=1)
    private void erul$blockReach(CallbackInfoReturnable<Float> result) {
        float reach = (float) Halo.blockReach(Minecraft.func_71410_x().field_71439_g, 0);
        if (reach > 0) result.setReturnValue(reach);
    }
}
