package com.erul.fixcore.early;

import net.minecraft.potion.Potion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = Potion.class, remap = false)
public interface HaloPotionAccess {
    // The dedicated server has this field, but lacks the client getter func_76398_f().
    @Accessor("field_76418_K") boolean erul$isBadEffect();
}
