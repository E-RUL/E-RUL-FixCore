package com.erul.fixcore.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Anchor for the inherited AE2 methods that Apeiron expects Infinity Cell to declare. */
@Pseudo
@Mixin(targets = InfinityCellCompatibility.TARGET, priority = 2000, remap = false)
abstract class MixinInfinityCellCompatibility {}
