package com.erul.fixcore.mixin;

import com.erul.fixcore.nac.NacGoldAtlas;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import gregtech.api.render.ISBRContext;
import gregtech.api.render.ISBRWorldContext;
import gregtech.common.render.GTCopiedBlockTextureRender;
import net.minecraft.block.Block;
import net.minecraft.util.IIcon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

// GT's casing renderer obtains the connected sprite directly from Angelica.
@Mixin(value=GTCopiedBlockTextureRender.class,remap=false)
abstract class MixinNacGtCasing {
    // Hatches copy the casing as their base layer. Their overlays use different sprites.
    @Shadow public abstract Block getBlock();

    @ModifyReturnValue(method="getIcon(ILgregtech/api/render/ISBRContext;)Lnet/minecraft/util/IIcon;",at=@At("RETURN"),require=1)
    private IIcon erul$nacCasing(IIcon icon,int side,ISBRContext context) {
        if(!(context instanceof ISBRWorldContext)) return icon;
        ISBRWorldContext ctx=(ISBRWorldContext)context;
        return NacGoldAtlas.resolve(icon,getBlock(),ctx.getBlockAccess(),ctx.getX(),ctx.getY(),ctx.getZ());
    }
}
