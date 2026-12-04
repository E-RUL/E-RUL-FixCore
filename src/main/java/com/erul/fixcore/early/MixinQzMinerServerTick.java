package com.erul.fixcore.early;

import club.heiqi.qz_miner.MyMod;
import club.heiqi.qz_miner.parallel.ParallelTickExecutor;
import club.heiqi.qz_miner.parallel.ParallelTickStage;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.EventBus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FMLCommonHandler.class, remap = false)
abstract class MixinQzMinerServerTick {

    @WrapOperation(method = "onPostServerTick", at = @At(value = "INVOKE",
        target = "Lcpw/mods/fml/common/eventhandler/EventBus;post(Lcpw/mods/fml/common/eventhandler/Event;)Z"),
        require = 1)
    private boolean erulfixcore$closeFailedServerPost(EventBus bus, Event event, Operation<Boolean> post) {
        ParallelTickExecutor executor = MyMod.parallelTickExecutor;
        try {
            return post.call(bus, event);
        } catch (Throwable failure) {
            // Qz Miner's TAIL injection only closes the stage on normal return.
            if (executor != null) {
                try {
                    executor.endStage(ParallelTickStage.SERVER_POST);
                } catch (Throwable cleanupFailure) {
                    if (cleanupFailure != failure) failure.addSuppressed(cleanupFailure);
                }
            }
            throw failure;
        }
    }
}
