package com.erul.fixcore.mixin;

import com.erul.fixcore.nac.NacUpgrades;
import gregtech.common.tileentities.machines.multi.nanochip.*;
import gregtech.common.tileentities.machines.multi.nanochip.modules.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.nbt.NBTTagCompound;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=MTENanochipAssemblyComplex.class,remap=false)
public abstract class MixinNacHost implements NacUpgrades.Holder {
    @Unique private final NacUpgrades erul$ledger=new NacUpgrades();
    @Shadow private long euBuffer;
    @Shadow private long euBufferMax;
    @Override public NacUpgrades erul$nacUpgrades() { return erul$ledger; }

    @Inject(method="saveNBTData",at=@At("RETURN"),require=1)
    private void erul$save(NBTTagCompound tag,CallbackInfo ci) { erul$ledger.save(tag); }
    @Inject(method="loadNBTData",at=@At("RETURN"),require=1)
    private void erul$load(NBTTagCompound tag,CallbackInfo ci) { erul$ledger.load(tag); }

    @ModifyConstant(method="checkProcessing",constant=@Constant(intValue=100),require=1)
    private int erul$conversionTicks(int original) {
        NacUpgrades u=NacUpgrades.active((MTENanochipAssemblyComplex)(Object)this);
        return u==null?original:u.cycle();
    }

    @ModifyExpressionValue(method="onPostTick",at=@At(value="INVOKE",target=
        "Lgregtech/common/tileentities/machines/multi/nanochip/MTENanochipAssemblyComplex;getHatchVar()J"),require=1)
    private long erul$charge(long local) {
        MTENanochipAssemblyComplex host=(MTENanochipAssemblyComplex)(Object)this;
        NacUpgrades u=NacUpgrades.active(host);
        if(u==null) return local;
        java.util.UUID owner=host.getBaseMetaTileEntity().getOwnerUuid();
        if(!u.wireless(owner)) return local;
        if(euBuffer>=0 && euBuffer<euBufferMax)
            euBuffer+=u.draw(owner,Math.min(host.getMaxInputEu(),euBufferMax-euBuffer));
        return 0L;
    }
}
