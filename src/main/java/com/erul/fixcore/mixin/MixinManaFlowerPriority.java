package com.erul.fixcore.mixin;

import com.erul.fixcore.mana.FlowerPriority;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vazkii.botania.api.subtile.SubTileGenerating;

@Mixin(value=SubTileGenerating.class,remap=false)
public abstract class MixinManaFlowerPriority {
    @Inject(method="emptyManaIntoCollector",at=@At("HEAD"),cancellable=true,require=1)
    private void erul$wirelessFirst(CallbackInfo ci) {
        if (FlowerPriority.defer((SubTileGenerating)(Object)this)) ci.cancel();
    }
}