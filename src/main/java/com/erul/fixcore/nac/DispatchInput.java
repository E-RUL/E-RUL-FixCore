package com.erul.fixcore.nac;

import com.erul.fixcore.mixin.SuperAssemblyPatternSlotAccess;
import com.science.gtnl.common.machine.hatch.SuperCraftingInputHatchME;
import com.tenkeitech.inventory.LongFluidStore;
import com.tenkeitech.inventory.LongItemStore;
import com.tenkeitech.machine.MTESuperCraftingInputME;
import com.xyp.gtneverreset.common.machine.hatch.SuperMTEHatchCraftingInputME;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEHatch;
import gregtech.common.tileentities.machines.IDualInputHatchWithPattern;
import gregtech.common.tileentities.machines.IDualInputInventoryWithPattern;
import gregtech.common.tileentities.machines.MTEHatchCraftingInputME;
import gregtech.common.tileentities.machines.multi.nanochip.MTENanochipAssemblyComplex;
import java.lang.reflect.Field;
import java.util.*;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fluids.FluidStack;

/** Short-lived view of the one physical ME pattern hatch under this controller. */
final class DispatchInput {
    final IDualInputHatchWithPattern hatch;
    final String status;
    private static Field watchers;
    private DispatchInput(IDualInputHatchWithPattern hatch,String label) {
        this.hatch=hatch;
        status=hatch==null?"§e"+label:"§a"+label+" 已连接";
    }
    private static DispatchInput reject(String reason) { return new DispatchInput(null,reason); }

    static DispatchInput inspect(MTENanochipAssemblyComplex host,TileEntity below) {
        Object m=below instanceof IGregTechTileEntity?((IGregTechTileEntity)below).getMetaTileEntity():null;
        if(!(m instanceof IDualInputHatchWithPattern) || !(m instanceof MTEHatch))
            return reject("缺少 ME 样板总成");
        IDualInputHatchWithPattern bus=(IDualInputHatchWithPattern)m;
        if(!((MTEHatch)m).isValid() || !host.mDualInputHatches.contains(bus)) return reject("总成未接入本机");
        if(!bus.supportsFluids()) return reject("总成不支持流体");
        String name;
        boolean linked=false;
        if(m instanceof MTEHatchCraftingInputME) {
            name="GT 原版"; linked=!((MTEHatchCraftingInputME)m).getProxyHatches().isEmpty();
        } else if(m instanceof MTESuperCraftingInputME) {
            name="TT 超级"; linked=!((MTESuperCraftingInputME)m).getProxyHatches().isEmpty();
        } else if(m instanceof SuperCraftingInputHatchME) {
            name="GTNL 超级";
        } else if(m instanceof SuperMTEHatchCraftingInputME) {
            name="GTNR"; linked=!((SuperMTEHatchCraftingInputME)m).getProxyHatches().isEmpty();
        } else return reject("不支持此样板总成");
        // GTNL mirrors register as GT watchers, including on vanilla hatches.
        try {
            if(watchers==null) {
                Field f=MTEHatch.class.getDeclaredField("watchers"); f.setAccessible(true); watchers=f;
            }
            for(Object watcher:(List<?>)watchers.get(m)) if(watcher!=host) linked=true;
        } catch(ReflectiveOperationException ex) { return reject("无法确认总成独占状态"); }
        return linked?reject("总成连接了镜像"):new DispatchInput(bus,name);
    }
    Iterator<? extends IDualInputInventoryWithPattern> slots() {
        // TT inventories() returns wrappers and a shared-only inventory. Apply its
        // native scheduling filter to the corresponding private pattern slots.
        if(hatch instanceof MTESuperCraftingInputME) {
            MTESuperCraftingInputME tt=(MTESuperCraftingInputME)hatch;
            return tt.getPatternModeSlots().stream().filter(s->!s.isEmpty() && tt.getPatternMode().allows(s)).iterator();
        }
        return hatch.inventories();
    }
    boolean pending(IDualInputInventoryWithPattern slot) {
        if(slot==null || slot.isEmpty()) return false;
        if(slot instanceof SuperCraftingInputHatchME.PatternSlot) {
            SuperCraftingInputHatchME.PatternSlot<?> s=(SuperCraftingInputHatchME.PatternSlot<?>)slot;
            return !s.itemInventory.isEmpty() || !s.fluidInventory.isEmpty();
        }
        return true;
    }
    DispatchOrder identify(IDualInputInventoryWithPattern slot,NacUpgrades upgrades) {
        if(slot instanceof MTEHatchCraftingInputME.PatternSlot)
            return DispatchOrder.identify(((MTEHatchCraftingInputME.PatternSlot<?>)slot).getPatternDetails(),upgrades,
                p->DispatchOrder.match(p,slot.getItemInputs(),slot.getFluidInputs()));
        if(slot instanceof SuperMTEHatchCraftingInputME.PatternSlot)
            return DispatchOrder.identify(((SuperMTEHatchCraftingInputME.PatternSlot<?>)slot).getPatternDetails(),upgrades,
                p->DispatchOrder.match(p,slot.getItemInputs(),slot.getFluidInputs()));
        if(slot instanceof SuperCraftingInputHatchME.PatternSlot) {
            SuperCraftingInputHatchME.PatternSlot<?> s=(SuperCraftingInputHatchME.PatternSlot<?>)slot;
            // getItemInputs() appends the manual catalyst slots, even when no order is pending.
            return DispatchOrder.identify(s.getPatternDetails(),upgrades,p->DispatchOrder.match(p,
                s.itemInventory.toArray(new ItemStack[0]),s.fluidInventory.toArray(new FluidStack[0])));
        }
        if(slot instanceof MTESuperCraftingInputME.PatternSlot && slot instanceof SuperAssemblyPatternSlotAccess) {
            MTESuperCraftingInputME.PatternSlot<?> s=(MTESuperCraftingInputME.PatternSlot<?>)slot;
            SuperAssemblyPatternSlotAccess access=(SuperAssemblyPatternSlotAccess)slot;
            LongItemStore items=access.erulfixcore$getOrderItems();
            LongFluidStore fluids=access.erulfixcore$getOrderFluids();
            int itemTypes=items.longSnapshot().size(),fluidTypes=fluids.longSnapshot().size();
            return DispatchOrder.identify(s.getPatternDetails(),upgrades,p->DispatchOrder.matchLong(p,itemTypes,fluidTypes,
                items::getAmount,fluids::getAmount,n->{
                    for(ItemStack item:p.items()) if(!items.consume(item,(long)n*item.field_77994_a))
                        throw new IllegalStateException("TT item stock changed");
                    for(FluidStack fluid:p.liquids) if(!fluids.consume(fluid,(long)n*fluid.amount))
                        throw new IllegalStateException("TT fluid stock changed");
                }));
        }
        return null;
    }
    void finish(IDualInputInventoryWithPattern slot) {
        // Each implementation removes exhausted stacks when checking emptiness.
        slot.isEmpty();
        OpticalLine.dirty((MTEHatch)hatch);
    }
}
