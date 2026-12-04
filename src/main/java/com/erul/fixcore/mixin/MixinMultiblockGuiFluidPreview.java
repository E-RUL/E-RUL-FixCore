package com.erul.fixcore.mixin;

import com.erul.fixcore.TooltipTileNbt;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.common.gui.modularui.multiblock.base.MTEMultiBlockBaseGui;
import java.util.Collections;
import java.util.List;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MTEMultiBlockBaseGui.class, remap = false)
abstract class MixinMultiblockGuiFluidPreview {
    @Shadow @Final protected MTEMultiBlockBase multiblock;
    @Shadow @Final protected IGregTechTileEntity baseMetaTileEntity;

    @Inject(method = "lambda$registerSyncValues$15", at = @At("HEAD"), cancellable = true)
    private void erulfixcore$skipLargeGuiOutputs(CallbackInfoReturnable<List<FluidStack>> callback) {
        if (TooltipTileNbt.hasLargeOutputs(multiblock)) callback.setReturnValue(Collections.emptyList());
    }

    @Inject(method = "lambda$registerSyncValues$17", at = @At("HEAD"), cancellable = true)
    private void erulfixcore$keepServerOutputs(List<FluidStack> preview, CallbackInfo callback) {
        if (TooltipTileNbt.isPetrochemicalPlant(multiblock)
            && (baseMetaTileEntity == null || !baseMetaTileEntity.isClientSide())) {
            callback.cancel();
        }
    }
}
