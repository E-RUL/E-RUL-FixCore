package com.erul.fixcore.mixin;

import appeng.api.config.AccessRestriction;
import appeng.api.storage.IMEInventory;
import appeng.api.storage.data.IAEStack;
import appeng.api.storage.data.IAEStackType;
import appeng.me.storage.StorageBusInventoryHandler;
import appeng.util.target.TileTarget;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.science.gtnl.common.part.PartUniversalStorageBus;
import java.util.function.Supplier;
import net.minecraft.tileentity.TileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = GtnlStorageBusCompatibility.TARGET, remap = false)
abstract class MixinGtnlUniversalStorageBus {

    @WrapOperation(method = "refreshChannels", at = @At(value = "INVOKE",
        target = "Lcom/science/gtnl/common/part/PartUniversalStorageBus;getTarget()Lnet/minecraft/tileentity/TileEntity;"),
        require = 1)
    private TileEntity erulfixcore$captureStorageTarget(PartUniversalStorageBus part, Operation<TileEntity> getTarget,
        @Share("storageTarget") LocalRef<TileTarget> storageTarget) {
        TileTarget captured = TileTarget.capture(getTarget.call(part));
        storageTarget.set(captured);
        // Route a missing or unloaded target through GTNL's existing no-target branch.
        return captured == null ? null : captured.tile();
    }

    @WrapOperation(method = "refreshChannels", at = @At(value = "NEW",
        target = GtnlStorageBusCompatibility.LEGACY_ARGUMENTS + ")L" + GtnlStorageBusCompatibility.HANDLER + ";"),
        require = 1)
    private <T extends IAEStack<T>> StorageBusInventoryHandler<T> erulfixcore$createStorageHandler(
        IMEInventory<T> inventory, IAEStackType<T> stackType, Supplier<AccessRestriction> reshuffleAccess,
        Operation<StorageBusInventoryHandler<T>> legacyConstructor, @Share("storageTarget") LocalRef<TileTarget> target) {
        return new StorageBusInventoryHandler<>(inventory, stackType, reshuffleAccess, target.get());
    }
}
