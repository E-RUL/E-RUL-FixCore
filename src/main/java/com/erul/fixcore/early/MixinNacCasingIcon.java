package com.erul.fixcore.early;

import com.erul.fixcore.nac.NacGoldAtlas;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value=RenderBlocks.class,remap=false,priority=900)
abstract class MixinNacCasingIcon {
    @ModifyReturnValue(method="func_147793_a",at=@At("RETURN"),require=1)
    private IIcon erul$nacGold(IIcon icon,Block block,IBlockAccess view,int x,int y,int z,int side) {
        return NacGoldAtlas.resolve(icon,block,view,x,y,z);
    }
}
