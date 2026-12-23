package com.erul.fixcore.mana;

import java.util.*;
import net.minecraft.tileentity.TileEntity;
import vazkii.botania.api.subtile.ManaHelper;
import vazkii.botania.api.subtile.SubTileGenerating;
import vazkii.botania.common.block.tile.TileSpecialFlower;

/** Server-thread scheduling only. No replacement collector, fake mana or forced chunk loads. */
public final class FlowerPriority {
    private static final Set<ManaTile> hubs=new LinkedHashSet<>();
    private static final Set<SubTileGenerating> pending=new LinkedHashSet<>();
    private static Set<SubTileGenerating> active=new HashSet<>(), seen=new HashSet<>();
    private static boolean releasing;

    static SubTileGenerating flower(TileEntity t) {
        if (!(t instanceof TileSpecialFlower)) return null;
        Object f=((TileSpecialFlower)t).getSubTile();
        return f instanceof SubTileGenerating?(SubTileGenerating)f:null;
    }
    static void track(TileEntity tile) {
        SubTileGenerating f=flower(tile);
        if (f!=null) seen.add(f);
    }
    static void queue(ManaTile hub) { hubs.add(hub); }
    public static boolean defer(SubTileGenerating f) {
        TileEntity t=ManaHelper.getSupertile(f);
        if (t==null || t.func_145831_w()==null || t.func_145831_w().field_72995_K
                || releasing || (!active.contains(f) && !seen.contains(f))) return false;
        pending.add(f);
        return true;
    }
    static void finish() {
        // Across dimensions, either the hub or the flower can tick first.
        // Drain only once, after all blocks ticked, before the normal collector receives the rest.
        try {
            for (ManaTile hub:hubs) {
                if (!hub.func_145837_r() && hub.func_145831_w().func_72899_e(hub.field_145851_c,hub.field_145848_d,hub.field_145849_e)
                        && hub.func_145831_w().func_147438_o(hub.field_145851_c,hub.field_145848_d,hub.field_145849_e)==hub)
                    hub.transfer();
            }
            releasing=true;
            for (SubTileGenerating f:pending) {
                TileEntity t=ManaHelper.getSupertile(f);
                if (t!=null && !t.func_145837_r() && flower(t)==f) f.emptyManaIntoCollector();
            }
        } finally {
            releasing=false;
            pending.clear(); hubs.clear();
            active.clear();
            Set<SubTileGenerating> old=active; active=seen; seen=old;
        }
    }
    static void reset() {
        hubs.clear(); pending.clear(); active.clear(); seen.clear(); releasing=false;
    }
    static int pull(TileEntity tile,int max,int reserve) {
        SubTileGenerating f=flower(tile);
        if (f==null) return 0;
        int stored=ManaHelper.getMana(f);
        if (stored<=reserve) return 0;
        int amount=Math.min(max,stored-reserve);
        ManaHelper.setMana(f,stored-amount);
        tile.func_70296_d();
        return amount;
    }
    static int refund(TileEntity tile,int n) {
        SubTileGenerating f=flower(tile);
        if (f==null) return 0;
        int before=ManaHelper.getMana(f);
        f.addMana(n);
        return Math.max(0,Math.min(n,ManaHelper.getMana(f)-before));
    }
}