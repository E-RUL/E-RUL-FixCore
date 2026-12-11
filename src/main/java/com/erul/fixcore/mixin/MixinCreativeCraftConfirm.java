package com.erul.fixcore.mixin;

import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingJob;
import appeng.container.implementations.ContainerCraftConfirm;
import com.erul.fixcore.ae.CreativeCraftingOrder;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import net.minecraft.entity.player.EntityPlayer;
import org.apache.logging.log4j.LogManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ContainerCraftConfirm.class, remap = false)
@SuppressWarnings("rawtypes")
public abstract class MixinCreativeCraftConfirm {
    @Shadow private Future<ICraftingJob> job;

    @Unique private IGrid erul$initialGrid;

    @Inject(method = "setJob", at = @At("TAIL"))
    private void erul$rememberOrder(Future<ICraftingJob> future, CallbackInfo ci) {
        ContainerCraftConfirm self = (ContainerCraftConfirm) (Object) this;
        erul$initialGrid = future == null || self.getWorld().field_72995_K ? null : self.getGrid();
    }

    @Inject(method = "func_75142_b", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lappeng/container/implementations/ContainerCraftConfirm;getJob()Ljava/util/concurrent/Future;"))
    private void erul$replenishCurrentOrder(CallbackInfo ci) {
        if (erul$initialGrid == null || job == null || !job.isDone() || job.isCancelled()) return;
        IGrid grid = erul$initialGrid;
        erul$initialGrid = null;
        ContainerCraftConfirm self = (ContainerCraftConfirm) (Object) this;
        EntityPlayer player = self.getInventoryPlayer().field_70458_d;
        if (player.field_71070_bA != self || !self.isValidContainer() || self.getGrid() != grid) return;
        try {
            Future<ICraftingJob> recalculated = CreativeCraftingOrder.replenish(self, grid, job.get());
            // Leave the new future in the same confirmation window and process it through AE2 normally.
            if (recalculated != null) job = recalculated;
        } catch (ExecutionException ignored) {
            // AE2 will report the original calculation failure.
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException failure) {
            LogManager.getLogger("erulfixcore").warn("Could not replenish the current AE crafting order", failure);
        }
    }
}
