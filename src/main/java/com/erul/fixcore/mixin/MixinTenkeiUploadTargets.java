package com.erul.fixcore.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** TenkeiTech 1.1.7 sends up to 512 groups in one message. A VarInt uses 7 bits per byte.
 * Keep the existing list bound and the exact wire representation of counts below 128. */
@Pseudo
@Mixin(targets = "com.tenkeitech.patternupload.PatternUploadNetwork$TargetsPageMessage", remap = false)
public abstract class MixinTenkeiUploadTargets {
    @ModifyArg(method = "toBytes(Lio/netty/buffer/ByteBuf;)V", index = 2,
        at = @At(value = "INVOKE", target = "Lcpw/mods/fml/common/network/ByteBufUtils;writeVarInt(Lio/netty/buffer/ByteBuf;II)V"))
    private int erul$writeTargetCount(int maxBytes) {
        return Math.max(maxBytes, 2);
    }

    @ModifyArg(method = "fromBytes(Lio/netty/buffer/ByteBuf;)V", index = 1,
        at = @At(value = "INVOKE", target = "Lcpw/mods/fml/common/network/ByteBufUtils;readVarInt(Lio/netty/buffer/ByteBuf;I)I"))
    private int erul$readTargetCount(int maxBytes) {
        return Math.max(maxBytes, 2);
    }
}
