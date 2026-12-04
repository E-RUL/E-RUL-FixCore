package com.erul.fixcore;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

public final class TooltipTileNbt {
    private static final String PETROCHEMICAL_PLANT = "com.science.gtnl.common.machine.multiblock.PetrochemicalPlant";
    private static final int MAX_FLUID_OUTPUT_ENTRIES = 128;
    private static final ThreadLocal<MTEMultiBlockBase> OMIT_OUTPUTS = new ThreadLocal<>();

    private TooltipTileNbt() {}

    public static void write(TileEntity tile, NBTTagCompound tag, Operation<Void> write) {
        IMetaTileEntity machine = tile instanceof IGregTechTileEntity
            ? ((IGregTechTileEntity) tile).getMetaTileEntity() : null;
        if (!(machine instanceof MTEMultiBlockBase) || !hasLargeOutputs((MTEMultiBlockBase) machine)) {
            write.call(tile, tag);
            return;
        }
        MTEMultiBlockBase multi = (MTEMultiBlockBase) machine;

        // GT writes one compound per pending fluid stack. The tooltip only needs machine status.
        MTEMultiBlockBase previous = OMIT_OUTPUTS.get();
        OMIT_OUTPUTS.set(multi);
        try {
            write.call(tile, tag);
        } finally {
            if (previous == null) OMIT_OUTPUTS.remove();
            else OMIT_OUTPUTS.set(previous);
        }
    }

    public static boolean omitOutputs(MTEMultiBlockBase machine) {
        return OMIT_OUTPUTS.get() == machine;
    }

    public static boolean hasLargeOutputs(MTEMultiBlockBase machine) {
        return machine.mOutputFluids != null && machine.mOutputFluids.length > MAX_FLUID_OUTPUT_ENTRIES
            && isPetrochemicalPlant(machine);
    }

    public static boolean isPetrochemicalPlant(MTEMultiBlockBase machine) {
        return PETROCHEMICAL_PLANT.equals(machine.getClass().getName());
    }
}
