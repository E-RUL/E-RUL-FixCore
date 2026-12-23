package com.erul.fixcore.nac;

import gregtech.common.tileentities.machines.MTEHatchInputME;
import gregtech.common.tileentities.machines.multi.nanochip.MTENanochipAssemblyModuleBase;
import java.util.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fluids.FluidStack;

/** The liquid already delivered by AE, scoped to a single NAC module and batch. */
public final class OrderFluids {
    public interface Holder { OrderFluids erulfixcore$orderFluids(); }
    private static final String KEY="erulfixcore.nac.orderFluids";
    private final ArrayList<FluidStack> stock=new ArrayList<>();

    static OrderFluids of(MTENanochipAssemblyModuleBase<?> machine) {
        return machine instanceof Holder?((Holder)machine).erulfixcore$orderFluids():null;
    }
    public static boolean hasPort(MTENanochipAssemblyModuleBase<?> machine) {
        for(Object h:machine.mInputHatches)
            if(h instanceof MTEHatchInputME && ((MTEHatchInputME)h).isValid()) return true;
        return false;
    }
    public boolean pending() {
        for(FluidStack f:stock) if(f.amount>0) return true;
        return false;
    }
    long litres() {
        long volume=0;
        for(FluidStack f:stock) if(f.amount>0) volume+=f.amount;
        return volume;
    }
    void deposit(List<FluidStack> delivered) {
        if(pending()) throw new IllegalStateException("occupied NAC fluid buffer");
        stock.clear();
        for(FluidStack f:delivered) stock.add(f.copy());
    }
    // GT's CCInputConsumer debits the same stack objects used for recipe selection.
    public ArrayList<FluidStack> inputs(MTENanochipAssemblyModuleBase<?> machine) {
        ArrayList<FluidStack> live=new ArrayList<>();
        if(hasPort(machine)) for(FluidStack f:stock) if(f.amount>0) live.add(f);
        return live;
    }
    public void save(NBTTagCompound tag) {
        if(!pending()) { tag.func_82580_o(KEY); return; }
        NBTTagList entries=new NBTTagList();
        for(FluidStack f:stock) if(f.amount>0) entries.func_74742_a(f.writeToNBT(new NBTTagCompound()));
        tag.func_74782_a(KEY,entries);
    }
    public void load(NBTTagCompound tag) {
        stock.clear();
        NBTTagList entries=tag.func_150295_c(KEY,10);
        for(int i=0;i<entries.func_74745_c();i++) {
            FluidStack f=FluidStack.loadFluidStackFromNBT(entries.func_150305_b(i));
            if(f!=null && f.amount>0) stock.add(f);
        }
    }
}
