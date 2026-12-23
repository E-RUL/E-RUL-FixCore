package com.erul.fixcore.halo;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import serverutils.data.ClaimedChunks;

/** Dedicated key action. Ordinary interaction reach and the held stack are irrelevant. */
final class HaloTeleport {
    static final int RANGE=128;

    // Clip the ray before querying an unloaded chunk. Check both axes at diagonal crossings.
    private static MovingObjectPosition target(EntityPlayerMP p) {
        World w=p.field_70170_p;
        Vec3 eye=Vec3.func_72443_a(p.field_70165_t,p.field_70163_u+p.func_70047_e(),p.field_70161_v);
        Vec3 look=p.func_70040_Z();
        int lastX=(int)Math.floor(eye.field_72450_a),lastZ=(int)Math.floor(eye.field_72449_c);
        int length=0;
        for (int i=1;i<=RANGE;i++) {
            int x=(int)Math.floor(eye.field_72450_a+look.field_72450_a*i);
            int z=(int)Math.floor(eye.field_72449_c+look.field_72449_c*i);
            if ((x>>4)!=(lastX>>4) || (z>>4)!=(lastZ>>4)) {
                if (!w.func_72899_e(x,64,z) || !w.func_72899_e(lastX,64,z) || !w.func_72899_e(x,64,lastZ)) break;
            }
            length=i;
            lastX=x; lastZ=z;
        }
        Vec3 end=eye.func_72441_c(look.field_72450_a*length,look.field_72448_b*length,look.field_72449_c*length);
        return w.func_147447_a(eye,end,false,true,false);
    }

    static String jump(EntityPlayerMP p) {
        if (p.field_70154_o!=null || p.field_70153_n!=null) return "请先离开坐骑或解除载客";
        MovingObjectPosition hit=target(p);
        if (hit==null || !"BLOCK".equals(((Enum<?>)hit.field_72313_a).name()))
            return "未瞄准已加载的方块，最远 "+RANGE+" 格";
        World w=p.field_70170_p;
        int x=hit.field_72311_b,y=hit.field_72312_c,z=hit.field_72309_d;
        if (y<0 || y>253 || !w.func_72899_e(x,y,z)) return "目标不在可传送范围内";
        if (!w.func_72962_a(p,x,y,z) || ClaimedChunks.blockBlockInteractions(p,x,y,z,w.func_72805_g(x,y,z)))
            return "没有目标区域的操作权限";
        AxisAlignedBB floor=w.func_147439_a(x,y,z).func_149668_a(w,x,y,z);
        if (floor==null || floor.field_72340_a>x+.5 || floor.field_72336_d<x+.5
                || floor.field_72339_c>z+.5 || floor.field_72334_f<z+.5
                || w.func_147439_a(x,y,z)==Blocks.field_150434_aF) return "目标表面不适合站立";
        double top=floor.field_72337_e;
        if (top<=y || top>y+1.5 || !w.func_147437_c(x,y+1,z) || !w.func_147437_c(x,y+2,z)
                || !w.func_72945_a(p,AxisAlignedBB.func_72330_a(x+.19,top,z+.19,x+.81,top+1.82,z+.81)).isEmpty())
            return "目标上方空间不足或有障碍";
        p.field_70143_R=0;
        p.field_70159_w=p.field_70181_x=p.field_70179_y=0;
        p.func_70634_a(x+.5,top,z+.5);
        return "";
    }
}