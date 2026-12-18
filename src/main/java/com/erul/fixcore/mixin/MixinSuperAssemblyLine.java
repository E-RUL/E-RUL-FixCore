package com.erul.fixcore.mixin;

import com.erul.fixcore.compat.SuperAssemblyInputs;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import elinarcurios.machine.MTEHighTierAssemblyLine;
import gregtech.api.metatileentity.implementations.MTEHatchInput;
import gregtech.api.metatileentity.implementations.MTEHatchInputBus;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.util.GTRecipe.RecipeAssemblyLine;
import gregtech.api.util.GTUtility.ItemId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = MTEHighTierAssemblyLine.class, remap = false)
abstract class MixinSuperAssemblyLine {
    @Unique private static final int[] ERUL_PATTERN_INPUT = {0};

    @WrapOperation(method = "checkProcessing", at = @At(value = "INVOKE",
        target = "Lelinarcurios/machine/MTEHighTierAssemblyLine;getStoredInputsFromME()Ljava/util/Map;"))
    private Map<ItemId, ItemStack> erulfixcore$selectInputMode(MTEHighTierAssemblyLine machine,
        Operation<Map<ItemId, ItemStack>> original, @Share("erulAssemblyInputs") LocalRef<SuperAssemblyInputs> inputs) {
        SuperAssemblyInputs pattern = SuperAssemblyInputs.find(machine.mDualInputHatches);
        inputs.set(pattern);
        return pattern == null ? original.call(machine) : Collections.emptyMap();
    }

    @WrapOperation(method = "checkProcessing", at = @At(value = "INVOKE",
        target = "Lelinarcurios/machine/MTEHighTierAssemblyLine;getStoredFluidsFromME()Ljava/util/Map;"))
    private Map<Fluid, FluidStack> erulfixcore$readFluids(MTEHighTierAssemblyLine machine,
        Operation<Map<Fluid, FluidStack>> original, @Share("erulAssemblyInputs") LocalRef<SuperAssemblyInputs> inputs) {
        return inputs.get() == null ? original.call(machine) : Collections.emptyMap();
    }

    @WrapOperation(method = "checkProcessing", at = {
        @At(value = "INVOKE", target = "Ljava/util/ArrayList;size()I", ordinal = 1),
        @At(value = "INVOKE", target = "Ljava/util/ArrayList;size()I", ordinal = 2)
    }, require = 2)
    private int erulfixcore$inputPositions(ArrayList<?> hatches, Operation<Integer> original,
        @Share("erulAssemblyInputs") LocalRef<SuperAssemblyInputs> inputs) {
        // This gate counts the physical positions of ordered inputs. Pattern stock has no positional limit.
        return inputs.get() == null ? original.call(hatches) : Integer.MAX_VALUE;
    }

    @WrapOperation(method = "checkProcessing", at = @At(value = "INVOKE",
        target = "Lgregtech/api/util/GTRecipe$RecipeAssemblyLine;getItemConsumptionAmountArray"
            + "(Ljava/util/ArrayList;Lgregtech/api/util/GTRecipe$RecipeAssemblyLine;)[I"))
    private int[] erulfixcore$matchOrder(ArrayList<MTEHatchInputBus> buses, RecipeAssemblyLine recipe,
        Operation<int[]> original, @Share("erulAssemblyInputs") LocalRef<SuperAssemblyInputs> inputs) {
        SuperAssemblyInputs pattern = inputs.get();
        if (pattern == null) return original.call(buses, recipe);
        return pattern.select(recipe) ? ERUL_PATTERN_INPUT : null;
    }

    @WrapOperation(method = "checkProcessing", at = @At(value = "INVOKE",
        target = "Lgregtech/api/util/GTRecipe$RecipeAssemblyLine;maxParallelCalculatedByInputItems"
            + "(Ljava/util/ArrayList;I[ILjava/util/Map;)D"))
    private double erulfixcore$parallel(ArrayList<MTEHatchInputBus> buses, int limit, int[] amounts,
        Map<ItemId, ItemStack> me, Operation<Double> original,
        @Share("erulAssemblyInputs") LocalRef<SuperAssemblyInputs> inputs) {
        return inputs.get() == null ? original.call(buses, limit, amounts, me) : inputs.get().parallel();
    }

    @WrapOperation(method = "checkProcessing", at = @At(value = "INVOKE",
        target = "Lgregtech/api/util/GTRecipe$RecipeAssemblyLine;maxParallelCalculatedByInputFluids"
            + "(Ljava/util/ArrayList;I[Lnet/minecraftforge/fluids/FluidStack;Ljava/util/Map;)D"))
    private double erulfixcore$fluidParallel(ArrayList<MTEHatchInput> hatches, int limit, FluidStack[] required,
        Map<Fluid, FluidStack> me, Operation<Double> original,
        @Share("erulAssemblyInputs") LocalRef<SuperAssemblyInputs> inputs) {
        return inputs.get() == null ? original.call(hatches, limit, required, me) : limit;
    }

    @WrapOperation(method = "checkProcessing", at = @At(value = "INVOKE",
        target = "Lgregtech/api/util/GTRecipe$RecipeAssemblyLine;consumeInputItems"
            + "(Ljava/util/ArrayList;I[ILjava/util/Map;)V"))
    private void erulfixcore$consumeOrder(ArrayList<MTEHatchInputBus> buses, int parallel, int[] amounts,
        Map<ItemId, ItemStack> me, Operation<Void> original,
        @Share("erulAssemblyInputs") LocalRef<SuperAssemblyInputs> inputs) {
        if (inputs.get() == null) original.call(buses, parallel, amounts, me);
        else inputs.get().consume(parallel);
    }

    @WrapOperation(method = "checkProcessing", at = @At(value = "INVOKE",
        target = "Lgregtech/api/util/GTRecipe$RecipeAssemblyLine;consumeInputFluids"
            + "(Ljava/util/ArrayList;I[Lnet/minecraftforge/fluids/FluidStack;Ljava/util/Map;)V"))
    private void erulfixcore$consumeFluids(ArrayList<MTEHatchInput> hatches, int parallel, FluidStack[] required,
        Map<Fluid, FluidStack> me, Operation<Void> original,
        @Share("erulAssemblyInputs") LocalRef<SuperAssemblyInputs> inputs) {
        if (inputs.get() == null) original.call(hatches, parallel, required, me);
    }

    @ModifyReturnValue(method = "checkProcessing", at = @At("RETURN"))
    private CheckRecipeResult erulfixcore$requireConsumption(CheckRecipeResult result,
        @Share("erulAssemblyInputs") LocalRef<SuperAssemblyInputs> inputs) {
        if (inputs.get() == null || !inputs.get().debitFailed()) return result;
        // The controller has already staged its output at this point.
        MTEHighTierAssemblyLine machine = (MTEHighTierAssemblyLine) (Object) this;
        machine.mOutputItems = null;
        machine.mMaxProgresstime = 0;
        machine.lEUt = 0;
        return CheckRecipeResultRegistry.NO_RECIPE;
    }
}
