/*
 * Adapted from TenkeiTech 1.1.7 for E-RUL Halo.
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.erul.fixcore.mixin;

import com.erul.fixcore.halo.HaloAcceleration;
import ggfab.mte.MTEAdvAssLine;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=MTEAdvAssLine.class, remap=false)
abstract class MixinHaloAssembly implements HaloAcceleration.Assembly {
    @Shadow private boolean stuck;

    @Override public boolean erul$isBlocked() { return stuck; }

    @Inject(method="onRunningTick", cancellable=true,
        at=@At(value="FIELD", target="Lggfab/mte/MTEAdvAssLine;baseEUt:J", ordinal=0))
    private void erul$additionalEnergy(ItemStack stack, CallbackInfoReturnable<Boolean> result) {
        if (HaloAcceleration.isUpdating((IMetaTileEntity) (Object) this)) result.setReturnValue(true);
    }
}
