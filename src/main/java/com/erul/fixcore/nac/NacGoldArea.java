package com.erul.fixcore.nac;

import com.gtnewhorizon.structurelib.alignment.enumerable.ExtendedFacing;
import com.gtnewhorizon.structurelib.structure.IStructureDefinition;
import com.gtnewhorizon.structurelib.structure.IStructureWalker;
import com.gtnewhorizons.angelica.api.IBlockAccessExtended;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import gregtech.api.GregTechAPI;
import gregtech.common.tileentities.machines.multi.nanochip.MTENanochipAssemblyComplex;
import gregtech.common.tileentities.machines.multi.nanochip.MTENanochipAssemblyModuleBase;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Arrays;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/** Client-only immutable section masks. Chunk workers never inspect a live machine. */
public final class NacGoldArea {
    private static final Map<DispatchTile,NacGoldArea> active=new IdentityHashMap<>();
    private static volatile NacGoldArea visible=new NacGoldArea(null,null);
    private final World world;
    private final int[] layout;
    private final Long2ObjectOpenHashMap<BitSet> sections=new Long2ObjectOpenHashMap<>();
    private NacGoldArea(World world,int[] layout) { this.world=world;this.layout=layout; }
    static void init() { cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new NacGoldArea(null,null)); }

    private static long key(int x,int y,int z) {
        return (long)(x>>4)<<32 | ((long)(z>>4)&0xffffffL)<<8 | ((y>>4)&255);
    }
    private static int bit(int x,int y,int z) { return (y&15)<<8 | (z&15)<<4 | (x&15); }
    static boolean contains(IBlockAccess view,int x,int y,int z) {
        NacGoldArea snapshot=visible;
        if(snapshot.world==null) return false;
        BitSet mask=snapshot.sections.get(key(x,y,z));
        if(mask==null || !mask.get(bit(x,y,z))) return false;
        if(view instanceof IBlockAccessExtended) return ((IBlockAccessExtended)view).getWorld()==snapshot.world;
        return view==snapshot.world || view instanceof net.minecraft.world.ChunkCache;
    }
    private void add(int x,int y,int z) {
        long k=key(x,y,z);
        BitSet bits=sections.get(k);
        if(bits==null) sections.put(k,bits=new BitSet(4096));
        bits.set(bit(x,y,z));
    }
    private <T> void piece(IStructureDefinition<T> shape,String name,ExtendedFacing facing,
                           int x,int y,int z,int a,int b,int c) {
        shape.iterate(name,world,facing,x,y,z,a,b,c,IStructureWalker.ignoreBlockUnloaded(
            (element,w,i,j,k,u,v,s)->{add(i,j,k);return true;}));
    }
    private void collect(DispatchTile tile) {
        int x=tile.field_145851_c,y=tile.field_145848_d,z=tile.field_145849_e;
        add(x,y,z);
        ExtendedFacing facing=ExtendedFacing.byIndex(layout[0]);
        ForgeDirection front=facing.getDirection();
        DispatchRoom.forEachCasing(layout[1],front,x,y,z,this::add);
        // Same local origin as GT's main structure and module checkPiece calls.
        piece(MTENanochipAssemblyComplex.STRUCTURE_DEFINITION,"main",facing,
            x-2*front.offsetX,y+3,z-2*front.offsetZ,31,40,30);
        for(int i=2;i+4<layout.length;i+=5) {
            int id=layout[i];
            if(id<0 || id>=GregTechAPI.METATILEENTITIES.length) continue;
            Object meta=GregTechAPI.METATILEENTITIES[id];
            if(!(meta instanceof MTENanochipAssemblyModuleBase))continue;
            MTENanochipAssemblyModuleBase<?> m=(MTENanochipAssemblyModuleBase<?>)meta;
            ExtendedFacing f=ExtendedFacing.byIndex(layout[i+1]);
            int mx=layout[i+2],my=layout[i+3],mz=layout[i+4];
            piece(m.getStructureDefinition(),"base",f,mx,my,mz,3,0,0);
            piece(m.getStructureDefinition(),"main",f,mx,my,mz,m.structureOffsetX(),m.structureOffsetY(),m.structureOffsetZ());
        }
    }
    static void sync(DispatchTile tile,int[] layout) {
        World w=tile.func_145831_w();
        if(w==null || w!=Minecraft.func_71410_x().field_71441_e) return;
        NacGoldArea prev=active.get(tile);
        if(layout.length<2) {
            if(active.remove(tile)==null) return;
        } else {
            if(prev!=null && Arrays.equals(layout,prev.layout))return;
            NacGoldArea area=new NacGoldArea(w,layout);
            area.collect(tile);
            active.put(tile,area);
        }
        publish(w);
    }
    @SubscribeEvent public void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END || active.isEmpty()) return;
        World w=Minecraft.func_71410_x().field_71441_e;
        if(active.keySet().removeIf(t->t.func_145831_w()!=w || t.func_145837_r()
                || !w.func_72899_e(t.field_145851_c,t.field_145848_d,t.field_145849_e)
                || w.func_147438_o(t.field_145851_c,t.field_145848_d,t.field_145849_e)!=t))publish(w);
    }
    private static void publish(World w) {
        NacGoldArea before=visible,after=new NacGoldArea(active.isEmpty()?null:w,null);
        for(NacGoldArea area:active.values()) if(area.world==w)
            area.sections.forEach((k,bits)->after.sections.computeIfAbsent(k,unused->new BitSet(4096)).or(bits));
        visible=after;
        if(w==null)return;
        for(long k:after.sections.keySet()) if(before.world!=w || !after.sections.get(k).equals(before.sections.get(k))) refresh(w,k);
        if(before.world==w) for(long k:before.sections.keySet()) if(!after.sections.containsKey(k))refresh(w,k);
    }
    private static void refresh(World w,long k) {
        int x=(int)(k>>32)<<4,y=(int)(k&255)<<4,z=((int)k>>8)<<4;
        if(w.func_72899_e(x,y,z))w.func_147458_c(x+1,y+1,z+1,x+14,y+14,z+14);
    }
}
