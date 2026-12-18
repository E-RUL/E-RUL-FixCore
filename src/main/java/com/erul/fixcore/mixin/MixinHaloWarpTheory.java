/*
 * Adapted from TenkeiTech 1.1.7 for E-RUL Halo.
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.erul.fixcore.mixin;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.erul.fixcore.halo.HaloHooks;

import shukaro.warptheory.handlers.IWarpEvent;

@Pseudo
@Mixin(targets = "shukaro.warptheory.handlers.WarpEventHandler", remap = false)
public abstract class MixinHaloWarpTheory {

    @WrapOperation(
        method = "livingUpdate",
        at = @At(
            value = "INVOKE",
            target = "Lshukaro/warptheory/handlers/IWarpEvent;doEvent(Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;)Z"),
        require = 1)
    private boolean erul$suppressWarp(IWarpEvent event, World world, EntityPlayer player,
        Operation<Boolean> original) {
        // The event has already been dequeued, so suppressed effects cannot accumulate for later replay.
        if (HaloHooks.suppressWarp(player)) return false;
        return original.call(event, world, player);
    }
}
