package com.erul.fixcore.editor;

import net.minecraft.item.ItemStack;

/** Updates registered recipes without leaving GregTech's combined-input cache attached to the old array. */
public interface RecipeInputUpdate {
    void erul$replaceInputs(ItemStack[] inputs);
}
