package com.erul.fixcore.early;

import com.erul.fixcore.halo.Ability;
import com.erul.fixcore.halo.Effects;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=EnchantmentHelper.class,remap=false)
abstract class MixinHaloDrops {
    @Inject(method="func_77502_d",at=@At("RETURN"),cancellable=true,require=0)
    private static void erulSilk(EntityLivingBase entity, CallbackInfoReturnable<Boolean> result) {
        if (Effects.mine(entity,Ability.SILK)) result.setReturnValue(true);
    }

    @Inject(method="func_77517_e",at=@At("RETURN"),cancellable=true,require=0)
    private static void erulFortune(EntityLivingBase entity, CallbackInfoReturnable<Integer> result) {
        if (Effects.mine(entity,Ability.FORTUNE)) result.setReturnValue(Math.max(10,result.getReturnValue()));
    }
}
