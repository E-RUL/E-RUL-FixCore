package com.erul.fixcore.item;

import com.erul.fixcore.FixCoreMod;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

/** Two independent registry entries so quest icons survive an ItemStack round-trip. */
public final class TestItem extends Item {
    private final boolean animated;

    public static void register() {
        GameRegistry.registerItem(new TestItem("test_item", false), "test_item");
        GameRegistry.registerItem(new TestItem("test_item_fx", true), "test_item_fx");
    }

    private TestItem(String id, boolean animated) {
        this.animated = animated;
        func_77655_b(FixCoreMod.MODID + "." + id);
        func_77637_a(CreativeTabs.field_78026_f);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void func_94581_a(IIconRegister atlas) {
        field_77791_bV = TestItemSprite.register(atlas, animated);
    }
}
