package com.erul.fixcore.mixin;

import com.erul.fixcore.editor.RecipeInputUpdate;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTRecipe.RecipeItemInput;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = GTRecipe.class, remap = false)
abstract class MixinRecipeInputUpdate implements RecipeInputUpdate {
    @Shadow private ItemStack[] inputsAtCacheTime;
    @Shadow private RecipeItemInput[] mergedInputCache;
    @Shadow public abstract GTRecipe setInputs(ItemStack... inputs);

    @Override
    public synchronized void erul$replaceInputs(ItemStack[] inputs) {
        setInputs(inputs);
        mergedInputCache = null;
        inputsAtCacheTime = null;
    }
}
