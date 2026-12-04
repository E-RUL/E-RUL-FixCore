package com.erul.fixcore.mixin;

import com.erul.fixcore.TooltipTileNbt;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {
    "me.exz.omniocular.waila.TileEntityHandler",
    "mcp.mobius.waila.api.impl.DataAccessorCommon"
}, remap = false)
abstract class MixinTooltipTileNbt {
    @WrapOperation(method = "getNBTData", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/tileentity/TileEntity;func_145841_b(Lnet/minecraft/nbt/NBTTagCompound;)V"))
    private void erulfixcore$writeTooltipNbt(TileEntity tile, NBTTagCompound tag, Operation<Void> write) {
        TooltipTileNbt.write(tile, tag, write);
    }
}
