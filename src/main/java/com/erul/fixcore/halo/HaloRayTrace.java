package com.erul.fixcore.halo;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

final class HaloRayTrace {
    private HaloRayTrace() {}

    static MovingObjectPosition block(EntityPlayerMP player) {
        // The server player's position is at their feet. The client ray starts at eye height.
        Vec3 eye = Vec3.func_72443_a(player.field_70165_t,
            player.field_70163_u + player.func_70047_e(), player.field_70161_v);
        Vec3 look = player.func_70040_Z();
        double reach = Halo.blockReach(player, 5);
        Vec3 end = eye.func_72441_c(look.field_72450_a * reach, look.field_72448_b * reach, look.field_72449_c * reach);
        return player.field_70170_p.func_147447_a(eye, end, false, false, true);
    }
}
