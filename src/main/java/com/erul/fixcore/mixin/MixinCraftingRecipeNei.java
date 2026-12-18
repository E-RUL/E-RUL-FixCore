package com.erul.fixcore.mixin;

import codechicken.nei.recipe.ShapedRecipeHandler;
import com.erul.fixcore.editor.EditorClient;
import java.util.List;
import net.minecraft.item.crafting.IRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ShapedRecipeHandler.class, remap = false)
abstract class MixinCraftingRecipeNei {
    @Inject(method = "getCraftingRecipesSnapshot", at = @At("RETURN"), cancellable = true)
    private static void erul$preview(CallbackInfoReturnable<List<IRecipe>> callback) {
        callback.setReturnValue(EditorClient.neiCrafting(callback.getReturnValue()));
    }
}
