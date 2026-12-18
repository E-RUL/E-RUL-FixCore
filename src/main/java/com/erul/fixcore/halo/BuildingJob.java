/*
 * SPDX-FileCopyrightText: 2021 ThetaDev
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: MIT
 */
package com.erul.fixcore.halo;

import java.util.Collections;
import java.util.List;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import static com.erul.fixcore.halo.Settings.Value.LIMIT;

/** Executes the upstream construction, angel and destruction actions from Halo state. */
final class BuildingJob {
    private final BuildingContext context;
    private final BuildingSupplier supplier;
    private final List<BuildingSnapshot> snapshots;
    private int cursor;
    private int changed;
    private boolean stopped;

    BuildingJob(BuildingContext context) {
        this(context, context.core == 2 ? null : InventorySupplier.material(context), 0);
    }

    BuildingJob(BuildingContext context, ItemStack material, int previewMeCount) {
        this.context = context;
        supplier = context.core == 2 ? null : new InventorySupplier(context, material, previewMeCount);
        BuildingAction action = context.core == 1 ? new ActionAngel()
            : context.core == 2 ? new ActionDestruction() : new ActionConstruction();
        if (supplier != null && !supplier.isSupported()) {
            snapshots = Collections.emptyList();
        } else {
            snapshots = action.getSnapshots(context, supplier, context.core == 1 ? 1
                : context.core == 2 ? BuildingContext.DESTRUCTION_BLOCKS
                : context.session.settings.get(LIMIT));
        }
    }

    List<BuildingSnapshot> snapshots() {
        return snapshots;
    }

    boolean current() {
        return !stopped && context.isActive() && context.session.settings.usable(Ability.BUILD, context.player)
            && context.player.field_70170_p.field_73010_i.contains(context.player);
    }

    BuildingSnapshot.Result executeNext() {
        if (!current() || cursor >= snapshots.size()) return BuildingSnapshot.Result.STOP;
        BuildingSnapshot snapshot = snapshots.get(cursor++);
        BuildingSnapshot.Result result;
        try {
            result = snapshot.execute(context, supplier);
        } catch (RuntimeException failure) {
            org.apache.logging.log4j.LogManager.getLogger("erulfixcore")
                .error("Halo building stopped for " + context.player.func_70005_c_(), failure);
            stopped = true;
            return BuildingSnapshot.Result.STOP;
        }
        if (result == BuildingSnapshot.Result.CHANGED) changed++;
        if (result == BuildingSnapshot.Result.STOP) stopped = true;
        return result;
    }

    boolean finished() {
        return stopped || cursor >= snapshots.size();
    }

    void finish() {
        if (supplier != null) supplier.onFinished();
        if (context.player instanceof EntityPlayerMP && changed > 0)
            context.player.func_145747_a(new ChatComponentText("§e全息环 §f本次操作完成，共处理 " + changed + " 格。"));
    }

}
