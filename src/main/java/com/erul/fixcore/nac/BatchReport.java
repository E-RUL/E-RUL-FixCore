package com.erul.fixcore.nac;

import com.erul.fixcore.nac.OpticalPlan.Station;
import gregtech.api.metatileentity.implementations.MTEHatchInput;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fluids.FluidStack;

/** Counts are from one pattern slot immediately before the debit, never from the AE CPU. */
final class BatchReport {
    enum Limit { STOCK, COMPONENT, RESIDUE, RESIDUE_SPACE, STRAND_SPACE, TANK }
    final long available;
    final OpticalPlan plan;
    int count;
    Limit limit;
    Station station;
    int capacity,perUnit;
    String hatch="",fluid="",location="";

    BatchReport(DispatchOrder order) {
        plan=order.plan;
        available=order.available;
        int max=plan.batchLimit();
        count=(int)Math.min(available,max);
        limit=available>max?Limit.COMPONENT:Limit.STOCK;
    }
    void restrict(long max,Limit reason,Station step) {
        if(max>=count) return;
        count=(int)max;
        limit=reason;
        station=step;
    }
    void tank(Station step,MTEHatchInput input,FluidStack stack) {
        int litres=input.getCapacity();
        if(litres/stack.amount>=count) return;
        restrict(litres/stack.amount,Limit.TANK,step);
        capacity=litres;
        perUnit=stack.amount;
        fluid=stack.getFluid().getName();
        String[] tiers=gregtech.api.enums.GTValues.VN;
        hatch=(input.mTier>=0 && input.mTier<tiers.length?tiers[input.mTier]:"普通")+" 输入仓";
        TileEntity te=(TileEntity)input.getBaseMetaTileEntity();
        location=te.field_145851_c+","+te.field_145848_d+","+te.field_145849_e;
    }
    String reason() {
        switch(limit) {
            case TANK: return "输入仓容量不足";
            case COMPONENT: return "已达单批组件上限";
            case RESIDUE: return "坍缩残留不足";
            case RESIDUE_SPACE: return "坍缩残留接近上限";
            case STRAND_SPACE: return "宇宙论线束接近上限";
            default: return "全部投入";
        }
    }
}
