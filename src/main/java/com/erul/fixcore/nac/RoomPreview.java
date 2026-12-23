package com.erul.fixcore.nac;

import com.gtnewhorizon.structurelib.alignment.constructable.IMultiblockInfoContainer;
import com.gtnewhorizon.structurelib.alignment.enumerable.ExtendedFacing;
import com.gtnewhorizon.structurelib.structure.ISurvivalBuildEnvironment;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/** BlockRenderer6343 indexes StructureLib info containers in an empty preview world. */
public final class RoomPreview implements IMultiblockInfoContainer<DispatchTile> {
    public static void register() {
        RoomPreview preview=new RoomPreview();
        IMultiblockInfoContainer.registerTileClass(DispatchTile.class,preview);
    }
    private boolean preview(DispatchTile tile,ItemStack stack) {
        World world=tile.func_145831_w();
        if(world==null || !world.getClass().getName().startsWith("blockrenderer6343.client.world.")) return false;
        int x=tile.field_145851_c,y=tile.field_145848_d,z=tile.field_145849_e;
        if(world.func_147439_a(x,y,z)!=NacModule.block) world.func_147465_d(x,y,z,NacModule.block,0,3);
        DispatchRoom.preview(tile,stack,world,x,y,z);
        return true;
    }
    public void construct(ItemStack stack,boolean hints,DispatchTile tile,ExtendedFacing facing) {
        if(!preview(tile,stack)) tile.construct(stack,hints);
    }
    public int survivalConstruct(ItemStack stack,int budget,ISurvivalBuildEnvironment env,DispatchTile tile,ExtendedFacing facing) {
        return preview(tile,stack)?-1:tile.survivalConstruct(stack,budget,env);
    }
    public String[] getDescription(ItemStack stack) { return DispatchRoom.description(); }
}
