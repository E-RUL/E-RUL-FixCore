package com.erul.fixcore.mana;

import java.util.ArrayList;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

public final class ManaBlock extends BlockContainer {
    private IIcon top,bottom;
    public ManaBlock() {
        super(Material.field_151576_e);
        func_149663_c("erulfixcore.mana_distributor");
        func_149647_a(CreativeTabs.field_78026_f);
        func_149711_c(2.5f);
        func_149752_b(10f);
    }
    @Override public TileEntity func_149915_a(World w,int meta) { return new ManaTile(); }
    @Override @SideOnly(Side.CLIENT) public void func_149651_a(IIconRegister atlas) {
        field_149761_L=atlas.func_94245_a("erulfixcore:mana_side");
        top=atlas.func_94245_a("erulfixcore:mana_top");
        bottom=atlas.func_94245_a("erulfixcore:mana_base");
    }
    @Override @SideOnly(Side.CLIENT) public IIcon func_149691_a(int side,int meta) {
        return side==0?bottom:side==1?top:field_149761_L;
    }
    @Override public void func_149689_a(World w,int x,int y,int z,EntityLivingBase who,ItemStack stack) {
        if (w.field_72995_K) return;
        ManaTile t=(ManaTile)w.func_147438_o(x,y,z);
        if (stack.func_77942_o() && stack.func_77978_p().func_74764_b("Hub"))
            t.restore(stack.func_77978_p().func_74775_l("Hub"));
        if (t.owner.isEmpty() && who!=null) t.owner=who.func_110124_au().toString();
        t.func_70296_d();
    }
    @Override public boolean func_149727_a(World w,int x,int y,int z,EntityPlayer p,int side,float a,float b,float c) {
        if (p instanceof EntityPlayerMP && !w.field_72995_K)
            ManaNetwork.open((EntityPlayerMP)p,(ManaTile)w.func_147438_o(x,y,z));
        return true;
    }

    // Forge harvest calls getDrops after removedByPlayer. Keep the tile alive until then.
    public boolean removedByPlayer(World w,EntityPlayer p,int x,int y,int z,boolean harvest) {
        return harvest || w.func_147468_f(x,y,z);
    }
    @Override public void func_149636_a(World w,EntityPlayer p,int x,int y,int z,int meta) {
        super.func_149636_a(w,p,x,y,z,meta);
        if (w.func_147439_a(x,y,z)==this) w.func_147468_f(x,y,z);
    }
    public boolean canSilkHarvest(World w,EntityPlayer p,int x,int y,int z,int meta) { return false; }
    public ArrayList<ItemStack> getDrops(World w,int x,int y,int z,int meta,int fortune) {
        ArrayList<ItemStack> drops=new ArrayList<>();
        TileEntity t=w.func_147438_o(x,y,z);
        ItemStack stack=new ItemStack(this,1,0);
        if (t instanceof ManaTile) {
            NBTTagCompound tag=new NBTTagCompound();
            tag.func_74782_a("Hub",((ManaTile)t).settings());
            stack.func_77982_d(tag);
        }
        drops.add(stack);
        return drops;
    }
}