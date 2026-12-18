/*
 * Adapted from TenkeiTech 1.1.7 for E-RUL Halo.
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.erul.fixcore.mixin;

import com.erul.fixcore.halo.HaloAcceleration;
import org.spongepowered.asm.mixin.Mixin;
import tectech.thing.metaTileEntity.multi.MTEResearchStation;
import tectech.thing.metaTileEntity.multi.base.TTMultiblockBase;

@Mixin(value=MTEResearchStation.class, remap=false)
abstract class MixinHaloResearch extends TTMultiblockBase implements HaloAcceleration.Research {
    protected MixinHaloResearch(int id, String name, String regional) { super(id, name, regional); }

    @Override public void erul$accelerateResearch(int extra) {
        MTEResearchStation station = (MTEResearchStation) (Object) this;
        if (extra <= 0 || eAvailableData <= 0 || station.computationRemaining <= 0) return;
        long reduction = eAvailableData > Long.MAX_VALUE / extra ? Long.MAX_VALUE : eAvailableData * extra;
        station.computationRemaining = Math.max(0, station.computationRemaining - reduction);
    }
}
