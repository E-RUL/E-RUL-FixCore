package com.erul.fixcore.mixin;

import com.erul.fixcore.nac.NacUpgrades;
import gregtech.common.tileentities.machines.multi.nanochip.*;
import gregtech.common.tileentities.machines.multi.nanochip.modules.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import gregtech.api.util.GTRecipe;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=MTEBiologicalCoordinationModule.class,remap=false)
abstract class MixinNacBio {
    @Inject(method="transformRecipe",at=@At("RETURN"),require=1)
    private void erul$medium(GTRecipe source,CallbackInfoReturnable<GTRecipe> ci) {
        GTRecipe copy=ci.getReturnValue();
        if(copy==null || copy==source) return;
        for(int i=0;i<copy.mFluidInputs.length;i++)
            copy.mFluidInputs[i]=NacUpgrades.water((MTEBiologicalCoordinationModule)(Object)this,copy.mFluidInputs[i]);
    }
}
