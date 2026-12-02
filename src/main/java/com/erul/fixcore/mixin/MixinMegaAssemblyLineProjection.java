package com.erul.fixcore.mixin;

import com.erul.fixcore.editor.AssemblyLineProjection;
import gregtech.api.interfaces.IRecipeMap;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTRecipe.RecipeAssemblyLine;
import gregtech.api.util.GTRecipeBuilder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "com.Nxer.TwistSpaceTechnology.recipe.machineRecipe.expanded.AssemblyLineWithoutResearchRecipePool",
    remap = false)
abstract class MixinMegaAssemblyLineProjection {
    @Shadow public static void loadSpecialRecipes() { throw new AssertionError(); }

    @Redirect(method = "loadRecipes", at = @At(value = "INVOKE",
        target = "Ljava/util/ArrayList;iterator()Ljava/util/Iterator;"))
    private static Iterator<RecipeAssemblyLine> erul$trackSources(ArrayList<RecipeAssemblyLine> recipes) {
        return AssemblyLineProjection.MEGA.track(recipes);
    }

    @Redirect(method = "loadRecipes", at = @At(value = "INVOKE",
        target = "Lgregtech/api/util/GTRecipeBuilder;addTo(Lgregtech/api/interfaces/IRecipeMap;)Ljava/util/Collection;"))
    private static Collection<GTRecipe> erul$register(GTRecipeBuilder builder, IRecipeMap target) {
        return AssemblyLineProjection.MEGA.register(builder, target);
    }

    @Redirect(method = "loadRecipes", at = @At(value = "INVOKE",
        target = "Lcom/Nxer/TwistSpaceTechnology/recipe/machineRecipe/expanded/AssemblyLineWithoutResearchRecipePool;loadSpecialRecipes()V"))
    private static void erul$loadSpecialRecipes() {
        if (!AssemblyLineProjection.MEGA.replaying()) loadSpecialRecipes();
    }
}
