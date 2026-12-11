package com.erul.fixcore.mixin;

import appeng.api.storage.data.IAEStack;
import appeng.crafting.fast.CraftingJobFast;
import it.unimi.dsi.fastutil.objects.AbstractObject2LongMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = CraftingJobFast.class, remap = false)
public interface CreativeFastJobAccess {
    @Accessor("missingIngredients")
    AbstractObject2LongMap<IAEStack<?>> erul$getMissingIngredients();
}
