package com.erul.fixcore.mixin;

import com.erul.fixcore.nac.NacUpgrades;
import gregtech.common.tileentities.machines.multi.nanochip.*;
import gregtech.common.tileentities.machines.multi.nanochip.modules.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(value=MTEBoardProcessorModule.class,remap=false)
abstract class MixinNacBath {
    // GT converts part of a bath to waste every 1000 items. Keep its fill penalty.
    @ModifyConstant(method="endRecipeProcessing",constant=@Constant(doubleValue=100.0D),require=1)
    private double erul$waste(double base) {
        return NacUpgrades.scale((MTEBoardProcessorModule)(Object)this,(int)base,true);
    }
}
