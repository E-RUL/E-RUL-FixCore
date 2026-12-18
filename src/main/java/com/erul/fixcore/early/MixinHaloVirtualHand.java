package com.erul.fixcore.early;

import com.erul.fixcore.halo.HaloHand;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=EntityPlayer.class, remap=false)
abstract class MixinHaloVirtualHand {
    @Inject(method={"func_71045_bC", "func_70694_bm"}, at=@At("HEAD"), cancellable=true, require=2)
    private void erul$virtualHand(CallbackInfoReturnable<ItemStack> result) {
        EntityPlayer player=(EntityPlayer)(Object)this;
        if (player instanceof EntityPlayerMP && HaloHand.hidden(player)) result.setReturnValue(null);
    }
}
