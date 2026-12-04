package com.erul.fixcore.mixin;

import com.erul.fixcore.TooltipTileNbt;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import net.minecraftforge.fluids.FluidStack;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = MTEMultiBlockBase.class, remap = false)
abstract class MixinMultiblockTooltipNbt {
    @Redirect(method = "saveNBTData", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, ordinal = 0,
        target = "Lgregtech/api/metatileentity/implementations/MTEMultiBlockBase;mOutputFluids:[Lnet/minecraftforge/fluids/FluidStack;"))
    private FluidStack[] erulfixcore$skipLargeTooltipOutputs(MTEMultiBlockBase machine) {
        return TooltipTileNbt.omitOutputs(machine) ? null : machine.mOutputFluids;
    }

    @Redirect(method = "getWailaNBTData", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, ordinal = 0,
        target = "Lgregtech/api/metatileentity/implementations/MTEMultiBlockBase;mOutputFluids:[Lnet/minecraftforge/fluids/FluidStack;"))
    private FluidStack[] erulfixcore$skipLargeWailaOutputs(MTEMultiBlockBase machine) {
        return TooltipTileNbt.hasLargeOutputs(machine) ? null : machine.mOutputFluids;
    }
}
