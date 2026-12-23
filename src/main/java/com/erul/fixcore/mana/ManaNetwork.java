package com.erul.fixcore.mana;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.*;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.*;
import cpw.mods.fml.common.network.internal.FMLProxyPacket;
import cpw.mods.fml.common.registry.GameRegistry;
import io.netty.buffer.*;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import vazkii.botania.common.item.ItemTwigWand;

public final class ManaNetwork {
    static final String CHANNEL="erul:mana";
    static FMLEventChannel channel;
    static final Map<EntityPlayerMP,ManaMenu> menus=new HashMap<>();
    private static final Queue<Runnable> actions=new ConcurrentLinkedQueue<>();
    private static int clock;
    private static final String BIND="ERULManaBinding", QUEUE="ERULManaQueue";

    public static void reset() { menus.clear(); actions.clear(); FlowerPriority.reset(); }
    public static void register() {
        GameRegistry.registerBlock(new ManaBlock(),"mana_distributor");
        GameRegistry.registerTileEntity(ManaTile.class,"erulfixcore:mana_distributor");
        ManaNetwork handler=new ManaNetwork();
        channel=NetworkRegistry.INSTANCE.newEventDrivenChannel(CHANNEL);
        channel.register(handler);
        MinecraftForge.EVENT_BUS.register(handler);
        FMLCommonHandler.instance().bus().register(handler);
        if (FMLCommonHandler.instance().getSide().isClient()) ManaScreen.register();
    }
    static void say(EntityPlayerMP p,String text) { p.func_145747_a(new ChatComponentText("§b[魔力] §f"+text)); }
    static void open(EntityPlayerMP p,ManaTile hub) {
        if (hub==null || !hub.mayUse(p)) { say(p,"请联系放置者授权"); return; }
        ManaMenu menu=new ManaMenu(hub);
        menus.put(p,menu);
        menu.refresh(p,true);
    }
    private static NBTTagCompound data(Entity e) {
        try { return (NBTTagCompound)Entity.class.getMethod("getEntityData").invoke(e); }
        catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }
    private static ManaTile hub(NBTTagCompound b) {
        int x=b.func_74762_e("x"),y=b.func_74762_e("y"),z=b.func_74762_e("z");
        WorldServer w=DimensionManager.getWorld(b.func_74762_e("d"));
        if (w==null || !w.func_72899_e(x,y,z)) return null;
        TileEntity t=w.func_147438_o(x,y,z);
        return t instanceof ManaTile && ((ManaTile)t).id.equals(b.func_74779_i("hub"))?(ManaTile)t:null;
    }
    private static boolean wand(EntityPlayerMP p) {
        ItemStack hand=p.func_70694_bm();
        return hand!=null && hand.func_77973_b() instanceof ItemTwigWand;
    }
    private static void finish(EntityPlayerMP p) {
        NBTTagCompound d=data(p);
        if (d.func_74764_b(BIND)) { d.func_82580_o(BIND); say(p,"已结束连续绑定"); }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void click(PlayerInteractEvent e) {
        if (!(e.entityPlayer instanceof EntityPlayerMP) || e.world.field_72995_K) return;
        EntityPlayerMP p=(EntityPlayerMP)e.entityPlayer;
        if (!wand(p)) return;
        if (e.action==PlayerInteractEvent.Action.RIGHT_CLICK_AIR && p.func_70093_af()) {
            if (data(p).func_74764_b(BIND)) { finish(p); e.setCanceled(true); }
            return;
        }
        if (e.action!=PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK || e.useBlock==Event.Result.DENY
                || e.useItem==Event.Result.DENY || !e.world.func_72899_e(e.x,e.y,e.z)) return;
        TileEntity t=e.world.func_147438_o(e.x,e.y,e.z);
        NBTTagCompound d=data(p);
        if (!(t instanceof ManaTile) && !d.func_74764_b(BIND)) return;
        e.setCanceled(true);
        if (!e.world.func_72962_a(p,e.x,e.y,e.z) || !p.func_82247_a(e.x,e.y,e.z,e.face,p.func_70694_bm())
                || !ManaAccess.allowed(p.func_110124_au().toString(),(WorldServer)e.world,e.x,e.y,e.z)) {
            say(p,"该位置无操作权限"); return;
        }
        if (t instanceof ManaTile) {
            ManaTile hub=(ManaTile)t;
            if (!hub.mayUse(p)) { say(p,"请联系放置者授权"); return; }
            NBTTagCompound at=new NBTTagCompound();
            at.func_74768_a("x",e.x); at.func_74768_a("y",e.y); at.func_74768_a("z",e.z);
            at.func_74768_a("d",p.field_71093_bK); at.func_74778_a("hub",hub.id);
            d.func_74782_a(BIND,at);
            say(p,"右键目标连续绑定，潜行右键空气结束"); return;
        }
        if (!ManaPoint.accepts(t)) { say(p,"该方块不是产能花、魔力设备或流体容器"); return; }
        ManaPoint point=new ManaPoint(t);
        if (point.tank) point.side=e.face;
        NBTTagCompound at=d.func_74775_l(BIND);
        ManaTile hub=hub(at);
        if (hub!=null) {
            if (!hub.mayUse(p)) { finish(p); return; }
            say(p,hub.bind(point)?"已加入待设置 · "+point.key:"该点已绑定");
        } else {
            NBTTagList queue=d.func_150295_c(QUEUE,10);
            NBTTagCompound entry=point.save();
            entry.func_74782_a("at",at);
            queue.func_74742_a(entry);
            d.func_74782_a(QUEUE,queue);
            say(p,"分配器未加载，已暂存。加载后自动登记");
        }
    }
    @SubscribeEvent public void retry(TickEvent.PlayerTickEvent e) {
        if (e.phase!=TickEvent.Phase.END || !(e.player instanceof EntityPlayerMP) || clock%20!=0) return;
        EntityPlayerMP p=(EntityPlayerMP)e.player;
        NBTTagCompound d=data(p);
        if (!d.func_74764_b(QUEUE)) return;
        NBTTagList queue=d.func_150295_c(QUEUE,10);
        for (int i=queue.func_74745_c()-1;i>=0;i--) {
            NBTTagCompound entry=queue.func_150305_b(i);
            NBTTagCompound at=entry.func_74775_l("at");
            ManaTile hub=hub(at);
            if (hub==null) {
                WorldServer w=DimensionManager.getWorld(at.func_74762_e("d"));
                if (w==null || !w.func_72899_e(at.func_74762_e("x"),at.func_74762_e("y"),at.func_74762_e("z"))) continue;
                say(p,"原分配器已移走，暂存点未登记");
            } else if (hub.mayUse(p)) hub.bind(new ManaPoint(entry));
            queue.func_74744_a(i);
        }
        if (queue.func_74745_c()==0) d.func_82580_o(QUEUE);
    }
    @SubscribeEvent public void leave(PlayerEvent.PlayerLoggedOutEvent e) { menus.remove(e.player); }
    @SubscribeEvent public void request(FMLNetworkEvent.ServerCustomPacketEvent e) {
        if (!(e.handler instanceof NetHandlerPlayServer)) return;
        EntityPlayerMP p=((NetHandlerPlayServer)e.handler).field_147369_b;
        ByteBuf b=e.packet.payload();
        if (b.readableBytes()<5 || b.readableBytes()>512) return;
        int id=b.readInt();
        String cmd=b.toString(b.readerIndex(),b.readableBytes(),java.nio.charset.StandardCharsets.UTF_8).trim();
        actions.offer(()->{
            if (id==0 && cmd.equals("end") && wand(p)) { finish(p); return; }
            ManaMenu menu=menus.get(p);
            if (menu==null || menu.id!=id || !menu.valid(p)) return;
            if (cmd.equals("close")) menus.remove(p);
            else menu.command(p,cmd);
        });
    }
    @SubscribeEvent public void tick(TickEvent.ServerTickEvent e) {
        if (e.phase!=TickEvent.Phase.END) return;
        FlowerPriority.finish();
        for (int i=0;i<256;i++) {
            Runnable action=actions.poll();
            if (action==null) break;
            action.run();
        }
        if (++clock%10!=0) return;
        Iterator<Map.Entry<EntityPlayerMP,ManaMenu>> it=menus.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<EntityPlayerMP,ManaMenu> a=it.next();
            if (a.getValue().valid(a.getKey())) a.getValue().refresh(a.getKey(),false);
            else { a.getValue().close(a.getKey()); it.remove(); }
        }
    }
}