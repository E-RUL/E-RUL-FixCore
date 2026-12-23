package com.erul.fixcore.mana;

import java.util.UUID;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.WorldServer;
import net.minecraft.util.AxisAlignedBB;
import serverutils.ServerUtilitiesConfig;
import serverutils.data.ClaimedChunk;
import serverutils.data.ClaimedChunks;
import serverutils.lib.data.ForgePlayer;
import serverutils.lib.math.ChunkDimPos;
import serverutils.lib.math.TeleporterDimPos;

final class ManaAccess {
    static boolean allowed(String uuid,WorldServer w,int x,int y,int z) {
        if (uuid.isEmpty()) return false;
        if (!ClaimedChunks.isActive() || !ServerUtilitiesConfig.teams.interaction_protection) return true;
        ClaimedChunks claims=ClaimedChunks.instance;
        ClaimedChunk c=claims.getChunk(new ChunkDimPos(x,y,z,w.field_73011_w.field_76574_g));
        if (c==null) return true;
        ForgePlayer fp=claims.universe.getPlayer(UUID.fromString(uuid));
        return fp!=null && c.getTeam().hasStatus(fp,c.getData().getInteractWithBlocksStatus());
    }
    static boolean safe(WorldServer w,EntityPlayerMP p,int x,int y,int z) {
        if (y<1 || y>=255 || !w.func_72899_e(x,y,z) || !w.func_147437_c(x,y,z)
                || !w.func_147437_c(x,y+1,z) || !net.minecraft.world.World.func_147466_a(w,x,y-1,z)) return false;
        if (!allowed(p.func_110124_au().toString(),w,x,y,z) || !w.func_72962_a(p,x,y,z)) return false;
        AxisAlignedBB box=AxisAlignedBB.func_72330_a(x+.18,y,z+.18,x+.82,y+1.85,z+.82);
        return w.func_72945_a(p,box).isEmpty();
    }
    static String teleport(EntityPlayerMP p,ManaTile hub,ManaPoint point) {
        if (point.resolve(hub)==null) return point.status;
        WorldServer w=point.world();
        if (p.field_70154_o!=null || p.field_70153_n!=null) return "请先下坐骑或解除载客";
        if (!allowed(p.func_110124_au().toString(),w,point.x,point.y,point.z)
                || !w.func_72962_a(p,point.x,point.y,point.z)) return "目标区域无权限";
        for (int r=0;r<=9;r++) for (int dy=0;dy<=6;dy++) {
            int h=(dy%2==0?1:-1)*((dy+1)/2);
            for (int dx=-3;dx<=3;dx++) for (int dz=-3;dz<=3;dz++) {
                if (dx*dx+dz*dz+h*h!=r) continue;
                int x=point.x+dx,y=point.y+1+h,z=point.z+dz;
                if (!safe(w,p,x,y,z)) continue;
                p.field_70143_R=0;
                p.field_70159_w=p.field_70181_x=p.field_70179_y=0;
                TeleporterDimPos.of(x+.5,(double)y,z+.5,point.dim)
                    .withRotation(p.field_70177_z,p.field_70125_A).teleport(p);
                return "";
            }
        }
        return "附近 3 格内没有安全落脚点";
    }
}