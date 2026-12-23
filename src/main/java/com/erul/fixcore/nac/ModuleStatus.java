package com.erul.fixcore.nac;

import com.erul.fixcore.nac.OpticalPlan.Station;
import gregtech.api.enums.Materials;
import gregtech.api.metatileentity.implementations.MTEHatchInput;
import gregtech.common.tileentities.machines.multi.nanochip.MTENanochipAssemblyModuleBase;
import gregtech.common.tileentities.machines.multi.nanochip.modules.MTEBoardProcessorModule;
import gregtech.common.tileentities.machines.multi.nanochip.hatches.MTEHatchVacuumConveyor;
import java.util.*;
import net.minecraft.tileentity.TileEntity;

/** Snapshot of the GT conditions. All hatch drain calls are simulations. */
final class ModuleStatus {
    static final Materials[] WATER={Materials.Grade3PurifiedWater,Materials.Grade4PurifiedWater,
        Materials.Grade5PurifiedWater,Materials.Grade6PurifiedWater,Materials.Grade7PurifiedWater,Materials.Grade8PurifiedWater};
    static final int[] LITRES={1000,800,800,600,600,400};
    final boolean[] water=new boolean[6];
    int x,y,z,inputs;
    long requiredPower;
    boolean formed,connected,me,bioFree;
    String in="—",out="—",issue="",liquid="无需常供";

    static Materials medium(OpticalPlan.Route route,Station step) {
        if(step==Station.CLEAN) return Materials.UUMatter;
        switch(route) {
            case WET: return Materials.GrowthMediumSterilized;
            case BIOLOGICAL: return Materials.BioMediumSterilized;
            case CRYSTAL: return Materials.IronIIIChloride;
            default: return Materials.PrismaticAcid;
        }
    }
    static String mediumName(OpticalPlan.Route route,Station step) {
        if(step==Station.CLEAN) return "UU 物质";
        switch(route) {
            case WET: return "无菌生长介质";
            case BIOLOGICAL: return "无菌生物介质";
            case CRYSTAL: return "氯化铁";
            default: return "Prismatic Acid";
        }
    }
    private static String port(MTENanochipAssemblyModuleBase<?> machine,boolean input) {
        try {
            MTEHatchVacuumConveyor h=OpticalLine.port(machine,input?"vacuumConveyorInputs":"vacuumConveyorOutputs",input);
            return "§a正常  §7色号 "+h.getColorization();
        } catch(OpticalLine.Waiting e) {
            String reason=e.getMessage();
            return "§c"+(reason.contains("染色")?"未染色":reason.contains("留空")?"前方被挡":reason.startsWith("缺少")?"缺失":"数量异常");
        } catch(ReflectiveOperationException e) { return "§c无法读取"; }
    }
    ModuleStatus(OpticalPlan.Route route,Station step,MTENanochipAssemblyModuleBase<?> m,boolean linked) {
        TileEntity tile=(TileEntity)m.getBaseMetaTileEntity();
        x=tile.field_145851_c; y=tile.field_145848_d; z=tile.field_145849_e;
        formed=m.mMachine;
        connected=linked;
        if(!linked) return;
        if(m.mMaxProgresstime<=0 && m.getCheckRecipeResult() instanceof gregtech.api.recipe.check.ResultInsufficientPower)
            requiredPower=m.getCheckRecipeResult().writeToNBT(new net.minecraft.nbt.NBTTagCompound()).func_74763_f("required");
        in=port(m,true); out=port(m,false);
        if(in.startsWith("§a") && out.startsWith("§a") && !in.equals(out)) out="§c进出口不同色";
        for(MTEHatchInput h:m.mInputHatches) if(h.isValid()) inputs++;
        if(step==Station.BOARD || step==Station.CLEAN) {
            MTEBoardProcessorModule b=(MTEBoardProcessorModule)m;
            Materials material=medium(route,step);
            if(b.getFluid()==null || !b.getFluid().isFluidEqual(material.getFluid(1)))
                issue=step.label+"需"+mediumName(route,step);
            else if(b.getFluidAmount()<b.getCapacity()/2) issue=step.label+"不足半仓";
            else if(b.getImpurityPercentage()>=1) issue=step.label+"需更换浸洗液";
            liquid=b.getFluidAmount()+" / "+b.getCapacity()+" L";
        } else if(step==Station.BIO) {
            int minimum=route.bioMinimum;
            bioFree=m.getBaseMulti().bioT3Active;
            if(bioFree) liquid="§a生物三级免耗";
            else {
                int usage=NacUpgrades.scale(m,m.getBaseMulti().wetwareT3Active?minimum/2:minimum,true);
                if(!m.depleteInput(Materials.BioMediumSterilized.getFluid(minimum),true))
                    issue="生物协调需无菌生物介质 "+minimum+" L";
                liquid=(issue.isEmpty()?"§a":"§c")+"常供 ≥ "+minimum+" L    消耗 "+usage+" L";
            }
        } else if(step==Station.SUPER) {
            int litres=NacUpgrades.scale(m,1000,true);
            if(!m.depleteInput(Materials.SuperCoolant.getFluid(litres),true)) issue="超导分离需超级冷却液 "+litres+" L";
            liquid=(issue.isEmpty()?"§a":"§c")+"超级冷却液 "+litres+" L / 秒";
        } else if(step==Station.OPTICS) {
            // Match GT's first two selections, including multi-fluid hatches.
            int first=-1, second=-1;
            for(MTEHatchInput h:m.mInputHatches) if(h.isValid()) {
                int a=-1,b=-1;
                for(int i=0;i<WATER.length;i++) if(m.drain(h,WATER[i].getFluid(NacUpgrades.scale(m,LITRES[i],true)),false)) {
                    water[i]=true;
                    if(a<0) a=i; else if(b<0) b=i;
                }
                if(second!=-1 || a==-1) continue;
                if(b!=-1) { first=a; second=b; }
                else if(first<0) first=a;
                else second=a;
            }
            if(second<0 || first==second) issue="光学优化需两种不同的三级至八级水";
            liquid=issue.isEmpty()?"§a"+(first+3)+" 级 + "+(second+3)+" 级净化水":"§c缺两种不同等级的水";
        } else if(route.tanks(step)>0) {
            me=OrderFluids.hasPort(m);
            OrderFluids stock=OrderFluids.of(m);
            long litres=stock==null?0:stock.litres();
            liquid=me?"本批还剩 "+litres+" L":"普通输入仓";
            if(!me && litres>0) issue=step.label+"需恢复 ME 输入仓";
        }
    }
}
