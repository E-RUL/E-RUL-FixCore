package com.erul.fixcore.nac;

import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import java.util.*;
import java.util.function.*;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/** One homogeneous order. Verify the complete stock before debiting any of it. */
final class DispatchOrder {
    final OpticalPlan plan;
    final long available;
    private final IntConsumer debit;
    private boolean applied;
    private DispatchOrder(OpticalPlan plan,long available,IntConsumer debit) {
        this.plan=plan; this.available=available; this.debit=debit;
    }

    static boolean same(ItemStack a,ItemStack b) {
        return a!=null && b!=null && a.func_77969_a(b) && ItemStack.func_77970_a(a,b);
    }
    static DispatchOrder identify(ICraftingPatternDetails pattern,NacUpgrades upgrades,
                                  Function<OpticalPlan,DispatchOrder> check) {
        if(pattern==null || pattern.isCraftable() || pattern.isInputOnly()) return null;
        IAEStack<?>[] outputs=pattern.getCondensedAEOutputs();
        if(outputs==null || (outputs.length!=1 && outputs.length!=3)) return null;
        outer: for(OpticalPlan current:DispatchTile.plans) {
            // Pre-2.9.72 rack patterns declared all three exports in a 1:4:4 ratio.
            boolean legacy=outputs.length==3;
            OpticalPlan p=legacy?current.legacy:current;
            if(p==null) continue;
            long copies=0;
            for(ItemStack result:legacy?p.allExports():p.results()) {
                boolean found=false;
                for(IAEStack<?> stack:outputs) if(stack instanceof IAEItemStack
                        && same(((IAEItemStack)stack).getItemStack(),result)) {
                    long amount=stack.getStackSize(), n=amount/result.field_77994_a;
                    if(n<=0 || amount%result.field_77994_a!=0 || copies!=0 && copies!=n) continue outer;
                    copies=n; found=true; break;
                }
                if(!found) continue outer;
            }
            DispatchOrder match=check.apply(p);
            if(match==null || copies<=0) continue;
            if(declaredInputs(pattern,p,copies)) return match;
            // AE can advertise the upgraded output. The stock still sets the batch
            // size and OpticalLine applies the bonus exactly once at delivery.
            if(!legacy && copies%2==0 && upgrades!=null && upgrades.doubles(p)
                    && declaredInputs(pattern,p,copies/2)) return match;
        }
        return null;
    }

    // A multiplied pattern must scale its inputs and every co-product together.
    // Its remaining stock can be a partial multiple after an ordinary tank filled up.
    private static boolean declaredInputs(ICraftingPatternDetails pattern,OpticalPlan p,long copies) {
        IAEStack<?>[] inputs=pattern.getCondensedAEInputs();
        ItemStack[] wants=p.items();
        if(inputs==null || inputs.length!=wants.length+p.liquids.size()) return false;
        for(ItemStack want:wants) {
            boolean found=false;
            for(IAEStack<?> input:inputs) if(input instanceof IAEItemStack
                    && same(((IAEItemStack)input).getItemStack(),want)
                    && input.getStackSize()%copies==0 && input.getStackSize()/copies==want.field_77994_a) found=true;
            if(!found) return false;
        }
        for(FluidStack want:p.liquids) {
            boolean found=false;
            for(IAEStack<?> input:inputs) if(input instanceof IAEFluidStack
                    && want.isFluidEqual(((IAEFluidStack)input).getFluidStack())
                    && input.getStackSize()%copies==0 && input.getStackSize()/copies==want.amount) found=true;
            if(!found) return false;
        }
        return true;
    }

    // GT, GTNL and GTNR expose their live stacks, sometimes split over several slots.
    static DispatchOrder match(OpticalPlan p,ItemStack[] in,FluidStack[] liquid) {
        Map<ItemStack,List<ItemStack>> items=new LinkedHashMap<>();
        Map<FluidStack,List<FluidStack>> fluids=new LinkedHashMap<>();
        Set<Object> seen=Collections.newSetFromMap(new IdentityHashMap<>());
        long batches=-1;
        for(ItemStack want:p.items()) {
            List<ItemStack> group=new ArrayList<>();
            long total=0;
            for(ItemStack actual:in) if(same(actual,want)) {
                if(actual.field_77994_a<=0 || !seen.add(actual)) return null;
                group.add(actual); total+=actual.field_77994_a;
            }
            if(total<=0 || total%want.field_77994_a!=0) return null;
            if(batches<0) batches=total/want.field_77994_a;
            if(batches!=total/want.field_77994_a) return null;
            items.put(want,group);
        }
        if(batches<=0 || seen.size()!=in.length) return null;
        for(FluidStack want:p.liquids) {
            List<FluidStack> group=new ArrayList<>();
            long total=0;
            for(FluidStack actual:liquid) if(actual!=null && actual.isFluidEqual(want)) {
                if(actual.amount<=0 || !seen.add(actual)) return null;
                group.add(actual); total+=actual.amount;
            }
            if(total%want.amount!=0 || total/want.amount!=batches) return null;
            fluids.put(want,group);
        }
        if(seen.size()!=in.length+liquid.length) return null;
        return new DispatchOrder(p,batches,n->{
            items.forEach((want,group)->{
                long left=(long)n*want.field_77994_a;
                for(ItemStack stack:group) {
                    int used=(int)Math.min(left,stack.field_77994_a);
                    stack.field_77994_a-=used; left-=used;
                }
            });
            fluids.forEach((want,group)->{
                long left=(long)n*want.amount;
                for(FluidStack stack:group) {
                    int used=(int)Math.min(left,stack.amount);
                    stack.amount-=used; left-=used;
                }
            });
        });
    }

    // TT's processing inventory includes shared supplies. Only the private order
    // stores belong to the pattern and their quantities may exceed Integer.MAX_VALUE.
    static DispatchOrder matchLong(OpticalPlan p,int itemTypes,int fluidTypes,
            ToLongFunction<ItemStack> items,ToLongFunction<FluidStack> fluids,IntConsumer debit) {
        ItemStack[] wants=p.items();
        if(itemTypes!=wants.length || fluidTypes!=p.liquids.size()) return null;
        long batches=-1;
        for(ItemStack want:wants) {
            long total=items.applyAsLong(want);
            if(total<=0 || total%want.field_77994_a!=0) return null;
            if(batches<0) batches=total/want.field_77994_a;
            if(batches!=total/want.field_77994_a) return null;
        }
        if(batches<=0) return null;
        for(FluidStack want:p.liquids) {
            long total=fluids.applyAsLong(want);
            if(total%want.amount!=0 || total/want.amount!=batches) return null;
        }
        return new DispatchOrder(p,batches,debit);
    }
    void take(int count) {
        if(applied || count<=0 || count>available) throw new IllegalStateException("invalid dispatch count");
        applied=true;
        debit.accept(count);
    }
}
