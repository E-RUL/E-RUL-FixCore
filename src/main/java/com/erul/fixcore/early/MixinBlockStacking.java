package com.erul.fixcore.early;

import cofh.lib.util.helpers.InventoryHelper;
import com.erul.fixcore.compat.BlockStacking;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityHopper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// CoFH delegates shift-clicks to InventoryHelper. Backhand and Hodgepodge add slot checks.
@Mixin(value = { InventoryPlayer.class, Container.class, TileEntityHopper.class, InventoryHelper.class },
    priority = 1100, remap = false)
abstract class MixinBlockStacking {
    @WrapOperation(method = {
        "func_70432_d", "checkStack(Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemStack;)Z",
        "func_75144_a", "func_75135_a", "func_94527_a",
        "mergeItemStack(Ljava/util/List;Lnet/minecraft/item/ItemStack;IIZZ)Z",
        "func_145894_a", "getSpaceSlot(Lnet/minecraft/tileentity/IHopper;Lnet/minecraft/item/ItemStack;)I"
    }, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/item/ItemStack;func_77970_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemStack;)Z"),
        require = 1)
    private static boolean erul$stackBlockTags(ItemStack first, ItemStack second, Operation<Boolean> original) {
        return original.call(first, second) || BlockStacking.differsOnlyByEmptyTag(first, second);
    }
}
