/*
 * Adapted from TenkeiTech 1.1.7 for E-RUL Halo.
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.erul.fixcore.mixin;

import com.erul.fixcore.halo.HaloAcceleration;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.api.metatileentity.implementations.MTEExtendedPowerMultiBlockBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value={MTEMultiBlockBase.class, MTEExtendedPowerMultiBlockBase.class}, remap=false)
abstract class MixinHaloMultiEnergy {
    @Inject(method="drainEnergyInput(J)Z", at=@At("HEAD"), cancellable=true)
    private void erul$completion(long energy, CallbackInfoReturnable<Boolean> result) {
        if (HaloAcceleration.isCompleting((IMetaTileEntity) (Object) this)) result.setReturnValue(true);
    }
}
