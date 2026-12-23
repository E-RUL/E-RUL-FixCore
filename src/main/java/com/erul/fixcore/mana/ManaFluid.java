package com.erul.fixcore.mana;

import com.Nxer.TwistSpaceTechnology.common.material.MaterialPool;
import com.science.gtnl.common.material.GTNLMaterials;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.*;

/** 1 mB per mana for both materials in this distributor, independent of external converters. */
final class ManaFluid {
    static final int GTNL=1, TST=2;
    static String label(int type) { return type==GTNL?"GTNL":type==TST?"TST":"未指定"; }
    static FluidStack stack(int type,int amount) {
        if (amount<=0) return null;
        FluidStack template=type==GTNL?GTNLMaterials.FluidMana.getFluidOrGas(1):
                            type==TST?MaterialPool.LiquidMana.getFluidOrGas(1):null;
        if (template==null || template.getFluid()==null) return null;
        FluidStack copy=template.copy();
        copy.amount=amount;
        return copy;
    }
    static int fill(IFluidHandler tank,ManaPoint p,int max,boolean commit) {
        FluidStack offer=stack(p.fluid,max);
        if (offer==null) return 0;
        ForgeDirection side=ForgeDirection.getOrientation(p.side);
        int possible=Math.min(max,tank.fill(side,offer.copy(),false));
        if (possible<=0 || !commit) return Math.max(0,possible);
        offer.amount=possible;
        return Math.max(0,Math.min(possible,tank.fill(side,offer,true)));
    }
    static int drain(IFluidHandler tank,ManaPoint p,int max) {
        if (max<=0) return 0;
        ForgeDirection side=ForgeDirection.getOrientation(p.side);
        int probe=(int)Math.min(Integer.MAX_VALUE,(long)max+p.reserve);
        FluidStack request=stack(p.fluid,probe);
        if (request==null) return 0;
        // Use the typed drain overload. Never pull arbitrary liquid and check it afterwards.
        FluidStack test=tank.drain(side,request.copy(),false);
        if (test==null || !test.isFluidEqual(request) || test.amount<=p.reserve) return 0;
        int n=Math.min(max,test.amount-p.reserve);
        request.amount=n;
        FluidStack actual=tank.drain(side,request.copy(),true);
        if (actual==null || actual.amount<=0) return 0;
        if (!actual.isFluidEqual(request)) {
            tank.fill(side,actual,true);
            return 0;
        }
        return Math.min(n,actual.amount);
    }
}