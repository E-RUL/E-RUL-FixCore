package com.erul.fixcore.mixin;

import com.erul.fixcore.nac.NacUpgrades;
import gregtech.common.tileentities.machines.multi.nanochip.*;
import gregtech.common.tileentities.machines.multi.nanochip.modules.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(value=MTESuperconductorSplitterModule.class,remap=false)
abstract class MixinNacCoolant {
    @ModifyConstant(method={"validateRecipe","onRunningTick"},constant=@Constant(longValue=1000L),require=2)
    private long erul$coolant(long litres) {
        return NacUpgrades.scale((MTESuperconductorSplitterModule)(Object)this,(int)litres,true);
    }
}
