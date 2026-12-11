package com.erul.fixcore.ae;

import appeng.api.networking.GridFlags;
import appeng.me.helpers.AENetworkProxy;
import appeng.tile.grid.AENetworkTile;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public final class CreativeCraftingModule extends BlockContainer {
    private static final String ID = "creative_crafting_test_module";
    private static CreativeCraftingModule block;

    public static void register() {
        block = new CreativeCraftingModule();
        GameRegistry.registerBlock(block, ID);
        GameRegistry.registerTileEntity(Tile.class, "erulfixcore:" + ID);
    }

    private CreativeCraftingModule() {
        super(Material.field_151573_f);
        func_149663_c("erulfixcore." + ID);
        func_149658_d("appliedenergistics2:BlockCraftingAccelerator");
        func_149711_c(2.2F);
        func_149647_a(CreativeTabs.field_78028_d);
    }

    @Override
    public Tile func_149915_a(World world, int metadata) {
        return new Tile();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int func_149645_b() {
        return 0;
    }

    @Override
    public void func_149689_a(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        if (!world.field_72995_K && placer instanceof EntityPlayer
            && world.func_147438_o(x, y, z) instanceof Tile) {
            Tile tile = (Tile) world.func_147438_o(x, y, z);
            tile.getProxy().setOwner((EntityPlayer) placer);
        }
    }

    public static final class Tile extends AENetworkTile {
        @Override
        protected AENetworkProxy createProxy() {
            AENetworkProxy proxy = new AENetworkProxy(this, "proxy", new ItemStack(block), true);
            proxy.setFlags(GridFlags.REQUIRE_CHANNEL);
            proxy.setIdlePowerUsage(1.0);
            return proxy;
        }
    }
}
