package com.erul.fixcore.nac;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.networking.security.PlayerSource;
import appeng.api.storage.ICellInventoryHandler;
import appeng.api.storage.IMEInventoryHandler;
import appeng.api.storage.StorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.me.storage.ItemCellInventory;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;

/** Server only. Work on a copy so a failed or partial extraction cannot consume anything. */
final class ResearchPayment {
    private static final String INVALID="背包中没有可用的 AE 物品盘";
    private static final String FAILED="AE 盘读写失败";
    private ResearchPayment() {}

    // A network proxy or a creative handler would not be isolated by copying the stack.
    private static ItemCellInventory open(ItemStack copy) {
        IMEInventoryHandler<?> handler=AEApi.instance().registries().cell().getCellInventory(copy,null,StorageChannel.ITEMS);
        if(!(handler instanceof ICellInventoryHandler)) return null;
        Object inv=((ICellInventoryHandler<?>)handler).getCellInv();
        if(inv==null || inv.getClass()!=ItemCellInventory.class) return null;
        ItemCellInventory cell=(ItemCellInventory)inv;
        return cell.getItemStack()==copy?cell:null;
    }
    private static long extract(ItemCellInventory cell,PlayerSource source,ItemStack want,long amount,Actionable mode) {
        IAEItemStack request=AEApi.instance().storage().createItemStack(want);
        request.setStackSize(amount);
        IAEItemStack got=cell.extractItems(request,mode,source);
        return got!=null && DispatchOrder.same(want,got.getItemStack())?got.getStackSize():0;
    }
    static long[] preview(EntityPlayer player,ItemStack[] needs) {
        long[] counts=new long[needs.length];
        check(player,needs,counts,false);
        return counts;
    }
    static String collect(EntityPlayer player,ItemStack[] needs) {
        return check(player,needs,new long[needs.length],true);
    }
    private static String check(EntityPlayer player,ItemStack[] needs,long[] counts,boolean commit) {
        InventoryPlayer bag=player.field_71071_by;
        // Vanilla main inventory includes the hotbar. Never read armor, cursor, bags or remote storage.
        ItemStack[] slots=bag.field_70462_a;
        ItemStack[] originals=new ItemStack[slots.length], replacements=new ItemStack[slots.length];
        boolean found=false;
        try {
            PlayerSource source=new PlayerSource(player,null);
            for(int slot=0;slot<slots.length;slot++) {
                ItemStack original=slots[slot];
                if(original==null || original.field_77994_a!=1 ||
                    !AEApi.instance().registries().cell().isCellHandled(original)) continue;
                ItemStack copy=original.func_77946_l();
                ItemCellInventory cell=open(copy);
                if(cell==null) continue;
                found=true;
                long[] left=new long[needs.length];
                boolean changed=false;
                for(int i=0;i<needs.length;i++) {
                    ItemStack want=needs[i];
                    long have=extract(cell,source,want,Long.MAX_VALUE,Actionable.SIMULATE);
                    if(have<0) return FAILED;
                    long take=commit?Math.min(have,want.field_77994_a-counts[i]):0;
                    if(take>0) {
                        if(extract(cell,source,want,take,Actionable.MODULATE)!=take) return FAILED;
                        changed=true;
                    }
                    left[i]=have-take;
                    counts[i]+=commit?take:Math.min(have,Long.MAX_VALUE-counts[i]);
                }
                if(!changed) continue;
                ItemCellInventory saved=open(copy);
                if(saved==null) return FAILED;
                for(int i=0;i<needs.length;i++)
                    if(extract(saved,source,needs[i],Long.MAX_VALUE,Actionable.SIMULATE)!=left[i]) return FAILED;
                originals[slot]=original;
                replacements[slot]=copy;
            }
        } catch(RuntimeException e) {
            java.util.Arrays.fill(counts,0);
            return FAILED;
        }
        if(!found) return INVALID;
        if(!commit) return null;
        for(int i=0;i<needs.length;i++) if(counts[i]<needs[i].field_77994_a)
            return "盘内第 "+(i+1)+" 项还差 "+(needs[i].field_77994_a-counts[i])+" 个";
        // No inventory writes before the entire request and all touched slots are verified.
        for(int i=0;i<slots.length;i++)
            if(originals[i]!=null && originals[i]!=slots[i]) return "背包物品已变更";
        for(int i=0;i<slots.length;i++)
            if(replacements[i]!=null) slots[i]=replacements[i];
        return null;
    }
}
