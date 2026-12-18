/*
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: MIT
 */
package com.erul.fixcore.halo;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import xonin.backhand.api.core.BackhandUtils;

/** Owns one real material until the corresponding world change commits. */
final class MaterialLease implements AutoCloseable {
    private final EntityPlayer player;
    private final int slot;
    private final ItemStack material;
    private final Halo.Session session;
    private final NBTTagCompound binding;
    private boolean committed;
    private boolean closed;

    MaterialLease(EntityPlayer player, int slot, ItemStack material) {
        this.player = player;
        this.slot = slot;
        this.material = one(material);
        this.session = null;
        this.binding = null;
    }

    MaterialLease(EntityPlayerMP player, Halo.Session session, ItemStack material, NBTTagCompound binding) {
        this.player = player;
        this.slot = -1;
        this.material = one(material);
        this.session = session;
        this.binding = binding == null ? null : (NBTTagCompound) binding.func_74737_b();
    }

    private static ItemStack one(ItemStack stack) {
        ItemStack copy = stack.func_77946_l();
        copy.field_77994_a = 1;
        return copy;
    }

    void commit() {
        committed = true;
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        if (committed) return;
        if (binding != null && player instanceof EntityPlayerMP) {
            EntityPlayerMP serverPlayer = (EntityPlayerMP) player;
            ItemStack remaining = AeBinding.insert(serverPlayer, session, binding, one(material));
            if (remaining == null || remaining.field_77994_a <= 0) return;
            if (player.field_71071_by.func_70441_a(remaining)) return;
            player.func_71019_a(remaining, false);
            return;
        }
        if (slot == -2) {
            ItemStack offhand = BackhandUtils.getOffhandItem(player);
            if (offhand == null) BackhandUtils.setPlayerOffhandItem(player, one(material));
            else if (InventorySupplier.sameMaterial(offhand, material)
                    && offhand.field_77994_a < offhand.func_77976_d()) offhand.field_77994_a++;
            else if (!player.field_71071_by.func_70441_a(one(material))) player.func_71019_a(one(material), false);
            player.field_71071_by.func_70296_d();
            return;
        }
        if (slot < 0) return;
        ItemStack[] inventory = player.field_71071_by.field_70462_a;
        ItemStack current = slot < inventory.length ? inventory[slot] : null;
        if (current == null) inventory[slot] = one(material);
        else if (InventorySupplier.sameMaterial(current, material) && current.field_77994_a < current.func_77976_d())
            current.field_77994_a++;
        else if (!player.field_71071_by.func_70441_a(one(material)))
            player.func_71019_a(one(material), false);
        player.field_71071_by.func_70296_d();
    }
}
