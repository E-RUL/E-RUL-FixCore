package com.erul.fixcore.mixin;

import com.erul.fixcore.nac.NacUpgrades;
import gregtech.common.tileentities.machines.multi.nanochip.*;
import gregtech.common.tileentities.machines.multi.nanochip.modules.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import net.minecraftforge.fluids.FluidStack;

@Mixin(value=MTEOpticalOrganizerModule.class,remap=false)
abstract class MixinNacOptics {
    @ModifyArg(method="runMachine",at=@At(value="INVOKE",target=
        "Lgregtech/common/tileentities/machines/multi/nanochip/modules/MTEOpticalOrganizerModule;depleteInput(Lnet/minecraftforge/fluids/FluidStack;)Z"),index=0,require=2)
    private FluidStack erul$consume(FluidStack water) {
        return NacUpgrades.water((MTEOpticalOrganizerModule)(Object)this,water);
    }
    @ModifyArg(method="lambda$validateRecipe$0",at=@At(value="INVOKE",target=
        "Lgregtech/common/tileentities/machines/multi/nanochip/modules/MTEOpticalOrganizerModule;drain(Lgregtech/api/metatileentity/implementations/MTEHatch;Lnet/minecraftforge/fluids/FluidStack;Z)Z"),index=1,require=1)
    private FluidStack erul$check(FluidStack water) {
        return NacUpgrades.water((MTEOpticalOrganizerModule)(Object)this,water);
    }
}
