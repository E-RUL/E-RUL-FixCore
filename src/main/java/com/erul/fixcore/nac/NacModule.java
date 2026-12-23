package com.erul.fixcore.nac;

import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import com.gtnewhorizons.modularui.api.UIInfos;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

public final class NacModule extends BlockContainer {
    public static final String ID = "nac_dispatch";
    public static NacModule block;

    public static void register() {
        block = new NacModule();
        cpw.mods.fml.common.event.FMLInterModComms.sendMessage("Waila","register","com.erul.fixcore.nac.RoomWaila.register");
        GameRegistry.registerBlock(block, ID);
        GameRegistry.registerTileEntity(DispatchTile.class, "erulfixcore:" + ID);
    }

    private NacModule() {
        super(Material.field_151576_e);
        func_149663_c("erulfixcore." + ID);
        func_149658_d("erulfixcore:" + ID);
        func_149647_a(CreativeTabs.field_78026_f);
        func_149711_c(4f);
        func_149715_a(.8f);
        func_149752_b(15f);
    }

    @Override public TileEntity func_149915_a(World w, int meta) { return new DispatchTile(); }

    // Player yaw 0/90/180/270 looks south/west/north/east respectively.
    private static final int[] FRONT={2,5,3,4};

    @Override public void func_149689_a(World w,int x,int y,int z,EntityLivingBase who,ItemStack stack) {
        super.func_149689_a(w,x,y,z,who,stack);
        if(who!=null) {
            int quadrant=MathHelper.func_76128_c(who.field_70177_z*4.0F/360.0F+0.5F)&3;
            w.func_72921_c(x,y,z,FRONT[quadrant],2);
        }
    }

    @SideOnly(Side.CLIENT) private IIcon sidePanel,rear,cap,base;

    @SideOnly(Side.CLIENT)
    @Override public void func_149651_a(IIconRegister atlas) {
        super.func_149651_a(atlas);
        NacGoldAtlas.register(atlas);
        String prefix="erulfixcore:"+ID+"_";
        sidePanel=atlas.func_94245_a(prefix+"side");
        rear=atlas.func_94245_a(prefix+"rear");
        cap=atlas.func_94245_a(prefix+"top");
        base=atlas.func_94245_a(prefix+"base");
    }

    @SideOnly(Side.CLIENT)
    @Override public IIcon func_149691_a(int side,int meta) {
        int front=meta>=2 && meta<=5?meta:3;
        if(side==front) return field_149761_L;
        if(side<2) return side==0?base:cap;
        return side==(front^1)?rear:sidePanel;
    }

    @Override public boolean func_149727_a(World w, int x, int y, int z, EntityPlayer player, int side,
            float hitX, float hitY, float hitZ) {
        if (!w.field_72995_K && w.func_147438_o(x,y,z) instanceof DispatchTile)
            UIInfos.TILE_MODULAR_UI.open(player,w,x,y,z);
        return true;
    }
}
