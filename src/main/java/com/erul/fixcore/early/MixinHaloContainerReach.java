package com.erul.fixcore.early;

import com.erul.fixcore.halo.Halo;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ContainerEnchantment;
import net.minecraft.inventory.ContainerRepair;
import net.minecraft.inventory.ContainerWorkbench;
import net.minecraft.tileentity.TileEntityBeacon;
import net.minecraft.tileentity.TileEntityBrewingStand;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityDispenser;
import net.minecraft.tileentity.TileEntityEnderChest;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.tileentity.TileEntityHopper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(value={TileEntityChest.class, TileEntityEnderChest.class, TileEntityHopper.class,
    TileEntityBrewingStand.class, TileEntityBeacon.class, TileEntityDispenser.class, TileEntityFurnace.class,
    ContainerWorkbench.class, ContainerRepair.class, ContainerEnchantment.class}, remap=false)
abstract class MixinHaloContainerReach {
    @ModifyConstant(method={"func_70300_a", "func_75145_c", "func_145971_a"},
        constant=@Constant(doubleValue=64.0D), require=1)
    private double erul$containerReach(double original, EntityPlayer player) {
        double reach = Halo.blockReach(player, 0);
        return reach == 0 ? original : Math.max(original, (reach + 2.5) * (reach + 2.5));
    }
}
