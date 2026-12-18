/*
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: MIT
 */
package com.erul.fixcore.halo;

import java.util.UUID;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import net.minecraft.block.Block;
import net.minecraft.block.BlockSkull;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.tileentity.TileEntitySkull;
import net.minecraft.util.MathHelper;
import net.minecraftforge.common.util.ForgeDirection;
import com.mojang.authlib.GameProfile;
import gregtech.api.GregTechAPI;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.common.blocks.ItemMachines;

/** Adapts supported real items to placement callbacks; skulls are not ItemBlock in 1.7.10. */
final class BuildingMaterial {
    final Block block;
    final ItemStack stack;
    private final boolean skull;
    private final boolean machine;

    private BuildingMaterial(ItemStack stack, Block block, boolean skull) {
        this.stack = stack.func_77946_l();
        this.stack.field_77994_a = 1;
        this.block = block;
        this.skull = skull;
        this.machine = block == GregTechAPI.sBlockMachines;
    }

    static BuildingMaterial from(ItemStack stack) {
        if (stack == null || stack.field_77994_a <= 0) return null;
        if (stack.func_77973_b() == Items.field_151144_bL
                && stack.func_77960_j() >= 0 && stack.func_77960_j() <= 4)
            return new BuildingMaterial(stack, Blocks.field_150465_bP, true);
        if (!(stack.func_77973_b() instanceof ItemBlock)) return null;
        Block block = Block.func_149634_a(stack.func_77973_b());
        if (block == GregTechAPI.sBlockMachines) {
            int id = stack.func_77960_j();
            return stack.func_77973_b() instanceof ItemMachines && id > 0
                && id < GregTechAPI.METATILEENTITIES.length && GregTechAPI.METATILEENTITIES[id] != null
                    ? new BuildingMaterial(stack, block, false) : null;
        }
        if (block == null || block == Blocks.field_150350_a || block.func_149716_u()) return null;
        return new BuildingMaterial(stack, block, false);
    }

    int getMetadata(BuildingContext context, BuildingContext.Position position) {
        if (skull) return context.face.ordinal();
        if (machine) return GregTechAPI.METATILEENTITIES[stack.func_77960_j()].getTileEntityBaseType();
        return block.func_149660_a(
            context.world, position.x, position.y, position.z, context.face.ordinal(),
            context.hitX, context.hitY, context.hitZ,
            stack.func_77973_b().func_77647_b(stack.func_77960_j()));
    }

    boolean canPlace(BuildingContext context, BuildingContext.Position source, int metadata) {
        if (machine) return true;
        if (!skull) return !block.func_149716_u();
        return context.face != ForgeDirection.DOWN
            && BuildingContext.loaded(context.world, source.x, source.y, source.z)
            && context.world.func_147439_a(source.x, source.y, source.z).func_149688_o().func_76220_a();
    }

    boolean place(BuildingContext context, BuildingContext.Position position, ItemStack heldStack, int metadata) {
        if (!skull) return placeBlockAt(context, position, heldStack, metadata);
        if (!context.world.func_147465_d(position.x, position.y, position.z, block, metadata, 2)) return false;
        if (!(context.world.func_147438_o(position.x, position.y, position.z) instanceof TileEntitySkull)) return false;
        TileEntitySkull tile = (TileEntitySkull) context.world.func_147438_o(position.x, position.y, position.z);
        if (heldStack.func_77960_j() == 3) tile.func_152106_a(getOwner(heldStack));
        else tile.func_152107_a(heldStack.func_77960_j());
        int rotation = context.face == ForgeDirection.UP
            ? MathHelper.func_76128_c(context.player.field_70177_z * 16D / 360D + 0.5D) & 15 : 0;
        tile.func_145903_a(rotation);
        tile.func_70296_d();
        return true;
    }

    private static boolean placeBlockAt(BuildingContext context, BuildingContext.Position position,
                                        ItemStack heldStack, int metadata) {
        try {
            Method method = heldStack.func_77973_b().getClass().getMethod(
                "placeBlockAt", ItemStack.class, net.minecraft.entity.player.EntityPlayer.class,
                net.minecraft.world.World.class, int.class, int.class, int.class, int.class,
                float.class, float.class, float.class, int.class);
            return (Boolean) method.invoke(heldStack.func_77973_b(), heldStack, context.player, context.world,
                position.x, position.y, position.z, context.face.ordinal(), context.hitX, context.hitY, context.hitZ,
                metadata);
        } catch (NoSuchMethodException failure) {
            throw new IllegalStateException("Forge ItemBlock placement callback is unavailable", failure);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Forge ItemBlock placement callback is inaccessible", failure);
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof RuntimeException) throw (RuntimeException) cause;
            if (cause instanceof Error) throw (Error) cause;
            throw new IllegalStateException("Forge ItemBlock placement callback failed", cause);
        }
    }

    boolean allowsTileEntity(BuildingContext context, BuildingContext.Position position) {
        if (machine) return machineId(context.world, position) == stack.func_77960_j();
        return skull && context.world.func_147439_a(position.x, position.y, position.z) == Blocks.field_150465_bP
            && context.world.func_147438_o(position.x, position.y, position.z) instanceof TileEntitySkull;
    }

    static int machineId(net.minecraft.world.World world, BuildingContext.Position position) {
        if (world.func_147439_a(position.x, position.y, position.z) != GregTechAPI.sBlockMachines
                || !(world.func_147438_o(position.x, position.y, position.z) instanceof IGregTechTileEntity)) return -1;
        IGregTechTileEntity tile = (IGregTechTileEntity) world.func_147438_o(position.x, position.y, position.z);
        return tile.getMetaTileEntity() == null ? -1 : tile.getMetaTileID();
    }

    void afterCommit(BuildingContext context, BuildingContext.Position position) {
        if (!skull || context.world.func_147439_a(position.x, position.y, position.z) != Blocks.field_150465_bP
                || !(context.world.func_147438_o(position.x, position.y, position.z) instanceof TileEntitySkull)) return;
        TileEntitySkull tile = (TileEntitySkull) context.world.func_147438_o(position.x, position.y, position.z);
        if (tile.func_145904_a() != 1) return;
        for (int x = (position.x - 2) >> 4; x <= (position.x + 2) >> 4; x++)
            for (int z = (position.z - 2) >> 4; z <= (position.z + 2) >> 4; z++)
                if (!context.world.func_72863_F().func_73149_a(x, z)) return;
        ((BlockSkull) Blocks.field_150465_bP).func_149965_a(context.world, position.x, position.y, position.z, tile);
    }

    private static GameProfile getOwner(ItemStack stack) {
        if (!stack.func_77942_o()) return null;
        NBTTagCompound tag = stack.func_77978_p();
        if (tag.func_150297_b("SkullOwner", 10)) return NBTUtil.func_152459_a(tag.func_74775_l("SkullOwner"));
        String name = tag.func_74779_i("SkullOwner");
        return name.isEmpty() ? null : new GameProfile((UUID) null, name);
    }
}
