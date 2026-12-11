package com.erul.fixcore.mixin;

import com.erul.fixcore.editor.InfusionProjections;
import gregtech.api.interfaces.IRecipeMap;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTRecipeBuilder;
import java.util.Collection;
import java.util.Collections;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "com.Nxer.TwistSpaceTechnology.recipe.machineRecipe.expanded.IndustrialMagicMatrixRecipePool",
    remap = false)
abstract class MixinInfusionMatrixProjection {
    private static final String ADD = "Lgregtech/api/util/GTRecipeBuilder;addTo(Lgregtech/api/interfaces/IRecipeMap;)"
        + "Ljava/util/Collection;";

    @ModifyConstant(method = "loadRecipes", constant = @Constant(intValue = 0, ordinal = 0))
    private int erul$startAtNewRecipes(int index) { return InfusionProjections.matrixStart(index); }

    @Redirect(method = "loadRecipes", at = @At(value = "INVOKE", target = ADD, ordinal = 0))
    private Collection<GTRecipe> erul$register(GTRecipeBuilder builder, IRecipeMap map) {
        return InfusionProjections.matrixRegister(builder, map);
    }

    @Redirect(method = "loadRecipes", at = @At(value = "INVOKE", target = ADD, ordinal = 1))
    private Collection<GTRecipe> erul$skipAssemblerDuringReplay(GTRecipeBuilder builder, IRecipeMap map) {
        return InfusionProjections.replaying() ? Collections.emptyList() : builder.addTo(map);
    }
}
