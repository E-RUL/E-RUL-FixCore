/*
 * Adapted from TenkeiTech 1.1.7 for E-RUL Halo.
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.erul.fixcore.early;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value=EntityLivingBase.class, remap=false)
public interface HaloLivingAccess {
    @Accessor("field_70729_aU") boolean erul$isDead();
    @Accessor("field_70729_aU") void erul$setDead(boolean dead);
    @Accessor("field_70718_bc") void erul$setRecentlyHit(int ticks);
    @Accessor("field_70717_bb") void erul$setAttacker(EntityPlayer player);
    @Invoker("func_146066_aG") boolean erul$canDropLoot();
    @Invoker("func_70628_a") void erul$dropItems(boolean recentlyHit, int looting);
    @Invoker("func_82160_b") void erul$dropEquipment(boolean recentlyHit, int looting);
    @Invoker("func_70600_l") void erul$dropRare(int bonus);
}
