package com.erul.fixcore.mixin;

import com.erul.fixcore.nac.OrderFluids;
import com.erul.fixcore.nac.NacUpgrades;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.util.ParallelHelper;
import java.math.BigInteger;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import gregtech.api.util.GTRecipe;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gregtech.common.tileentities.machines.multi.nanochip.MTENanochipAssemblyModuleBase;
import java.util.ArrayList;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** ME stocking hatches are network views. Never credit a paid AE order to the network
 * or mix its fluids with stock available for a second withdrawal. */
@Mixin(value=MTENanochipAssemblyModuleBase.class,remap=false)
public abstract class MixinNacOrderFluids implements OrderFluids.Holder {
    @Shadow protected BigInteger currentEU;
    @Unique private final OrderFluids erulfixcore$delivery=new OrderFluids();
    @Override public OrderFluids erulfixcore$orderFluids() { return erulfixcore$delivery; }

    @Inject(method="transformRecipe",at=@At("RETURN"),require=1)
    private void erul$power(GTRecipe original,CallbackInfoReturnable<GTRecipe> ci) {
        GTRecipe recipe=ci.getReturnValue();
        if(recipe!=null && recipe!=original)
            recipe.setEUt(NacUpgrades.scale((MTENanochipAssemblyModuleBase<?>)(Object)this,recipe.mEUt,false));
    }

    // Apply after subclass transforms, before GT's final overclock loop (100t
    // minimum). All NAC transforms return a per-run copy of the recipe.
    @ModifyExpressionValue(method="checkProcessing",at=@At(value="INVOKE",target=
        "Lgregtech/common/tileentities/machines/multi/nanochip/MTENanochipAssemblyModuleBase;transformRecipe(Lgregtech/api/util/GTRecipe;)Lgregtech/api/util/GTRecipe;"),require=1)
    private GTRecipe erul$moduleCycle(GTRecipe recipe) {
        NacUpgrades u=NacUpgrades.active(((MTENanochipAssemblyModuleBase<?>)(Object)this).getBaseMulti());
        if(u!=null && recipe!=null) recipe.setDuration(u.moduleTicks(recipe.mDuration));
        return recipe;
    }

    // Keep the host's ordinary buffer, voltage and calibration checks. Only the
    // parallel search for a managed, wireless job can exceed the hatch's share.
    @ModifyArg(method="checkProcessing",at=@At(value="INVOKE",target=
        "Lgregtech/api/util/ParallelHelper;setAvailableEUt(J)Lgregtech/api/util/ParallelHelper;"),index=0,require=1)
    private long erul$wirelessParallel(long wired) {
        return NacUpgrades.dispatchPower((MTENanochipAssemblyModuleBase<?>)(Object)this)==null?wired:Long.MAX_VALUE;
    }

    // At this point ParallelHelper simulated the recipe. Reserve the shortfall
    // before CCInputConsumer touches the input packets. GT saves currentEU as
    // a BigInteger and drains it normally, even if the switch changes mid-run.
    @WrapOperation(method="checkProcessing",at=@At(value="INVOKE",target=
        "Lgregtech/api/util/ParallelHelper;getResult()Lgregtech/api/recipe/check/CheckRecipeResult;"),require=1)
    private CheckRecipeResult erul$fundParallel(ParallelHelper helper,Operation<CheckRecipeResult> original,
            @Local(ordinal=1) GTRecipe transformed) {
        CheckRecipeResult result=original.call(helper);
        if(!result.wasSuccessful()) return result;
        NacUpgrades u=NacUpgrades.dispatchPower((MTENanochipAssemblyModuleBase<?>)(Object)this);
        if(u==null) return result;
        long power=(long)transformed.mEUt*helper.getCurrentParallel();
        if(power<=0) return result;
        // GT checks for a strictly positive buffer between ticks. Account for
        // its double conversion at full efficiency on very large orders.
        BigInteger total=BigInteger.valueOf(Math.max(power,(long)(double)power))
            .multiply(BigInteger.valueOf(transformed.mDuration)).add(BigInteger.ONE);
        BigInteger gap=total.subtract(currentEU);
        if(gap.signum()>0) {
            if(!u.payDifference(gap)) return CheckRecipeResultRegistry.insufficientPower(power);
            currentEU=total;
        }
        return result;
    }

    @Inject(method="findRecipe",at=@At("RETURN"),cancellable=true,require=1)
    private void erul$partRecipe(java.util.List<net.minecraft.item.ItemStack> inputs,CallbackInfoReturnable<GTRecipe> ci) {
        GTRecipe original=ci.getReturnValue();
        GTRecipe selected=NacUpgrades.partRecipe((MTENanochipAssemblyModuleBase<?>)(Object)this,inputs,original);
        if(selected!=original) ci.setReturnValue(selected);
    }

    @WrapOperation(method="findRecipe",at=@At(value="INVOKE",target=
        "Lgregtech/common/tileentities/machines/multi/nanochip/MTENanochipAssemblyModuleBase;getStoredFluids()Ljava/util/ArrayList;"))
    private ArrayList<FluidStack> erulfixcore$selectFluids(MTENanochipAssemblyModuleBase<?> module,
            Operation<ArrayList<FluidStack>> original) {
        return erulfixcore$delivery.pending()?erulfixcore$delivery.inputs(module):original.call(module);
    }
    @Inject(method="saveNBTData",at=@At("RETURN"))
    private void erulfixcore$saveDelivery(NBTTagCompound tag,CallbackInfo ci) { erulfixcore$delivery.save(tag); }
    @Inject(method="loadNBTData",at=@At("RETURN"))
    private void erulfixcore$loadDelivery(NBTTagCompound tag,CallbackInfo ci) { erulfixcore$delivery.load(tag); }
}
