package com.erul.fixcore.early;

import com.erul.fixcore.compat.BlockStacking;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.entity.item.EntityItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = EntityItem.class, remap = false)
abstract class MixinDroppedBlockStacking {
    // EntityItem compares tag presence directly before comparing the compounds.
    @ModifyExpressionValue(method = "func_70289_a", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/item/ItemStack;func_77942_o()Z"), require = 3)
    private boolean erul$hasDropTag(boolean present, EntityItem other) {
        EntityItem self = (EntityItem) (Object) this;
        return present && !BlockStacking.differsOnlyByEmptyTag(self.func_92059_d(), other.func_92059_d());
    }
}
