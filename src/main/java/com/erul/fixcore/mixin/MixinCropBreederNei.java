package com.erul.fixcore.mixin;

import com.erul.fixcore.editor.CropBreedingOverrides;
import com.gtnewhorizon.cropsnh.api.ICropMutation;
import com.gtnewhorizon.cropsnh.farming.registries.MutationRegistry;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Collection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.gtnewhorizon.cropsnh.loaders.gtrecipes.CropBreederFakeRecipeLoader", remap = false)
abstract class MixinCropBreederNei {
    @WrapOperation(method = "postInit()V", at = @At(value = "INVOKE", target =
        "Lcom/gtnewhorizon/cropsnh/farming/registries/MutationRegistry;getDeterministicMutations()Ljava/util/Collection;"),
        require = 1)
    private static Collection<ICropMutation> erulfixcore$editedPreviews(MutationRegistry registry,
        Operation<Collection<ICropMutation>> originals) {
        return CropBreedingOverrides.neiMutations(originals.call(registry));
    }
}
