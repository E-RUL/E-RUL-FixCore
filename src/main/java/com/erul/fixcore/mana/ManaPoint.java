package com.erul.fixcore.mana;

import net.minecraft.block.Block;
import net.minecraftforge.fluids.IFluidHandler;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import neuvillette.libertas.blocks.TileManaBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import vazkii.botania.api.mana.*;
import vazkii.botania.api.mana.spark.ISparkAttachable;
import vazkii.botania.common.block.tile.TileRuneAltar;
import vazkii.botania.common.block.tile.mana.TileDistributor;
import vazkii.botania.common.block.tile.mana.TileManaVoid;

/** A coordinate, never a lasting reference to another dimension or chunk. */
final class ManaPoint {
    static final int WAIT=0, SOURCE=1, SINK=2;
    final int dim,x,y,z;
    final String key,block,type;
    final int meta;
    int mode,limit,reserve,priority;
    boolean tank;
    int fluid,side=1,gtId;
    String flower="",flowerName="";
    boolean isFlower() { return !flower.isEmpty(); }
    boolean unlimited() {
        return ("vazkii.botania.common.block.tile.mana.TilePool".equals(type) && meta==1)
                || "fox.spiteful.avaritia.compat.botania.SubTileCheaty".equals(flower);
    }
    boolean ready() { return !tank || fluid==ManaFluid.GTNL || fluid==ManaFluid.TST; }
    static boolean accepts(TileEntity t) {
        return t instanceof IManaReceiver || FlowerPriority.flower(t)!=null || t instanceof IFluidHandler;
    }
    private static String species(TileEntity t) {
        Object f=FlowerPriority.flower(t);
        return f==null?"":f.getClass().getName();
    }
    private static int machine(TileEntity t) {
        return t instanceof IGregTechTileEntity?((IGregTechTileEntity)t).getMetaTileID():0;
    }
    boolean broken,extractable;
    String alias="",status="等待";
    int demand, withdrawn;

    ManaPoint(TileEntity tile) {
        dim=tile.func_145831_w().field_73011_w.field_76574_g;
        x=tile.field_145851_c; y=tile.field_145848_d; z=tile.field_145849_e;
        key=key(dim,x,y,z);
        type=tile.getClass().getName();
        block=Block.field_149771_c.func_148750_c(tile.func_145838_q());
        meta=tile.func_145832_p();
        flower=species(tile);
        if (isFlower()) flowerName=((vazkii.botania.common.block.tile.TileSpecialFlower)tile).subTileName;
        tank=!(tile instanceof IManaReceiver) && !isFlower() && tile instanceof IFluidHandler;
        gtId=machine(tile);
        extractable=source(tile);
    }
    static String key(int d,int x,int y,int z) { return d+":"+x+","+y+","+z; }
    ManaPoint(NBTTagCompound t) {
        dim=t.func_74762_e("d"); x=t.func_74762_e("x"); y=t.func_74762_e("y"); z=t.func_74762_e("z");
        key=key(dim,x,y,z); block=t.func_74779_i("b"); type=t.func_74779_i("t"); meta=t.func_74762_e("m");
        mode=t.func_74762_e("dir"); limit=Math.max(0,t.func_74762_e("rate"));
        reserve=Math.max(0,t.func_74762_e("keep")); priority=t.func_74762_e("prio");
        tank=t.func_74767_n("tank"); side=t.func_74762_e("side"); fluid=t.func_74762_e("fluid");
        gtId=t.func_74762_e("gtId"); flower=t.func_74779_i("flower"); flowerName=t.func_74779_i("flowerName");
        alias=t.func_74779_i("alias"); broken=t.func_74767_n("lost"); extractable=t.func_74767_n("out");
    }
    NBTTagCompound save() {
        NBTTagCompound t=new NBTTagCompound();
        t.func_74768_a("d",dim); t.func_74768_a("x",x); t.func_74768_a("y",y); t.func_74768_a("z",z);
        t.func_74778_a("b",block); t.func_74778_a("t",type); t.func_74768_a("m",meta);
        t.func_74768_a("dir",mode); t.func_74768_a("rate",limit); t.func_74768_a("keep",reserve);
        t.func_74768_a("prio",priority); t.func_74778_a("alias",alias);
        t.func_74757_a("lost",broken); t.func_74757_a("out",extractable);
        if (tank) {
            t.func_74757_a("tank",true); t.func_74768_a("side",side); t.func_74768_a("fluid",fluid);
        }
        if (gtId!=0) t.func_74768_a("gtId",gtId);
        if (isFlower()) { t.func_74778_a("flower",flower); t.func_74778_a("flowerName",flowerName==null?"":flowerName); }
        return t;
    }
    boolean source(TileEntity t) {
        return tank || isFlower() || t instanceof IManaPool || t instanceof IManaCollector || t instanceof IManaSpreader;
    }
    WorldServer world() {
        WorldServer w=DimensionManager.getWorld(dim);
        return w!=null && w.func_72899_e(x,y,z) ? w : null;
    }
    TileEntity resolve(ManaTile hub) {
        if (broken) { status="已失效"; return null; }
        WorldServer w=world();
        if (w==null) { status="未加载"; return null; }
        TileEntity t=w.func_147438_o(x,y,z);
        if (t==null || !type.equals(t.getClass().getName())
                || (isFlower() ? !flower.equals(species(t)) : tank ? !(t instanceof IFluidHandler) : !(t instanceof IManaReceiver))
                || gtId!=0 && machine(t)!=gtId
                || !block.equals(Block.field_149771_c.func_148750_c(w.func_147439_a(x,y,z)))
                || (t instanceof IManaPool && w.func_72805_g(x,y,z)!=meta)) {
            broken=true; status="已失效"; hub.func_70296_d(); return null;
        }
        if (t.func_145837_r()) { status="未加载"; return null; }
        extractable=source(t);
        if (!ManaAccess.allowed(hub.owner,w,x,y,z)) { status="无权限"; return null; }
        status=!ready()?"待选流体":mode==WAIT?"待设置":"就绪";
        if (mode==SOURCE && unlimited()) status="无限源";
        else if (isFlower() && mode==SOURCE) FlowerPriority.track(t);
        return t;
    }
    // Only known storage interfaces support negative transfers. Never debit a consumer.
    int pull(TileEntity tile,int max) {
        if (!extractable || max<=0 || !ready()) return 0;
        if (tank || isFlower()) {
            int taken=tank?ManaFluid.drain((IFluidHandler)tile,this,max):FlowerPriority.pull(tile,max,reserve);
            status=taken>0?"抽取中":tank?"无法抽取":"已保留";
            return taken;
        }
        IManaReceiver r=(IManaReceiver)tile;
        int before=r.getCurrentMana();
        if (before<=reserve) { status="已保留"; return 0; }
        int n=Math.min(max,before-reserve);
        r.recieveMana(-n);
        int actual=Math.max(0,Math.min(n,before-r.getCurrentMana()));
        if (actual>0) ((TileEntity)r).func_70296_d();
        status=actual>0?"抽取中":"暂停";
        return actual;
    }
    int refund(TileEntity tile,int unused) {
        if (tank) return ManaFluid.fill((IFluidHandler)tile,this,unused,true);
        if (isFlower()) return FlowerPriority.refund(tile,unused);
        IManaReceiver r=(IManaReceiver)tile;
        int before=r.getCurrentMana();
        r.recieveMana(unused);
        return Math.max(0,Math.min(unused,r.getCurrentMana()-before));
    }
    int space(TileEntity tile) {
        if (isFlower() || !ready()) return 0;
        if (tank) {
            int free=ManaFluid.fill((IFluidHandler)tile,this,limit==0?Integer.MAX_VALUE:limit,false);
            if (free==0) status="不可灌入";
            return free;
        }
        IManaReceiver r=(IManaReceiver)tile;
        if (r.isFull() || !r.canRecieveManaFromBursts()) { status="满或待机"; return 0; }
        int have=Math.max(0,r.getCurrentMana());
        int free=Integer.MAX_VALUE-have;
        if (r instanceof TileManaBase) free=Math.max(0,((TileManaBase)r).getMaxMana()-have);
        else if (r instanceof vazkii.botania.common.block.tile.mana.TileRFGenerator) free=Math.max(0,1280-have);
        else if (r instanceof ISparkAttachable) free=Math.min(free,((ISparkAttachable)r).getAvailableSpaceForMana());
        else if (r instanceof IManaCollector) free=Math.min(free,((IManaCollector)r).getMaxMana()-have);
        else if (r instanceof TileRuneAltar) free=Math.min(free,((TileRuneAltar)r).getTargetMana()-have);
        return Math.max(0,Math.min(free,limit==0?Integer.MAX_VALUE:limit));
    }
    int push(TileEntity tile,int n) {
        if (tank) {
            int filled=ManaFluid.fill((IFluidHandler)tile,this,n,true);
            status=filled>0?"灌入中":"不可灌入";
            return filled;
        }
        IManaReceiver r=(IManaReceiver)tile;
        int before=r.getCurrentMana();
        r.recieveMana(n);
        // Void and relay blocks consume the offer without retaining it locally.
        int actual=r instanceof TileManaVoid || r instanceof TileDistributor ? n :
            Math.max(0,Math.min(n,r.getCurrentMana()-before));
        if (actual>0) ((TileEntity)r).func_70296_d();
        status=actual>0?"输入中":"待机";
        return actual;
    }
}