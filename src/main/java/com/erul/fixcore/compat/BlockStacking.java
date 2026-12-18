package com.erul.fixcore.compat;

import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

public final class BlockStacking {
    private BlockStacking() {}

    /** Only a missing root tag and a completely empty root tag are interchangeable. */
    public static boolean differsOnlyByEmptyTag(ItemStack first, ItemStack second) {
        if (first == null || second == null || !(first.func_77973_b() instanceof ItemBlock)
            || !first.func_77969_a(second)) return false;

        NBTTagCompound left = first.func_77978_p();
        NBTTagCompound right = second.func_77978_p();
        if ((left == null) == (right == null)) return false;
        NBTTagCompound present = left != null ? left : right;
        return present.func_82582_d() && first.func_77985_e() && second.func_77985_e();
    }
}
