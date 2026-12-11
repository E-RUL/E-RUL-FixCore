package com.erul.fixcore.mixin;

import com.erul.fixcore.editor.EditorClient;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.gtnewhorizons.aspectrecipeindex.nei.InfusionRecipeHandler", remap = false)
abstract class MixinInfusionNeiSavedRecipes {
    @ModifyExpressionValue(method = { "loadCraftingRecipes(Ljava/lang/String;[Ljava/lang/Object;)V",
        "loadCraftingRecipes(Lnet/minecraft/item/ItemStack;)V", "loadUsageRecipes(Lnet/minecraft/item/ItemStack;)V" },
        at = @At(value = "INVOKE", target = "Lthaumcraft/api/ThaumcraftApi;getCraftingRecipes()Ljava/util/List;"))
    private List<Object> erul$showSavedInfusions(List<Object> recipes) {
        return EditorClient.neiInfusions(recipes);
    }
}
