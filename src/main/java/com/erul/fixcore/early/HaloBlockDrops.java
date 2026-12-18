package com.erul.fixcore.early;

import java.util.ArrayList;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value=Block.class, remap=false)
public interface HaloBlockDrops {
    @Invoker("getHarvestLevel")
    int erul$harvestLevel(int metadata);

    @Invoker("getDrops")
    ArrayList<ItemStack> erul$getDrops(World world, int x, int y, int z, int metadata, int fortune);
}
