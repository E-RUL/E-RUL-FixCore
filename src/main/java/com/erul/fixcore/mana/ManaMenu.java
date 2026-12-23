package com.erul.fixcore.mana;

import java.util.*;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.internal.FMLProxyPacket;
import io.netty.buffer.*;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.*;

final class ManaMenu {
    private static int next;
    final int id=++next;
    final ManaTile hub;
    final Set<String> selected=new HashSet<>();
    int tab, page;
    String query="",message="";
    static final int SIZE=4;

    ManaMenu(ManaTile hub) { this.hub=hub; }
    boolean valid(EntityPlayerMP p) {
        return !hub.func_145837_r() && p.func_70089_S() && p.field_70170_p==hub.func_145831_w()
            && p.func_70092_e(hub.field_145851_c+.5,hub.field_145848_d+.5,hub.field_145849_e+.5)<=64
            && hub.mayUse(p) && ManaAccess.allowed(p.func_110124_au().toString(),(net.minecraft.world.WorldServer)p.field_70170_p,
                hub.field_145851_c,hub.field_145848_d,hub.field_145849_e);
    }
    private boolean matches(ManaPoint a) {
        return a.mode==tab && (query.isEmpty() || (a.key+" "+a.alias+" "+a.block+" "+a.flowerName+" "+(a.tank?ManaFluid.label(a.fluid):"")+" "+a.status)
            .toLowerCase(Locale.ROOT).contains(query));
    }
    void command(EntityPlayerMP p,String text) {
        String[] pair=text.split(" ",2);
        String op=pair[0], arg=pair.length==2?pair[1].trim().replaceAll("[\\p{Cntrl}§]",""):"";
        if (arg.length()>80) return;
        message="";
        try {
            if (op.equals("tab")) {
                int n=Integer.parseInt(arg); if (n<0 || n>3) return;
                tab=n; query=""; page=0; selected.clear();
            } else if (op.equals("find")) { query=arg.toLowerCase(Locale.ROOT); page=0; selected.clear(); }
            else if (op.equals("page")) page+=arg.equals("+")?1:-1;
            else if (op.equals("mode")) { hub.onDemand=!hub.onDemand; hub.func_70296_d(); }
            else if (op.equals("all")) {
                if (!selected.isEmpty()) selected.clear();
                else for (ManaPoint a:hub.points.values()) if (matches(a)) selected.add(a.key);
            } else if (op.equals("pick") || op.equals("tp")) {
                ManaPoint a=hub.points.get(arg);
                if (a==null || a.mode!=tab) return;
                if (op.equals("pick")) { if (!selected.add(arg)) selected.remove(arg); }
                else {
                    message=ManaAccess.teleport(p,hub,a);
                    if (message.isEmpty()) { close(p); ManaNetwork.menus.remove(p); return; }
                }
            } else if (op.equals("grant") || op.equals("revoke")) {
                if (!p.func_110124_au().toString().equals(hub.owner) || tab!=3 || arg.isEmpty()) return;
                if (op.equals("grant")) {
                    EntityPlayerMP other=FMLCommonHandler.instance().getMinecraftServerInstance().func_71203_ab().func_152612_a(arg);
                    if (other==null || other==p) message="请输入另一位在线玩家的名字";
                    else hub.users.put(other.func_110124_au().toString(),other.func_70005_c_());
                } else hub.users.remove(arg);
                hub.func_70296_d();
            } else edit(op,arg);
        } catch (NumberFormatException ex) { message="请输入有效整数"; }
        refresh(p,false);
    }
    private void edit(String op,String arg) {
        if (selected.isEmpty()) { message="先勾选目标"; return; }
        int value=0;
        if (op.equals("rate") || op.equals("keep") || op.equals("prio")) {
            value=Integer.parseInt(arg);
            if (value<0 && !op.equals("prio")) { message="不能填负数"; return; }
        }
        int changed=0;
        for (String key:selected) {
            ManaPoint a=hub.points.get(key);
            if (a==null || a.mode!=tab) continue;
            switch (op) {
                case "remove": hub.points.remove(key); break;
                case "name": a.alias=arg; break;
                case "keep": a.reserve=value; break;
                case "rate": a.limit=value; break;
                case "prio": a.priority=value; break;
                case "gtnl":
                case "tst":
                    if (!a.tank || a.broken) continue;
                    a.fluid=op.equals("gtnl")?ManaFluid.GTNL:ManaFluid.TST;
                    break;
                case "source":
                    if (!a.extractable || a.broken || !a.ready()) continue;
                    a.mode=ManaPoint.SOURCE;
                    if (a.isFlower()) a.resolve(hub);
                    break;
                case "sink":
                    if (a.broken || a.isFlower() || !a.ready()) continue;
                    a.mode=ManaPoint.SINK; break;
                default: return;
            }
            changed++;
        }
        if (changed>0) hub.func_70296_d();
        int skipped=selected.size()-changed;
        message="已更新 "+changed+" 个点"+(skipped>0?"，跳过 "+skipped+" 个不可用点":"");
        if (op.equals("remove") || op.equals("source") || op.equals("sink")) selected.clear();
    }
    private void send(EntityPlayerMP p,NBTTagCompound t) {
        t.func_74768_a("id",id);
        ByteBuf b=Unpooled.buffer();
        ByteBufUtils.writeTag(b,t);
        ManaNetwork.channel.sendTo(new FMLProxyPacket(Unpooled.copiedBuffer(b),ManaNetwork.CHANNEL),p);
    }
    void close(EntityPlayerMP p) {
        NBTTagCompound t=new NBTTagCompound(); t.func_74757_a("close",true); send(p,t);
    }
    void refresh(EntityPlayerMP p,boolean open) {
        NBTTagCompound t=new NBTTagCompound();
        t.func_74757_a("open",open); t.func_74768_a("tab",tab);
        t.func_74768_a("mana",hub.mana); t.func_74772_a("in",hub.in); t.func_74772_a("out",hub.out);
        t.func_74757_a("infinite",hub.infinite);
        t.func_74757_a("demand",hub.onDemand);
        t.func_74757_a("owner",p.func_110124_au().toString().equals(hub.owner));
        t.func_74778_a("msg",message);
        NBTTagList rows=new NBTTagList();
        int[] counts=new int[3];
        boolean fluidControls=false;
        List<ManaPoint> found=new ArrayList<>();
        for (ManaPoint a:hub.points.values()) {
            counts[a.mode]++;
            if (matches(a)) {
                found.add(a);
                if (a.tank && (selected.isEmpty() || selected.contains(a.key))) fluidControls=true;
            }
        }
        int size=tab==3?hub.users.size():found.size(),pages=Math.max(1,(size+SIZE-1)/SIZE);
        page=Math.max(0,Math.min(page,pages-1));
        if (tab==3) {
            int pos=0;
            for (Map.Entry<String,String> user:hub.users.entrySet()) {
                if (pos>=page*SIZE && pos<(page+1)*SIZE) {
                    NBTTagCompound u=new NBTTagCompound(); u.func_74778_a("name",user.getValue());
                    u.func_74778_a("key",user.getKey()); rows.func_74742_a(u);
                }
                pos++;
            }
        } else for (int i=page*SIZE;i<Math.min(size,(page+1)*SIZE);i++) {
            ManaPoint a=found.get(i);
            NBTTagCompound row=a.save();
            row.func_74778_a("status",a.status); row.func_74757_a("sel",selected.contains(a.key));
            rows.func_74742_a(row);
        }
        t.func_74782_a("rows",rows);
        t.func_74757_a("fluidControls",fluidControls);
        t.func_74768_a("sel",selected.size()); t.func_74768_a("page",page+1); t.func_74768_a("pages",pages);
        for (int i=0;i<3;i++) t.func_74768_a("n"+i,counts[i]);
        send(p,t);
    }
}