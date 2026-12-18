package com.erul.fixcore.early;

import com.erul.fixcore.halo.Ability;
import com.erul.fixcore.halo.Halo;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value=EntityPlayerSP.class,remap=false)
abstract class MixinHaloVertical {
    // Vanilla clears flight on landing and toggles it on a double jump.
    @Redirect(method={"localOnLivingUpdate()V","func_70636_d()V"},require=2,
        at=@At(value="FIELD",opcode=Opcodes.PUTFIELD,target="Lnet/minecraft/entity/player/PlayerCapabilities;field_75100_b:Z"))
    private void erulKeepFlying(PlayerCapabilities abilities,boolean flying) {
        abilities.field_75100_b=flying || abilities.field_75101_c && Halo.active((EntityPlayer)(Object)this,Ability.HOVER);
    }

    // Standing on a block would otherwise send an unchanged abilities packet every tick.
    @Redirect(method={"localOnLivingUpdate()V","func_70636_d()V"},require=2,
        at=@At(value="INVOKE",target="Lnet/minecraft/client/entity/EntityPlayerSP;func_71016_p()V"))
    private void erulSyncFlight(EntityPlayerSP player) {
        if (!Halo.active(player,Ability.HOVER)) player.func_71016_p();
    }

    // Player API moves both flight impulses into localOnLivingUpdate.
    @ModifyConstant(method={"localOnLivingUpdate()V","func_70636_d()V"},constant=@Constant(doubleValue=0.15D),require=2)
    private double erulVertical(double original) {
        return Halo.verticalSpeed((EntityPlayer)(Object)this,original);
    }

    @Redirect(method={"localGetFOVMultiplier()F","func_71151_f()F"},require=1,
        at=@At(value="INVOKE",target="Lnet/minecraft/entity/ai/attributes/IAttributeInstance;func_111126_e()D"))
    private double erulViewSpeed(IAttributeInstance speed) {
        return Halo.viewSpeed(speed);
    }
}
