package com.erul.fixcore.nac;

import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEHatchInput;
import gregtech.common.tileentities.machines.RecipeCheckReason;
import gregtech.common.tileentities.machines.MTEHatchInputME;
import gregtech.common.tileentities.machines.multi.nanochip.*;
import gregtech.common.tileentities.machines.multi.nanochip.hatches.*;
import gregtech.common.tileentities.machines.multi.nanochip.util.*;
import java.lang.reflect.Field;
import java.util.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidStack;
import com.erul.fixcore.nac.OpticalPlan.Station;

/** Rebuild references on every service pass. The dispatcher itself never owns materials. */
final class OpticalLine {
    final MTENanochipAssemblyComplex host;
    final Map<Station,MTENanochipAssemblyModuleBase<?>> machines=new EnumMap<>(Station.class);
    final Map<Station,MTEHatchVacuumConveyor> input=new EnumMap<>(Station.class);
    final Map<Station,MTEHatchVacuumConveyor> output=new EnumMap<>(Station.class);
    final MTEHatchVacuumConveyor home;
    private static final Map<String,Field> fields=new HashMap<>();

    OpticalLine(MTENanochipAssemblyComplex host,OpticalPlan plan) throws ReflectiveOperationException {
        this.host=host;
        require(host.isValid() && host.mMachine && host.isAllowedToWork() && host.getBaseMetaTileEntity().isActive(),"等待 NAC 运行");
        home=port(host,"vacuumConveyors",true);
        boolean eject=false;
        for(gregtech.api.metatileentity.implementations.MTEHatchOutputBus bus:host.mOutputBusses)
            if(bus.isValid() && bus.getBaseMetaTileEntity().getColorization()==home.getColorization()) eject=true;
        require(eject,"缺少同色输出总线");
        for(Station s:plan.stations()) {
            List<MTENanochipAssemblyModuleBase<?>> found=new ArrayList<>();
            for(MTENanochipAssemblyModuleBase<?> m:host.getModules()) if(m.getRecipeMap()==s.map) found.add(m);
            int index=s.index(plan.route,found.size());
            require(found.size()>index,"缺少"+s.label);
            require(found.size()<=(s.map==Station.FOIL.map || s.map==Station.BOARD.map?2:1),s.label+"模块重复");
            MTENanochipAssemblyModuleBase<?> m=found.get(index);
            require(m.isValid() && m.mMachine && m.isConnected() && m.getBaseMulti()==host && m.isAllowedToWork(),s.label+"未就绪");
            machines.put(s,m);
            MTEHatchVacuumConveyor in=port(m,"vacuumConveyorInputs",true), out=port(m,"vacuumConveyorOutputs",false);
            require(in.getColorization()==out.getColorization(),s.label+"进出口需同色");
            input.put(s,in); output.put(s,out);
        }
        if(machines.containsKey(Station.MATRIX)) require(machines.get(Station.MATRIX).validateRecipe(plan.matrix).wasSuccessful(),"组装矩阵外壳等级不足");
    }
    static void require(boolean ok,String reason) { if(!ok) throw new Waiting(reason); }
    static final class Waiting extends RuntimeException {
        Waiting(String message) { super(message,null,false,false); }
    }
    static MTEHatchVacuumConveyor port(MetaTileEntity owner,String name,boolean isInput)
            throws ReflectiveOperationException {
        Field field=fields.get(name);
        if(field==null) {
            Class<?> type=owner instanceof MTENanochipAssemblyComplex?MTENanochipAssemblyComplex.class:MTENanochipAssemblyModuleBase.class;
            field=type.getDeclaredField(name); field.setAccessible(true); fields.put(name,field);
        }
        VacuumConveyorHatchMap<?> map=(VacuumConveyorHatchMap<?>)field.get(owner);
        MTEHatchVacuumConveyor result=null;
        for(List<? extends MTEHatchVacuumConveyor> group:map.allHatches()) for(MTEHatchVacuumConveyor h:group) {
            if(isInput!=(h instanceof MTEHatchVacuumConveyorInput)) continue;
            require(result==null,"真空口数量异常");
            require(h.isValid() && h.getColorization()>=0,"真空口未染色");
            IGregTechTileEntity tile=h.getBaseMetaTileEntity();
            ForgeDirection side=tile.getFrontFacing();
            TileEntity t=(TileEntity)tile;
            int x=t.field_145851_c+side.offsetX, y=t.field_145848_d+side.offsetY, z=t.field_145849_e+side.offsetZ;
            require(t.func_145831_w().func_72899_e(x,y,z) && t.func_145831_w().func_147437_c(x,y,z),"真空口前方受阻");
            result=h;
        }
        require(result!=null,"缺少真空"+(isInput?"输入":"输出")+"口");
        return result;
    }
    static boolean empty(MTEHatchVacuumConveyor h) {
        return h.contents==null || h.contents.getComponents().values().stream().allMatch(List::isEmpty);
    }
    static void dirty(MetaTileEntity m) { ((TileEntity)m.getBaseMetaTileEntity()).func_70296_d(); }

    /** Pick a feasible batch before touching the pattern, hatches or conveyors. */
    BatchReport start(DispatchOrder order,boolean bonus) {
        OpticalPlan plan=order.plan;
        BatchReport report=new BatchReport(order);
        if(bonus) report.restrict(Integer.MAX_VALUE/(2L*plan.outputs.get(plan.product)),BatchReport.Limit.COMPONENT,null);
        for(Station s:machines.keySet()) {
            MTEHatchVacuumConveyor h=input.get(s);
            boolean clean=empty(h);
            if((s==Station.PART || s==Station.WIRE) && !clean)
                clean=h.contents.getComponents().entrySet().stream().allMatch(e->e.getValue().isEmpty()
                    || e.getKey()==(s==Station.PART?CircuitComponent.CosmologicalStrands:CircuitComponent.CollapsingResidue));
            require(machines.get(s).mMaxProgresstime<=0,s.label+"仍在加工");
            require(clean,s.label+"的真空输入口还有组件");
            require(empty(output.get(s)),s.label+"的真空输出口还有组件");
            OrderFluids stock=OrderFluids.of(machines.get(s));
            require(stock==null || !stock.pending(),s.label+"仍有上单液体");
        }
        if(plan.residueNeeded>0) {
            MTEHatchVacuumConveyor h=input.get(Station.WIRE);
            long residue=h.contents==null?0:h.contents.getNamedAmount(CircuitComponent.CollapsingResidue,null);
            require(residue>=plan.residueNeeded,"坍缩残留不足");
            report.restrict(residue/plan.residueNeeded,BatchReport.Limit.RESIDUE,Station.WIRE);
        }
        if(plan.producer.containsKey(CircuitComponent.CollapsingResidue)) {
            MTEHatchVacuumConveyor h=input.get(Station.WIRE);
            long stored=h.contents==null?0:h.contents.getAmount(CircuitComponent.CollapsingResidue);
            report.restrict((Integer.MAX_VALUE-stored)/4,BatchReport.Limit.RESIDUE_SPACE,Station.WIRE);
            require(report.count>0,"坍缩残留已满");
        }
        if(plan.strandsProduced>0) {
            MTEHatchVacuumConveyor h=input.get(Station.PART);
            long stored=h.contents==null?0:h.contents.getAmount(CircuitComponent.CosmologicalStrands);
            report.restrict((Integer.MAX_VALUE-stored)/plan.strandsProduced,BatchReport.Limit.STRAND_SPACE,Station.PART);
        }
        require(report.count>0,"线束库存已满");
        require(empty(home),"等待主机输出");
        Map<MTEHatchInput,FluidStack> tanks=new LinkedHashMap<>();
        Map<Station,List<FluidStack>> deliveries=new EnumMap<>(Station.class);
        for(Map.Entry<Station,List<FluidStack>> e:plan.byStation.entrySet()) {
            Station station=e.getKey();
            MTENanochipAssemblyModuleBase<?> machine=machines.get(station);
            boolean me=OrderFluids.hasPort(machine);
            for(MTEHatchInput h:machine.mInputHatches) {
                require(h.isValid(),station.label+"输入仓未就绪");
                if(h instanceof MTEHatchInputME) continue;
                require(h.getClass()==MTEHatchInput.class,station.label+"需 ME 输入仓或普通单格仓");
                require(h.getFillableStack()==null,station.label+"输入仓有余液");
            }
            if(me) {
                require(OrderFluids.of(machine)!=null,station.label+"未加载 ME 供液支持");
                deliveries.put(station,e.getValue());
                continue;
            }
            List<FluidStack> pending=new ArrayList<>(e.getValue());
            pending.sort(Comparator.comparingInt(f->-f.amount));
            for(FluidStack f:pending) {
                MTEHatchInput best=null;
                for(MTEHatchInput h:machine.mInputHatches) {
                    if(tanks.containsKey(h)) continue;
                    if(h.fill(f.copy(),false)==f.amount && (best==null || h.getCapacity()>best.getCapacity())) best=h;
                }
                require(best!=null,station.label+"需 ME 仓或空仓 "+f.getLocalizedName()+" "+f.amount+" L");
                report.tank(station,best,f);
                tanks.put(best,f.copy());
            }
        }
        require(report.count>0,"输入仓容量不足");
        final int batch=report.count;
        tanks.forEach((h,f)->{
            f.amount=Math.multiplyExact(f.amount,batch);
            require(h.fill(f.copy(),false)==f.amount,"定量输入仓容量不足");
        });
        deliveries.replaceAll((s,fluids)->{
            List<FluidStack> scaled=new ArrayList<>();
            for(FluidStack f:fluids) {
                // One delivery and one GT recipe. GT debits the live stacks in order.
                long remaining=(long)f.amount*batch;
                while(remaining>0) {
                    FluidStack stack=f.copy();
                    stack.amount=(int)Math.min(Integer.MAX_VALUE,remaining);
                    scaled.add(stack);
                    remaining-=stack.amount;
                }
            }
            return scaled;
        });
        Map<Station,CircuitComponentPacket> packets=new EnumMap<>(Station.class);
        plan.raw.forEach((c,n)->plan.demands.get(c).forEach((step,amount)->
            packets.computeIfAbsent(step,k->new CircuitComponentPacket()).unifyWith(
                new CircuitComponentPacket(c,Math.multiplyExact(amount,batch),null))));
        order.take(batch);
        tanks.forEach((h,f)->h.setFillableStack(f));
        deliveries.forEach((s,fluids)->{
            MTENanochipAssemblyModuleBase<?> machine=machines.get(s);
            OrderFluids.of(machine).deposit(fluids);
            dirty(machine);
        });
        packets.forEach((s,packet)->input.get(s).unifyPacket(packet));
        tanks.keySet().forEach(OpticalLine::dirty);
        input.values().forEach(OpticalLine::dirty);
        return report;
    }

    // An arrival can coincide with GT's 20 tick power-change cooldown. Recheck
    // existing packets after recovery without ever re-inserting the original order.
    private void retryIdleInputs(OpticalPlan plan) {
        for(Station station:input.keySet()) {
            MTENanochipAssemblyModuleBase<?> m=machines.get(station);
            MTEHatchVacuumConveyor h=input.get(station);
            if(m.mMaxProgresstime>0 || empty(h) || !empty(output.get(station))) continue;
            for(CircuitComponent c:h.contents.getComponents().keySet()) {
                Map<Station,Integer> targets=plan.demands.get(c);
                if(targets!=null && targets.containsKey(station) && h.contents.getNamedAmount(c,null)>0) {
                    m.scheduleRecipeCheck(RecipeCheckReason.IMMEDIATE);
                    break;
                }
            }
        }
    }

    /** Track real module output once. Apply the batch bonus only at the final transfer to the host. */
    boolean advance(OpticalPlan p,DispatchTile tile) {
        int batch=tile.batch;
        require(batch>0 && batch<=p.batchLimit(),"本批数量异常");
        for(Station station:p.byStation.keySet()) {
            MTENanochipAssemblyModuleBase<?> machine=machines.get(station);
            OrderFluids stock=OrderFluids.of(machine);
            require(stock==null || !stock.pending() || OrderFluids.hasPort(machine),station.label+"ME 输入仓断开");
        }
        retryIdleInputs(p);
        for(Station from:output.keySet()) {
            MTEHatchVacuumConveyor source=output.get(from);
            if(empty(source)) continue;
            for(CircuitComponent c:new ArrayList<>(source.contents.getComponents().keySet())) {
                if(source.contents.getComponents().get(c).isEmpty()) continue;
                boolean finished=p.outputs.containsKey(c);
                require(p.producer.get(c)==from || (finished && (from==Station.MATRIX || from==Station.OPTICS)),
                    "无法识别组件 "+c.name());
                long n=source.contents.getAmount(c);
                require(n>0 && n<=Integer.MAX_VALUE && source.contents.getNamedAmount(c,null)==n,"组件数量或名称异常");
                int sent=tile.sent.getOrDefault(c,0);
                Map<MTEHatchVacuumConveyor,Long> send=new LinkedHashMap<>();
                if(finished) {
                    require(sent+n<=(long)batch*p.outputs.get(c),"成品数量异常");
                    send.put(home,tile.doubleYield && c==p.product && p.isCircuit()?2L*n:n);
                } else {
                    Map<Station,Integer> targets=p.demands.get(c);
                    require(targets!=null,"没有目标仓 "+c.name());
                    long skip=sent,remaining=n;
                    for(Map.Entry<Station,Integer> entry:targets.entrySet()) {
                        long capacity=(long)batch*entry.getValue();
                        if(skip>=capacity) { skip-=capacity; continue; }
                        long take=Math.min(remaining,capacity-skip);
                        send.put(input.get(entry.getKey()),take);
                        remaining-=take;
                        if(remaining==0) break;
                        skip=0;
                    }
                    require(remaining==0,"组件数量超出本单计划");
                }
                for(Map.Entry<MTEHatchVacuumConveyor,Long> move:send.entrySet()) {
                    MTEHatchVacuumConveyor target=move.getKey();
                    long stored=empty(target)?0:target.contents.getAmount(c);
                    require(move.getValue()<=Integer.MAX_VALUE-stored,"目标仓容量不足");
                }
                for(Map.Entry<MTEHatchVacuumConveyor,Long> move:send.entrySet()) {
                    move.getKey().unifyPacket(new CircuitComponentPacket(c,move.getValue(),null));
                    dirty(move.getKey());
                }
                source.contents.getComponents().remove(c);
                if(source.contents.isEmpty()) source.contents=null;
                tile.sent.put(c,sent+(int)n);
                dirty(source); tile.func_70296_d();
                if(empty(source)) break;
            }
        }
        for(Map.Entry<CircuitComponent,Integer> e:p.outputs.entrySet())
            if(e.getValue()*batch!=tile.sent.getOrDefault(e.getKey(),0)) return false;
        for(Station station:p.byStation.keySet()) {
            OrderFluids stock=OrderFluids.of(machines.get(station));
            require(stock==null || !stock.pending(),station.label+"本批有未消耗液体");
        }
        // The host removes real components only as its ejection helper accepts them.
        require(empty(home),"等待主机转换或输出");
        return (p.residueProduced==0 ||
                tile.sent.getOrDefault(CircuitComponent.CollapsingResidue,0)==p.residueProduced*batch)
            && (p.strandsProduced==0 ||
                tile.sent.getOrDefault(CircuitComponent.CosmologicalStrands,0)==p.strandsProduced*batch);
    }
}
