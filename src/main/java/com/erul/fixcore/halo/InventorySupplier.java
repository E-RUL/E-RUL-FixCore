/*
 * SPDX-FileCopyrightText: 2021 ThetaDev
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: MIT
 */
package com.erul.fixcore.halo;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.Loader;
import xonin.backhand.api.core.BackhandUtils;

/** Plans with real inventory and ME counts, then leases one real item for each placement. */
final class InventorySupplier implements BuildingSupplier {
    private final EntityPlayer player;
    private final int heldSlot;
    private final Halo.Session session;
    private final ItemStack material;
    private final boolean aeEnabled;
    private final NBTTagCompound binding;
    private int remaining;
    private boolean aeMaterialTaken;

    InventorySupplier(BuildingContext context, ItemStack material, int previewMeCount) {
        player = context.player;
        heldSlot = player.field_71071_by.field_70461_c;
        session = context.session;
        this.material = material;
        aeEnabled = context.core == 0 && session.settings.on(Ability.SUPPLY);
        binding = aeEnabled && session.aeBinding != null
            ? (NBTTagCompound) session.aeBinding.func_74737_b() : null;
        if (material == null) return;
        if (player.field_71075_bZ.field_75098_d) {
            remaining = BuildingContext.MAX_BLOCKS;
            return;
        }
        ItemStack[] inventory = player.field_71071_by.field_70462_a;
        ItemStack offhand = offhand(player);
        long count = 0;
        boolean countedOffhand = false;
        for (int slot = 0; slot < inventory.length; slot++) {
            ItemStack stack = inventory[slot];
            if (slot == heldSlot || !sameMaterial(stack, material) || stack.field_77994_a <= 0) continue;
            count += stack.field_77994_a;
            countedOffhand |= stack == offhand;
        }
        if (!countedOffhand && sameMaterial(offhand, material) && offhand.field_77994_a > 0)
            count += offhand.field_77994_a;
        if (aeEnabled) {
            count += player instanceof EntityPlayerMP
                ? AeBinding.available((EntityPlayerMP) player, session, material, BuildingContext.MAX_BLOCKS)
                : previewMeCount;
        }
        remaining = (int) Math.min(BuildingContext.MAX_BLOCKS, count);
    }

    static ItemStack material(BuildingContext context) {
        ItemStack selected = offhand(context.player);
        BuildingMaterial placement = BuildingMaterial.from(selected);
        if (placement == null && context.core != 1) {
            Item item = Item.func_150898_a(context.target);
            selected = item == null ? null
                : new ItemStack(item, 1, context.target.func_149643_k(
                    context.world, context.origin.x, context.origin.y, context.origin.z));
            placement = BuildingMaterial.from(selected);
        }
        return placement == null ? null : placement.stack;
    }

    private static ItemStack offhand(EntityPlayer player) {
        return Loader.isModLoaded("backhand") ? BackhandUtils.getOffhandItem(player) : null;
    }

    @Override
    public boolean isSupported() {
        return material != null;
    }

    @Override
    public boolean hasRemaining() {
        return remaining > 0;
    }

    @Override
    public PlacementSnapshot getPlaceSnapshot(BuildingContext context, BuildingContext.Position source,
                                               BuildingContext.Position destination) {
        if (!hasRemaining()) return null;
        PlacementSnapshot snapshot = PlacementSnapshot.create(context, source, destination, material);
        if (snapshot != null) remaining--;
        return snapshot;
    }

    private int findMaterialSlot() {
        ItemStack[] inventory = player.field_71071_by.field_70462_a;
        for (int slot = 9; slot < Math.min(36, inventory.length); slot++) {
            if (hasMaterial(slot)) return slot;
        }
        for (int slot = 0; slot < inventory.length; slot++) {
            if (hasMaterial(slot)) return slot;
        }
        return -1;
    }

    @Override
    public MaterialLease takeOne(ItemStack required) {
        if (!sameMaterial(material, required) || player.field_70170_p.field_72995_K) return null;
        if (player.field_71075_bZ.field_75098_d) return new MaterialLease(player, -1, material);
        if (aeEnabled && player instanceof EntityPlayerMP) {
            EntityPlayerMP serverPlayer = (EntityPlayerMP) player;
            ItemStack acquired = AeBinding.extractOne(serverPlayer, session, material);
            if (acquired != null) {
                aeMaterialTaken = true;
                return new MaterialLease(serverPlayer, session, acquired, binding);
            }
        }
        int slot = findMaterialSlot();
        if (slot < 0) {
            ItemStack offhand = offhand(player);
            if (!sameMaterial(offhand, material) || offhand.field_77994_a <= 0) return null;
            MaterialLease lease = new MaterialLease(player, -2, offhand);
            if (--offhand.field_77994_a == 0) BackhandUtils.setPlayerOffhandItem(player, null);
            return lease;
        }
        ItemStack stack = player.field_71071_by.field_70462_a[slot];
        MaterialLease lease = new MaterialLease(player, slot, stack);
        if (--stack.field_77994_a == 0) player.field_71071_by.field_70462_a[slot] = null;
        player.field_71071_by.func_70296_d();
        return lease;
    }

    private boolean hasMaterial(int slot) {
        // A queued job may outlive a hotbar switch. Never debit the temporary placement stack.
        if (slot == heldSlot || slot == player.field_71071_by.field_70461_c) return false;
        ItemStack stack = player.field_71071_by.field_70462_a[slot];
        return stack != null && stack.field_77994_a > 0 && sameMaterial(stack, material);
    }

    @Override
    public void onFinished() {
        if (!aeMaterialTaken || !(player instanceof EntityPlayerMP)) return;
        aeMaterialTaken = false;
        if (AeBinding.available((EntityPlayerMP) player, session, material, 1) == 0)
            ((EntityPlayerMP) player).func_145747_a(new net.minecraft.util.ChatComponentText(
                "§e全息环 §fME 中已没有可用的建材。"));
    }

    static boolean sameMaterial(ItemStack first, ItemStack second) {
        return first != null && second != null && first.func_77969_a(second) && ItemStack.func_77970_a(first, second);
    }
}
