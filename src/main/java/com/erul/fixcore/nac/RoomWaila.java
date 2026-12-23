package com.erul.fixcore.nac;

import java.util.List;
import mcp.mobius.waila.api.*;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

public final class RoomWaila implements IWailaDataProvider {
    public static void register(IWailaRegistrar r) {
        r.registerBodyProvider(new RoomWaila(),NacModule.class);
    }
    public ItemStack getWailaStack(IWailaDataAccessor a,IWailaConfigHandler c) { return null; }
    public List<String> getWailaHead(ItemStack s,List<String> lines,IWailaDataAccessor a,IWailaConfigHandler c) { return lines; }
    public List<String> getWailaTail(ItemStack s,List<String> lines,IWailaDataAccessor a,IWailaConfigHandler c) { return lines; }
    public NBTTagCompound getNBTData(EntityPlayerMP p,TileEntity t,NBTTagCompound n,World w,int x,int y,int z) { return n; }
    public List<String> getWailaBody(ItemStack s,List<String> lines,IWailaDataAccessor a,IWailaConfigHandler c) {
        TileEntity t=a.getTileEntity();
        if(t instanceof DispatchTile) {
            int f=((DispatchTile)t).display;
            lines.add("控制室  "+((f&8)!=0?"§a已成型":(f&7)!=0?"§e等待 NAC 成型":"§7未成型"));
            if((f&DispatchTile.DRAINING)!=0) lines.add("分配器  §e暂停中");
            else if((f&8)!=0) lines.add("分配器  "+((f&DispatchTile.FAULT)!=0?"§c运行异常":
                (f&DispatchTile.ACTIVE)!=0?"§b加工中":(f&16)!=0?"§a已启用":"§7待机"));
        }
        return lines;
    }
}
