package com.erul.fixcore.mixin;

import com.erul.fixcore.editor.CropBreedingOverrides;
import com.gtnewhorizon.cropsnh.api.ICropCard;
import com.gtnewhorizon.cropsnh.api.ICropMutation;
import com.gtnewhorizon.cropsnh.farming.registries.MutationRegistry;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Collection;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.gtnewhorizon.cropsnh.tileentity.singleblock.MTECropBreeder", remap = false)
abstract class MixinCropBreederMutations {
    @WrapOperation(method = "checkRecipe(Z)I", at = @At(value = "INVOKE", target =
        "Lcom/gtnewhorizon/cropsnh/farming/registries/MutationRegistry;getPossibleDeterministicMutations(Ljava/util/Collection;)Ljava/util/List;"),
        require = 1)
    private List<ICropMutation> erulfixcore$editedMutations(MutationRegistry registry, Collection<ICropCard> crops,
        Operation<List<ICropMutation>> lookup) {
        return CropBreedingOverrides.machineMutations(crops, lookup.call(registry, crops));
    }
}
