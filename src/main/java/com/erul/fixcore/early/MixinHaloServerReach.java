/*
 * Adapted from TenkeiTech 1.1.7 for E-RUL Halo.
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.erul.fixcore.early;

import com.erul.fixcore.halo.Halo;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.management.ItemInWorldManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=ItemInWorldManager.class, remap=false, priority=1100)
abstract class MixinHaloServerReach {
    @Shadow public EntityPlayerMP field_73090_b;

    @Inject(method="getBlockReachDistance()D", at=@At("HEAD"), cancellable=true, require=1)
    private void erul$blockReach(CallbackInfoReturnable<Double> result) {
        double reach = Halo.blockReach(field_73090_b, 0);
        if (reach > 0) result.setReturnValue(reach);
    }
}
