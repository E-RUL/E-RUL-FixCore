/*
 * SPDX-FileCopyrightText: 2021 ThetaDev
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: MIT
 */
package com.erul.fixcore.halo;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import cpw.mods.fml.common.eventhandler.Event;
import gregtech.api.GregTechAPI;

/** Revalidates each placement, commits native block callbacks, and restores rejected changes. */
final class PlacementSnapshot implements BuildingSnapshot {
    final BuildingContext.Position source;
    final BuildingContext.Position position;
    private final ItemStack material;
    private final BuildingMaterial placement;

    private PlacementSnapshot(BuildingContext.Position source, BuildingContext.Position position, ItemStack material) {
        this.source = source;
        this.position = position;
        this.material = material.func_77946_l();
        this.material.field_77994_a = 1;
        this.placement = BuildingMaterial.from(material);
    }

    static PlacementSnapshot create(BuildingContext context, BuildingContext.Position source,
                                    BuildingContext.Position position, ItemStack material) {
        PlacementSnapshot snapshot = new PlacementSnapshot(source, position, material);
        return snapshot.canPlace(context) ? snapshot : null;
    }

    private boolean canPlace(BuildingContext context) {
        World world = context.world;
        if (!context.isActive() || placement == null || !context.supportsPlacement(source)
                || !BuildingContext.loaded(world, position.x, position.y, position.z)) return false;
        Block previous = world.func_147439_a(position.x, position.y, position.z);
        if (previous.func_149716_u() || previous != net.minecraft.init.Blocks.field_150350_a) return false;
        Block block = placement.block;
        int metadata = placement.getMetadata(context, position);
        AxisAlignedBB cell = AxisAlignedBB.func_72330_a(
            position.x, position.y, position.z, position.x + 1D, position.y + 1D, position.z + 1D);
        if (cell.func_72326_a(context.player.field_70121_D) || collidesWithLivingEntity(world, cell)
                || !placement.canPlace(context, source, metadata)
                || !context.player.func_82247_a(position.x, position.y, position.z, context.face.ordinal(), material)
                || !context.player.func_82247_a(source.x, source.y, source.z, context.face.ordinal(), material))
            return false;
        if (!world.field_72995_K && (!world.func_72962_a(context.player, position.x, position.y, position.z)
                || !world.func_72962_a(context.player, source.x, source.y, source.z))) return false;
        return world.func_147472_a(block, position.x, position.y, position.z, false,
            context.face.ordinal(), null, material);
    }

    @Override
    public Result execute(BuildingContext context, BuildingSupplier supplier) {
        if (!(context.player instanceof EntityPlayerMP) || !canPlace(context)) return Result.SKIPPED;
        EntityPlayerMP player = (EntityPlayerMP) context.player;
        WorldServer world = (WorldServer) context.world;
        if (ForgeBlockSnapshots.capturing(world) || !ForgeBlockSnapshots.list(world).isEmpty()) return Result.STOP;

        int heldSlot = player.field_71071_by.field_70461_c;
        ItemStack originalHeld = player.field_71071_by.field_70462_a[heldSlot];
        ItemStack placedStack = material.func_77946_l();
        placedStack.field_77994_a = 1;
        Block previous = world.func_147439_a(position.x, position.y, position.z);
        int previousMeta = world.func_72805_g(position.x, position.y, position.z);
        MaterialLease lease = null;
        boolean changed = false;
        player.field_71071_by.field_70462_a[heldSlot] = placedStack;
        try {
            PlayerInteractEvent interaction = ForgeEventFactory.onPlayerInteract(
                player,
                context.air ? PlayerInteractEvent.Action.RIGHT_CLICK_AIR : PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK,
                source.x,
                source.y,
                source.z,
                context.face.ordinal(),
                world);
            if (interaction.isCanceled() || interaction.useItem == Event.Result.DENY || !canPlace(context))
                return Result.SKIPPED;
            if (player.func_70694_bm() != placedStack || placedStack.field_77994_a != 1
                    || !InventorySupplier.sameMaterial(placedStack, material)) return Result.STOP;
            lease = supplier.takeOne(material);
            if (lease == null) return Result.STOP;
            boolean accepted = placeBlock(context, placedStack, world, player);
            changed = changed(world, previous, previousMeta);
            if (changed && !accepted) {
                org.apache.logging.log4j.LogManager.getLogger("erulfixcore").warn(
                    "Halo placement returned inconsistent world state at {}, {}, {}",
                    position.x, position.y, position.z);
                return Result.STOP;
            }
            if (accepted && changed) {
                lease.commit();
                placement.afterCommit(context, position);
                return Result.CHANGED;
            }
            return Result.SKIPPED;
        } catch (RuntimeException failure) {
            ForgeBlockSnapshots.capturing(world, false);
            restore(world, new ArrayList<>(ForgeBlockSnapshots.list(world)));
            throw failure;
        } finally {
            changed = changed(world, previous, previousMeta);
            ForgeBlockSnapshots.capturing(world, false);
            ForgeBlockSnapshots.list(world).clear();
            ItemStack afterUse = player.field_71071_by.field_70462_a[heldSlot];
            if (afterUse == placedStack || afterUse == null) {
                player.field_71071_by.field_70462_a[heldSlot] = originalHeld;
            } else if (originalHeld != null && afterUse != originalHeld) {
                // A mod replaced the temporary stack. Keep both the real hand and the returned item.
                player.field_71071_by.field_70462_a[heldSlot] = originalHeld;
                player.field_71071_by.func_70441_a(afterUse);
                if (afterUse.field_77994_a > 0) player.func_71019_a(afterUse, false);
            }
            player.field_71071_by.func_70296_d();
            if (lease != null) {
                if (changed) lease.commit();
                lease.close();
            }
        }
    }

    private boolean placeBlock(BuildingContext context, ItemStack stack, WorldServer world, EntityPlayerMP player) {
        int metadata = placement.getMetadata(context, position);
        if (!placement.canPlace(context, source, metadata)) return false;
        ForgeBlockSnapshots.capturing(world, true);
        boolean accepted;
        try {
            accepted = placement.place(context, position, stack, metadata);
        } finally {
            ForgeBlockSnapshots.capturing(world, false);
        }
        ArrayList<BlockSnapshot> snapshots = new ArrayList<>(ForgeBlockSnapshots.list(world));
        BlockEvent.PlaceEvent event = snapshots.size() > 1
            ? ForgeEventFactory.onPlayerMultiBlockPlace(player, snapshots, context.face)
            : snapshots.isEmpty() ? null : ForgeEventFactory.onPlayerBlockPlace(player, snapshots.get(0), context.face);
        if (!accepted || event != null && event.isCanceled() || !context.isActive()
                || player.field_71071_by.field_70462_a[player.field_71071_by.field_70461_c] != stack) {
            restore(world, snapshots);
            return false;
        }
        for (BlockSnapshot snapshot : snapshots) {
            Block newBlock = world.func_147439_a(snapshot.x, snapshot.y, snapshot.z);
            int newMetadata = world.func_72805_g(snapshot.x, snapshot.y, snapshot.z);
            BuildingContext.Position changedPosition = new BuildingContext.Position(snapshot.x, snapshot.y, snapshot.z);
            AxisAlignedBB collision = newBlock.func_149668_a(world, snapshot.x, snapshot.y, snapshot.z);
            if (newBlock.func_149716_u() && !placement.allowsTileEntity(context, changedPosition)
                    || collision != null && collidesWithLivingEntity(world, collision)) {
                restore(world, snapshots);
                return false;
            }
        }
        ForgeBlockSnapshots.list(world).clear();
        ForgeBlockSnapshots.commit(world, snapshots);
        return true;
    }

    private static void restore(WorldServer world, ArrayList<BlockSnapshot> snapshots) {
        for (int index = snapshots.size() - 1; index >= 0; index--) {
            ForgeBlockSnapshots.restoring(world, true);
            try {
                BlockSnapshot snapshot = snapshots.get(index);
                if (snapshot.getTileEntity() == null
                        && world.func_147439_a(snapshot.x, snapshot.y, snapshot.z) == GregTechAPI.sBlockMachines)
                    world.func_147475_p(snapshot.x, snapshot.y, snapshot.z);
                snapshot.restore(true, false);
            } finally {
                ForgeBlockSnapshots.restoring(world, false);
            }
        }
    }

    private boolean changed(World world, Block previous, int previousMeta) {
        return world.func_147439_a(position.x, position.y, position.z) != previous
            || world.func_72805_g(position.x, position.y, position.z) != previousMeta;
    }

    @Override
    public Block getMaterialBlock() {
        return placement.block;
    }

    @Override
    public BuildingContext.Position getPosition() {
        return position;
    }

    private static boolean collidesWithLivingEntity(World world, AxisAlignedBB box) {
        for (Object entity : world.func_72872_a(EntityLivingBase.class, box))
            if (!((EntityLivingBase) entity).field_70128_L) return true;
        return false;
    }
}
