/*
 * SPDX-FileCopyrightText: 2021 ThetaDev
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: MIT
 */
package com.erul.fixcore.halo;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.world.BlockEvent;
import static com.erul.fixcore.halo.Ability.GUARD;

/** Removes an ordinary block without harvesting, drops or experience. */
final class DestructionSnapshot implements BuildingSnapshot {
    private final BuildingContext.Position position;
    private final Block block;

    private DestructionSnapshot(BuildingContext context, BuildingContext.Position position) {
        this.position = position;
        this.block = context.target;
    }

    static DestructionSnapshot create(BuildingContext context, BuildingContext.Position position) {
        DestructionSnapshot snapshot = new DestructionSnapshot(context, position);
        return snapshot.canRemove(context) ? snapshot : null;
    }

    private boolean canRemove(BuildingContext context) {
        return context.isActive() && !context.session.settings.on(GUARD)
            && context.matches(position)
            && context.world.func_147438_o(position.x, position.y, position.z) == null
            && context.permeable(position.offset(context.face))
            && context.player.func_82247_a(position.x, position.y, position.z, context.face.ordinal(), null)
            && context.world.func_72962_a(context.player, position.x, position.y, position.z);
    }

    @Override
    public Result execute(BuildingContext context, BuildingSupplier supplier) {
        if (!(context.player instanceof EntityPlayerMP) || !canRemove(context)) return Result.SKIPPED;
        EntityPlayerMP player = (EntityPlayerMP) context.player;
        BlockEvent.BreakEvent event;
        try (HaloMining.BuildingRemovalScope ignored = HaloMining.beginBuildingRemoval()) {
            event = ForgeHooks.onBlockBreakEvent(context.world,
                player.field_71134_c.func_73081_b(), player, position.x, position.y, position.z);
        }
        if (event == null || event.isCanceled() || !context.isActive() || !canRemove(context)) return Result.SKIPPED;
        return context.world.func_147468_f(position.x, position.y, position.z)
            && context.world.func_147437_c(position.x, position.y, position.z) ? Result.CHANGED : Result.SKIPPED;
    }

    @Override
    public BuildingContext.Position getPosition() {
        return position;
    }

    @Override
    public Block getMaterialBlock() {
        return block;
    }
}
