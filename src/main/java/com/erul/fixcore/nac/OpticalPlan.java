package com.erul.fixcore.nac;

import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.util.GTRecipe;
import gregtech.common.tileentities.machines.multi.nanochip.util.CircuitComponent;
import java.util.*;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import static gregtech.common.tileentities.machines.multi.nanochip.util.CircuitComponent.*;

/** One AE processing pattern. Counts and co-products come from the loaded GT recipe maps. */
public final class OpticalPlan {
    public enum Station {
        MATRIX(RecipeMaps.nanochipAssemblyMatrixRecipes,"组装矩阵"),
        PART(RecipeMaps.nanochipPartProcessorRecipes,"元件预处理"),
        BOARD(RecipeMaps.nanochipBoardProcessorRecipes,"全板浸没"),
        CUT(RecipeMaps.nanochipCuttingChamber,"精度切割"),
        WIRE(RecipeMaps.nanochipWireTracer,"导线追踪"),
        SUPER(RecipeMaps.nanochipSuperconductorSplitter,"超导分离"),
        OPTICS(RecipeMaps.nanochipOpticalOrganizer,"光学优化"),
        FOIL(RecipeMaps.nanochipEncasementWrapper,"卷材卷绕"),
        CASE(RecipeMaps.nanochipEncasementWrapper,"机箱卷绕"),
        ETCH(RecipeMaps.nanochipEtchingArray,"蚀刻阵列"),
        BIO(RecipeMaps.nanochipBiologicalCoordinator,"生物协调"),
        CLEAN(RecipeMaps.nanochipBoardProcessorRecipes,"特殊板浸没");
        final RecipeMap<?> map;
        final String label;
        Station(RecipeMap<?> m,String s) { map=m; label=s; }
        int index(Route route,int count) {
            if(this==CLEAN) return 1;
            // Crystal mainframes use the casing wrapper but never the foil wrapper.
            if(this==CASE && (route!=Route.CRYSTAL || count>1)) return 1;
            return 0;
        }
    }
    public enum Route {
        OPTICAL("光学",OpticalProcessor,OpticalAssembly,OpticalComputer,OpticalMainframe),
        BIOLOGICAL("生物",BiowareProcessor,BiowareAssembly,BiowareComputer,BiowareMainframe),
        WET("湿件",WetwareProcessor,WetwareAssembly,WetwareComputer,WetwareMainframe),
        CRYSTAL("晶体",CrystalProcessor,CrystalAssembly,CrystalComputer,CrystalMainframe),
        SPECIAL("普朗克尺度",PicoCircuit,QuantumCircuit,RawManifoldBud,LostQuantumCircuitRack,
            MacrocosmicStrands,PulsatingWhiteDwarfMatterStrands,PlanckCircuit);
        final String label;
        final List<CircuitComponent> products;
        Route(String label,CircuitComponent... products) { this.label=label; this.products=Arrays.asList(products); }
        private Station[] stations=new Station[0];
        private final Map<Station,Integer> tanks=new EnumMap<>(Station.class);
        int bioMinimum;
        Station[] stations() { return stations; }
        int tanks(Station s) { return tanks.getOrDefault(s,0); }
        private void index(Collection<OpticalPlan> plans) {
            EnumSet<Station> required=EnumSet.noneOf(Station.class);
            tanks.clear();
            bioMinimum=0;
            for(OpticalPlan p:plans) if(p.route==this) {
                bioMinimum=Math.max(bioMinimum,p.bioMinimum);
                required.addAll(p.stations());
                p.byStation.forEach((s,fluids)->tanks.merge(s,fluids.size(),Math::max));
            }
            stations=required.toArray(new Station[0]);
        }
    }
    public final Route route;
    public final CircuitComponent product;
    // All physical exports to track, including side products invisible to AE planning.
    final Map<CircuitComponent,Integer> outputs=new LinkedHashMap<>();
    final Map<CircuitComponent,Integer> surplus=new LinkedHashMap<>();
    final Map<CircuitComponent,Map<Station,Integer>> demands=new LinkedHashMap<>();
    private int bioMinimum;
    private GTRecipe bundleRecipe;
    int residueNeeded, residueProduced, strandsProduced;
    OpticalPlan legacy;
    Set<Station> stations() {
        EnumSet<Station> result=EnumSet.noneOf(Station.class);
        for(Map<Station,Integer> targets:demands.values()) result.addAll(targets.keySet());
        result.addAll(producer.values());
        return result;
    }
    // Only finished circuits. Special-route intermediates and side products stay at base yield.
    boolean isCircuit() {
        return route!=Route.SPECIAL || product==PicoCircuit || product==QuantumCircuit || product==PlanckCircuit;
    }
    public ItemStack[] results() {
        return new ItemStack[]{real(product,outputs.get(product))};
    }
    ItemStack[] allExports() {
        List<ItemStack> result=new ArrayList<>();
        outputs.forEach((c,count)->result.add(real(c,count)));
        return result.toArray(new ItemStack[0]);
    }
    final GTRecipe matrix;
    final Map<CircuitComponent,Station> producer = new LinkedHashMap<>();
    public final Map<CircuitComponent,Integer> raw = new LinkedHashMap<>();
    final Map<Station,List<FluidStack>> byStation = new EnumMap<>(Station.class);
    public final List<FluidStack> liquids = new ArrayList<>();
    final boolean grade4, silicone;
    private final Set<CircuitComponent> visiting = new HashSet<>();

    private OpticalPlan(Route route,CircuitComponent out,GTRecipe matrix,boolean grade4,boolean silicone) {
        this.route=route; this.matrix=matrix; product=out;
        this.grade4=grade4; this.silicone=silicone;
        outputs.put(out,1);
        if(route==Route.OPTICAL) {
            CircuitComponent unfinished=valueOf("ProcessedCircuit"+out.name());
            need(unfinished,Station.OPTICS,1);
            producer.put(unfinished,Station.MATRIX);
        }
    }

    public static List<OpticalPlan> read() {
        Map<String,OpticalPlan> plans=new LinkedHashMap<>();
        for(Route route:Route.values()) for(CircuitComponent out:route.products) {
            boolean rack=out==LostQuantumCircuitRack;
            boolean strand=out==MacrocosmicStrands || out==PulsatingWhiteDwarfMatterStrands;
            if(strand) {
                OpticalPlan p=new OpticalPlan(route,out,null,true,true);
                try {
                    p.residueNeeded=1;
                    p.strands(1);
                    p.validate();
                    plans.put(p.key(),p);
                } catch(IllegalArgumentException | ArithmeticException ex) {
                    org.apache.logging.log4j.LogManager.getLogger("erulfixcore").warn("NAC skipped {}: {}",out,ex.getMessage());
                }
                continue;
            }
            for(GTRecipe r:(rack?Station.ETCH:Station.MATRIX).map.getAllRecipes()) {
                if(!valid(r) || tryGetFromFakeStack(r.mOutputs[0])!=out || r.mOutputs[0].field_77994_a!=1) continue;
                if(r.mOutputs.length!=(rack?2:1)) continue;
                if(out==OpticalProcessor && !contains(r,ProcessedChipOpticalCPU)) continue;
                for(int variant=0;variant<(rack?1:4);variant++) {
                    OpticalPlan p=new OpticalPlan(route,out,r,(variant&1)==0,(variant&2)==0);
                    try {
                        if(rack) {
                            p.rack(r);
                            p.residueProduced=4;
                            p.need(CollapsingResidue,Station.WIRE,4);
                            // Accept saved 1+4+4 patterns and their original in-flight job keys.
                            OpticalPlan old=new OpticalPlan(route,out,r,true,true);
                            old.rack(r);
                            old.strands(4);
                            old.validate();
                            p.legacy=old;
                        }
                        else p.expand(r,1,Station.MATRIX);
                        p.validate();
                        plans.putIfAbsent(p.key(),p);
                    } catch(IllegalArgumentException | ArithmeticException ex) {
                        if(variant==0) org.apache.logging.log4j.LogManager.getLogger("erulfixcore")
                            .warn("NAC skipped {}: {}",out,ex.getMessage());
                    }
                }
            }
        }
        for(Route route:Route.values()) route.index(plans.values());
        return Collections.unmodifiableList(new ArrayList<>(plans.values()));
    }

    private void validate() {
        if(!surplus.isEmpty()) throw new IllegalArgumentException("unused co-product "+surplus);
        if(items().length>32 || liquids.size()>12 || allExports().length>3)
            throw new IllegalArgumentException("terminal capacity");
    }
    private void rack(GTRecipe r) {
        if(tryGetFromFakeStack(r.mOutputs[1])!=CollapsingResidue || r.mOutputs[1].field_77994_a!=4)
            throw new IllegalArgumentException("unexpected rack outputs");
        producer.put(LostQuantumCircuitRack,Station.ETCH);
        producer.put(CollapsingResidue,Station.ETCH);
        expand(r,1,Station.ETCH);
    }
    // Resolve the spool from GT inputs. Residue already exists in the wire
    // tracer (or is produced by the legacy rack job), never bill AE for it.
    private void strands(int units) {
        surplus.put(CollapsingResidue,units);
        outputs.put(MacrocosmicStrands,units);
        outputs.put(PulsatingWhiteDwarfMatterStrands,units);
        produce(MacrocosmicStrands,units);
        produce(PulsatingWhiteDwarfMatterStrands,units);
        if(!Collections.singletonMap(Station.WIRE,units).equals(demands.get(CollapsingResidue))
                || !Integer.valueOf(units).equals(surplus.remove(CosmologicalStrands)))
            throw new IllegalArgumentException("unexpected internal strands");
        strandsProduced=units;
        need(CosmologicalStrands,Station.PART,units);
    }

    private static boolean valid(GTRecipe r) {
        return r.mEnabled && !r.mFakeRecipe && r.mOutputs.length>0 && r.mOutputs[0]!=null
            && r.mFluidOutputs.length==0 && r.mOutputChances==null && r.mInputChances==null && r.mFluidInputChances==null;
    }
    private void need(CircuitComponent c,Station step,int count) {
        demands.computeIfAbsent(c,k->new LinkedHashMap<>()).merge(step,count,Math::addExact);
    }
    private static boolean contains(GTRecipe r,CircuitComponent c) {
        for (ItemStack s:r.mInputs) if (tryGetFromFakeStack(s)==c) return true;
        return false;
    }
    private void expand(GTRecipe r,int count,Station step) {
        for (FluidStack f:r.mFluidInputs) {
            if(f.amount==0) continue; // immersion medium, never a billable input
            if(f.amount<0) throw new IllegalArgumentException("negative fluid");
            // GT checks full volume before applying the calibration discount.
            // Only the coordinator draws from a standing supply, never the matrix.
            if(step==Station.BIO) {
                if(!f.isFluidEqual(gregtech.api.enums.Materials.BioMediumSterilized.getFluid(1)))
                    throw new IllegalArgumentException("unknown coordinator medium");
                bioMinimum=Math.addExact(bioMinimum,Math.multiplyExact(f.amount,count));
                continue;
            }
            add(liquids,f,count);
            add(byStation.computeIfAbsent(step,k->new ArrayList<>()),f,count);
        }
        for(ItemStack s:r.mInputs) {
            CircuitComponent c=tryGetFromFakeStack(s);
            if(c==null || s.field_77994_a<=0) throw new IllegalArgumentException("unknown ingredient");
            int n=Math.multiplyExact(s.field_77994_a,count);
            need(c,step,n);
            if(!c.isProcessed && c.realComponent!=null) {
                raw.merge(c,n,Math::addExact);
                continue;
            }
            if(!visiting.add(c)) throw new IllegalArgumentException("cycle "+c);
            produce(c,n);
            visiting.remove(c);
        }
    }
    private void produce(CircuitComponent c,int n) {
        int available=surplus.getOrDefault(c,0);
        if(available>0) {
            if(n<available) { surplus.put(c,available-n); return; }
            surplus.remove(c);
            n-=available;
            if(n==0) return;
        }
        for(Station station:Station.values()) {
            if(station==Station.MATRIX || station==Station.CASE || station==Station.CLEAN) continue;
            for(GTRecipe r:station.map.getAllRecipes()) {
                if(!valid(r)) continue;
                ItemStack result=null;
                for(ItemStack item:r.mOutputs) if(tryGetFromFakeStack(item)==c) result=item;
                if(result==null) continue;
                if(c==ProcessedAdvancedMainframeCasing && !contains(r,silicone?ProcessedFoilSiliconeRubber:ProcessedFoilStyreneRubber)) continue;
                if(c.name().startsWith("ProcessedFramebox") && r.mFluidInputs.length==1) {
                    String fluid=r.mFluidInputs[0].getFluid().getName();
                    if(fluid.matches("grade[1-8]purifiedwater") && ((fluid.charAt(5)%2==0)!=grade4)) continue;
                }
                int units=result.field_77994_a;
                if(units<=0 || n%units!=0) continue;
                Station source=station;
                if(station==Station.FOIL && !c.name().startsWith("ProcessedFoil")) source=Station.CASE;
                if(station==Station.BOARD && c.name().startsWith("CleansedBoard")) source=Station.CLEAN;
                for(ItemStack item:r.mOutputs) {
                    CircuitComponent other=tryGetFromFakeStack(item);
                    if(other==null) throw new IllegalArgumentException("unknown secondary product");
                    producer.put(other,source);
                    if(other!=c) surplus.merge(other,Math.multiplyExact(n/units,item.field_77994_a),Math::addExact);
                }
                if(product==PlanckCircuit && source==Station.PART && c==BundledStellarHarmonyWire) {
                    // Both externally processed strands are already charged by AE.
                    // Don't require a third, non-exportable local co-product too.
                    // Plan and run this private copy, never mutate the GT map.
                    if(r.mFluidInputs.length!=0 || r.mInputs.length!=3 || !contains(r,CosmologicalStrands))
                        throw new IllegalArgumentException("unexpected stellar wire recipe");
                    bundleRecipe=r.copy().setInputs(Arrays.stream(r.mInputs)
                        .filter(s->tryGetFromFakeStack(s)!=CosmologicalStrands).map(ItemStack::func_77946_l)
                        .toArray(ItemStack[]::new));
                    if(bundleRecipe.mInputs.length!=2) throw new IllegalArgumentException("unexpected stellar inputs");
                    expand(bundleRecipe,n/units,source);
                } else expand(r,n/units,source);
                return;
            }
        }
        throw new IllegalArgumentException("no exact recipe for "+c);
    }
    GTRecipe partRecipe(List<ItemStack> items,GTRecipe original) {
        if(bundleRecipe==null || (original!=null && (original.mOutputs.length==0
                || tryGetFromFakeStack(original.mOutputs[0])!=BundledStellarHarmonyWire))) return original;
        return bundleRecipe.isRecipeInputEqual(false,new FluidStack[0],items.toArray(new ItemStack[0]))?bundleRecipe:null;
    }
    private static void add(List<FluidStack> list,FluidStack f,int n) {
        int amount=Math.multiplyExact(f.amount,n);
        for(FluidStack existing:list) if(existing.isFluidEqual(f)) {
            existing.amount=Math.addExact(existing.amount,amount); return;
        }
        FluidStack copy=f.copy(); copy.amount=amount; list.add(copy);
    }
    static ItemStack real(CircuitComponent c,int n) {
        ItemStack stack=tryGetRealStack(c.getFakeStack(1));
        if(stack==null || stack.field_77994_a!=1) throw new IllegalArgumentException("conversion "+c);
        stack=stack.func_77946_l(); stack.field_77994_a=n; return stack;
    }
    public ItemStack[] items() {
        List<ItemStack> result=new ArrayList<>();
        raw.forEach((c,n)->result.add(real(c,n)));
        return result.toArray(new ItemStack[0]);
    }
    // CCInputConsumer multiplies each component cost as an int. GT sums fluid
    // stacks in a long, so litres do not bound the batch.
    int batchLimit() {
        long largest=1;
        for(int n:outputs.values()) largest=Math.max(largest,n);
        for(Map<Station,Integer> targets:demands.values()) {
            long total=0;
            for(int n:targets.values()) total+=n;
            largest=Math.max(largest,total);
        }
        return (int)(Integer.MAX_VALUE/largest);
    }
    public String key() {
        StringBuilder key=new StringBuilder(product.name()).append(raw);
        for(FluidStack f:liquids) key.append('/').append(f.getFluid().getName()).append('=').append(f.amount).append(f.tag);
        return key.toString();
    }
}
