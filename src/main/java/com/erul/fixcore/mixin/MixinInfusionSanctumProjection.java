package com.erul.fixcore.mixin;

import com.erul.fixcore.editor.InfusionProjections;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gregtech.api.interfaces.IRecipeMap;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTRecipeBuilder;
import java.util.Collection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import thaumcraft.api.crafting.InfusionRecipe;

@Mixin(targets = "com.newmaa.othtech.recipe.AbstractSanctumRecipes", remap = false)
abstract class MixinInfusionSanctumProjection {
    @WrapMethod(method = "addInfusionRecipe")
    private void erul$track(InfusionRecipe source, Operation<Void> convert) {
        InfusionProjections.sanctumSource(source);
        try {
            convert.call(source);
        } finally {
            InfusionProjections.sanctumSource(null);
        }
    }

    @Redirect(method = {"addBuilder", "addBuilderWithMetadata", "addCraftBuilderWithDynamicInfusionOutput"},
        at = @At(value = "INVOKE", target = "Lgregtech/api/util/GTRecipeBuilder;addTo("
            + "Lgregtech/api/interfaces/IRecipeMap;)Ljava/util/Collection;"))
    private static Collection<GTRecipe> erul$register(GTRecipeBuilder builder, IRecipeMap map) {
        return InfusionProjections.sanctumRegister(builder, map);
    }
}
