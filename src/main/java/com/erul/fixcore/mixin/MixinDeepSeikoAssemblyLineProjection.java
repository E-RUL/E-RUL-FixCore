package com.erul.fixcore.mixin;

import com.erul.fixcore.editor.AssemblyLineProjection;
import gregtech.api.interfaces.IRecipeMap;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTRecipeBuilder;
import java.util.Collection;
import java.util.Iterator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.newmaa.othtech.recipe.RecipesDeepSeiko", remap = false)
abstract class MixinDeepSeikoAssemblyLineProjection {
    @org.spongepowered.asm.mixin.Unique private static java.util.Set<gregtech.api.objects.GTItemStack> erul$special;
    @org.spongepowered.asm.mixin.injection.ModifyArg(method = "loadAssemblyLineRecipes",
        at = @At(value = "INVOKE", target = "Lcom/newmaa/othtech/recipe/RecipesDeepSeiko;copyVisualAssemblyLine(Ljava/util/Set;)I"), index = 0)
    private static java.util.Set<gregtech.api.objects.GTItemStack> erul$capture(java.util.Set<gregtech.api.objects.GTItemStack> special) {
        erul$special = new java.util.HashSet<>(special);
        return special;
    }

    @Shadow private static int copyVisualAssemblyLine(java.util.Set<gregtech.api.objects.GTItemStack> special) { throw new AssertionError(); }

    @Inject(method = "loadAssemblyLineRecipes", at = @At("HEAD"), cancellable = true)
    private static void erul$replaySelected(CallbackInfo ci) {
        if (!AssemblyLineProjection.DEEP_SEIKO.replaying()) return;
        if (erul$special == null) throw new IllegalStateException("Deep Seiko recipes not initialized");
        copyVisualAssemblyLine(new java.util.HashSet<>(erul$special));
        ci.cancel();
    }

    @Redirect(method = "copyVisualAssemblyLine", at = @At(value = "INVOKE",
        target = "Ljava/util/Collection;iterator()Ljava/util/Iterator;"))
    private static Iterator<GTRecipe> erul$trackSources(Collection<GTRecipe> recipes) {
        return AssemblyLineProjection.DEEP_SEIKO.track(recipes);
    }

    @Redirect(method = "copyVisualAssemblyLine", at = @At(value = "INVOKE",
        target = "Lgregtech/api/util/GTRecipeBuilder;addTo(Lgregtech/api/interfaces/IRecipeMap;)Ljava/util/Collection;"))
    private static Collection<GTRecipe> erul$register(GTRecipeBuilder builder, IRecipeMap target) {
        return AssemblyLineProjection.DEEP_SEIKO.register(builder, target);
    }
}
