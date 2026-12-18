/*
 * Adapted from TenkeiTech 1.1.7 for E-RUL Halo.
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.erul.fixcore.early;

import java.util.ArrayList;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value=Entity.class, remap=false)
public interface HaloDropAccess {
    @Accessor("captureDrops") boolean erul$isCapturing();
    @Accessor("captureDrops") void erul$setCapturing(boolean value);
    @Accessor("capturedDrops") ArrayList<EntityItem> erul$getDrops();
}
