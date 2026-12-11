package com.erul.fixcore.mixin;

import java.util.Collections;
import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "elinarcurios.machine.ElinarMachines", remap = false)
abstract class MixinElinarMachineIdMigration {
    @Shadow @Final @Mutable public static Map<Integer, Integer> ID_MAP;

    @Inject(method = "<clinit>", at = @At("RETURN"), remap = false)
    private static void erul$disableUnusedLegacyMigration(CallbackInfo callback) {
        // B starts with Elinar's new IDs. Its legacy IDs include live TST machines.
        ID_MAP = Collections.emptyMap();
    }
}
