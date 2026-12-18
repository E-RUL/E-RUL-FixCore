package com.erul.fixcore.mixin;

import com.asdflj.wtct.common.item.card.ItemWcwtUpgradeCard;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** WTCT 1.0.63-rc1 queries the block even when the player has no picker card. */
@Pseudo
@Mixin(targets = "com.asdflj.wtct.common.item.card.CardTicker", remap = false)
abstract class MixinWtctBlockPicker {
    @Shadow private static boolean switchEnabled(ItemStack stack, String key) {
        throw new AssertionError();
    }

    @Unique
    private static boolean erul$hasActivePicker(IInventory inventory) {
        for (int i = 0; i < inventory.func_70302_i_(); i++) {
            ItemStack stack = inventory.func_70301_a(i);
            // isInstalled uses openNbtData, which would attach empty tags to unrelated items.
            if (stack == null || stack.func_77978_p() == null || !stack.func_77978_p().func_74764_b("upgrades")) {
                continue;
            }
            if (ItemWcwtUpgradeCard.isInstalled(stack, ItemWcwtUpgradeCard.Kind.BLOCK_PICKER)
                    && switchEnabled(stack, "PickBlock")) return true;
        }
        return false;
    }

    @WrapOperation(method = "pickBlock", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/block/Block;getPickBlock(Lnet/minecraft/util/MovingObjectPosition;"
            + "Lnet/minecraft/world/World;IIILnet/minecraft/entity/player/EntityPlayer;)Lnet/minecraft/item/ItemStack;"))
    private static ItemStack erul$serverPick(Block block, MovingObjectPosition hit, World world,
            int x, int y, int z, EntityPlayer player, Operation<ItemStack> original) {
        if (!erul$hasActivePicker(player.field_71071_by)) return null;
        try {
            // Multipart blocks can supply a custom stack with its own metadata and NBT.
            return original.call(block, hit, world, x, y, z, player);
        } catch (NoSuchMethodError missing) {
            // Forge's default getPickBlock calls Block.getItem, stripped on dedicated servers.
            String method = missing.getMessage();
            if (method == null || !method.contains("net.minecraft.block.Block.func_149694_d(")) throw missing;
            Item item = Item.func_150898_a(block);
            if (item == null) return null;
            // getDamageValue uses the tile entity for GT machines and strips e.g. log orientation.
            return new ItemStack(item, 1, block.func_149643_k(world, x, y, z));
        }
    }
}
