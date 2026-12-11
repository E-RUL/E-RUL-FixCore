package com.erul.fixcore.ae;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.config.CraftingMode;
import appeng.api.config.SecurityPermissions;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.crafting.ICraftingJob;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.security.PlayerSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import appeng.api.storage.data.IItemList;
import appeng.container.implementations.ContainerCraftConfirm;
import appeng.crafting.fast.CraftingJobFast;
import appeng.crafting.v2.CraftingJobV2;
import appeng.crafting.v2.resolvers.CraftingTask;
import appeng.crafting.v2.resolvers.IgnoreMissingItemResolver.IgnoreMissingItemTask;
import appeng.crafting.v2.resolvers.SimulateMissingItemResolver.ConjureItemTask;
import appeng.me.cache.CraftingGridCache;
import com.erul.fixcore.mixin.CreativeFastJobAccess;
import java.util.concurrent.Future;
import net.minecraft.entity.player.EntityPlayer;

public final class CreativeCraftingOrder {
    private CreativeCraftingOrder() {}

    @SuppressWarnings("rawtypes")
    public static Future<ICraftingJob> replenish(ContainerCraftConfirm container, IGrid grid, ICraftingJob<?> job) {
        if (job == null || job.getOutput() == null) return null;
        String error = job.getErrorMessage();
        if (error != null && !error.isEmpty()) return null;

        CraftingMode mode = job.getCraftingMode();
        boolean fast = job instanceof CraftingJobFast;
        if ((!fast && !(job instanceof CraftingJobV2))
            || (mode != CraftingMode.IGNORE_MISSING && !job.isSimulation())) return null;

        boolean active = false;
        for (IGridNode node : grid.getMachines(CreativeCraftingModule.Tile.class)) {
            if (node.isActive()) {
                active = true;
                break;
            }
        }
        if (!active) return null;

        EntityPlayer player = container.getInventoryPlayer().field_70458_d;
        ISecurityGrid security = grid.getCache(ISecurityGrid.class);
        if (security.isAvailable() && (!security.hasPermission(player, SecurityPermissions.CRAFT)
            || !security.hasPermission(player, SecurityPermissions.INJECT))) return null;

        IItemList<IAEStack<?>> missing = missingFrom(job);
        if (missing.isEmpty()) return null;

        IItemList<IAEStack<?>> plan = AEApi.instance().storage().createAEStackList();
        job.populatePlan(plan);
        BaseActionSource source = container.getActionSource();
        if (!(source instanceof PlayerSource)) return null;
        ReplenishmentSource insertion = new ReplenishmentSource((PlayerSource) source);
        IStorageGrid storage = grid.getCache(IStorageGrid.class);
        boolean recalculate = false;
        for (IAEStack<?> entry : missing) {
            if (entry.isSameType(job.getOutput())) continue;
            IAEStack<?> line = plan.findPrecise(entry);
            if (line == null) continue;
            long originallyMissing = entry.getStackSize();
            long required = line.getStackSize();
            if (mode == CraftingMode.IGNORE_MISSING) {
                long ignored = entry.getCountRequestable();
                required += Math.min(Long.MAX_VALUE - required, ignored);
                originallyMissing += Math.min(Long.MAX_VALUE - originallyMissing, ignored);
            }
            if (originallyMissing <= 0 || required <= 0) continue;
            if (entry instanceof IAEItemStack) {
                recalculate |= replenishStack(storage.getItemInventory(), (IAEItemStack) entry, required,
                    originallyMissing, source, insertion);
            } else if (entry instanceof IAEFluidStack) {
                recalculate |= replenishStack(storage.getFluidInventory(), (IAEFluidStack) entry, required,
                    originallyMissing, source, insertion);
            }
        }
        if (!recalculate) return null;

        CraftingGridCache crafting = grid.getCache(ICraftingGrid.class);
        return crafting.beginCraftingJob(container.getWorld(), grid, source, job.getOutput().copy(), mode, fast, null);
    }

    private static <S extends IAEStack<S>> boolean replenishStack(IMEMonitor<S> storage, S entry, long required,
        long originallyMissing, BaseActionSource source, ReplenishmentSource insertion) {
        if (storage == null) return false;
        S request = entry.copy().reset().setStackSize(required);
        S available = storage.extractItems(request, Actionable.SIMULATE, source);
        // The completed plan can be older than the live inventory when two orders finish together.
        long shortfall = Math.min(originallyMissing, required - (available == null ? 0 : available.getStackSize()));
        if (shortfall <= 0) return true;
        S remainder = storage.injectItems(request.setStackSize(shortfall), Actionable.MODULATE, insertion);
        return shortfall < originallyMissing || remainder == null || remainder.getStackSize() < shortfall;
    }

    private static IItemList<IAEStack<?>> missingFrom(ICraftingJob<?> job) {
        IItemList<IAEStack<?>> missing = AEApi.instance().storage().createAEStackList();
        if (job instanceof CraftingJobFast) {
            boolean ignored = job.getCraftingMode() == CraftingMode.IGNORE_MISSING;
            ((CreativeFastJobAccess) job).erul$getMissingIngredients().object2LongEntrySet().forEach(entry -> {
                IAEStack<?> stack = entry.getKey().copy().reset();
                if (ignored) {
                    missing.addRequestable(stack.setCountRequestable(entry.getLongValue()));
                } else {
                    missing.add(stack.setStackSize(entry.getLongValue()));
                }
            });
        } else {
            for (CraftingTask task : ((CraftingJobV2<?>) job).getContext().getResolvedTasks()) {
                if (task instanceof ConjureItemTask || task instanceof IgnoreMissingItemTask) {
                    task.populatePlan(missing);
                }
            }
        }
        return missing;
    }

    public static final class ReplenishmentSource extends PlayerSource {
        private ReplenishmentSource(PlayerSource source) {
            super(source.player, source.via);
        }
    }
}
