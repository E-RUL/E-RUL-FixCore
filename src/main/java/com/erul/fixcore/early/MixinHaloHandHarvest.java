package com.erul.fixcore.early;

import com.erul.fixcore.halo.Halo;
import com.erul.fixcore.halo.HaloMining;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=Block.class, remap=false)
abstract class MixinHaloHandHarvest {
    // CutCorners replaces the normal return value. Only intercept an active override
    // or a single right-click break. All other checks use the pack's original path.
    @Inject(method="canHarvestBlock(Lnet/minecraft/entity/player/EntityPlayer;I)Z",
        at=@At("HEAD"), cancellable=true, require=1)
    private void erul$bareHand(EntityPlayer player, int metadata, CallbackInfoReturnable<Boolean> result) {
        if (player == null || player.field_71075_bZ.field_75098_d) return;
        if (Halo.singleBreak(player)) result.setReturnValue(true);
        else if (HaloMining.overrides(player))
            result.setReturnValue(HaloMining.meetsLevel(player, (Block) (Object) this, metadata));
    }

    // Some tools in the pack report zero native speed even after meeting the level.
    // Calculate the configured speed before Forge applies the held item's modifiers.
    @Inject(method="func_149737_a", at=@At("HEAD"), cancellable=true, require=1)
    private void erul$digSpeed(EntityPlayer player, World world, int x, int y, int z, CallbackInfoReturnable<Float> result) {
        if (player == null || !HaloMining.overrides(player)) return;
        result.setReturnValue(HaloMining.strength(player, (Block) (Object) this, world, x, y, z));
    }
}
