package com.erul.fixcore.mana;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.nio.charset.StandardCharsets;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.*;
import cpw.mods.fml.common.network.internal.FMLProxyPacket;
import cpw.mods.fml.relauncher.*;
import io.netty.buffer.*;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import org.lwjgl.input.Keyboard;
import vazkii.botania.common.item.ItemTwigWand;

@SideOnly(Side.CLIENT)
public final class ManaScreen extends GuiScreen {
    static void register() {
        Events e=new Events();
        ManaNetwork.channel.register(e);
        FMLCommonHandler.instance().bus().register(e);
        MinecraftForge.EVENT_BUS.register(e);
    }
    public static final class Events {
        final Queue<NBTTagCompound> inbox=new ConcurrentLinkedQueue<>();
        @SubscribeEvent public void receive(FMLNetworkEvent.ClientCustomPacketEvent e) {
            NBTTagCompound n=ByteBufUtils.readTag(e.packet.payload());
            if (n!=null) inbox.add(n);
        }
        @SubscribeEvent public void air(PlayerInteractEvent e) {
            if (!e.world.field_72995_K || e.action!=PlayerInteractEvent.Action.RIGHT_CLICK_AIR
                    || !e.entityPlayer.func_70093_af()) return;
            ItemStack hand=e.entityPlayer.func_70694_bm();
            if (hand!=null && hand.func_77973_b() instanceof ItemTwigWand) send(0,"end");
        }
        @SubscribeEvent public void tick(TickEvent.ClientTickEvent e) {
            if (e.phase!=TickEvent.Phase.END) return;
            Minecraft mc=Minecraft.func_71410_x();
            for (NBTTagCompound n;(n=inbox.poll())!=null;) {
                if (mc.field_71439_g==null) continue;
                if (n.func_74767_n("open")) mc.func_147108_a(new ManaScreen(n));
                else if (mc.field_71462_r instanceof ManaScreen) {
                    ManaScreen gui=(ManaScreen)mc.field_71462_r;
                    if (gui.id!=n.func_74762_e("id")) continue;
                    if (n.func_74767_n("close")) mc.func_147108_a(null);
                    else gui.state=n;
                }
            }
        }
    }
    static void send(int id,String command) {
        byte[] payload=command.getBytes(StandardCharsets.UTF_8);
        ByteBuf buf=Unpooled.buffer(4+payload.length);
        buf.writeInt(id).writeBytes(payload);
        ManaNetwork.channel.sendToServer(new FMLProxyPacket(buf,ManaNetwork.CHANNEL));
    }
    private NBTTagCompound state;
    private final int id;
    private int x,y,mx,my;
    private GuiTextField search,value;
    private final List<Hit> hits=new ArrayList<>();
    private static final int MINT=0x8AF5CE,GOLD=0xFFDE96,DIM=0xABBFCA,WHITE=0xF3FCFD;
    private String confirm="";
    private static class Hit {
        int x,y,w,h;
        String action;
        boolean inside(int a,int b) { return a>=x && a<x+w && b>=y && b<y+h; }
    }
    ManaScreen(NBTTagCompound s) { state=s; id=num("id"); }
    private int num(String k) { return state.func_74762_e(k); }
    @Override public boolean func_73868_f() { return false; }
    @Override public void func_73866_w_() {
        x=(field_146294_l-314)/2; y=(field_146295_m-230)/2;
        search=new GuiTextField(field_146289_q,x+9,y+51,90,12);
        value=new GuiTextField(field_146289_q,x+9,y+180,102,13);
        Keyboard.enableRepeatEvents(true);
    }
    @Override public void func_146281_b() { Keyboard.enableRepeatEvents(false); send(id,"close"); }
    private void rect(int a,int b,int w,int h,int color) { func_73734_a(x+a,y+b,x+a+w,y+b+h,color); }
    private void label(String text,int a,int b,int color) {
        field_146289_q.func_78276_b(text,x+a,y+b,color);
    }
    private void button(String text,int a,int b,int w,int h,String op,boolean active) {
        Hit hit=new Hit(); hit.x=x+a; hit.y=y+b; hit.w=w; hit.h=h; hit.action=op; hits.add(hit);
        boolean hover=hit.inside(mx,my);
        rect(a,b,w,h,hover?0xff396365:active?0xff235753:0xff253541);
        if (active) rect(a,b+h-1,w,1,0xff65d9ae);
        label(text,a+(w-field_146289_q.func_78256_a(text))/2,b+(h-8)/2,hover?GOLD:active?MINT:WHITE);
    }
    private String cut(String s,int width) { return field_146289_q.func_78269_a(s,width); }
    private String flow(String key) {
        long n=state.func_74763_f(key);
        if (n<1000000) return String.valueOf(n);
        if (n<1000000000) return (n/1000000)+"M";
        return (n/1000000000)+"G";
    }
    private String name(ManaPoint a) {
        if (a.isFlower() && !a.flowerName.isEmpty()) {
            String key="tile.botania:flower."+a.flowerName+".name";
            String translated=net.minecraft.util.StatCollector.func_74838_a(key);
            return translated.equals(key)?a.flowerName:translated;
        }
        Block block=(Block)Block.field_149771_c.func_82594_a(a.block);
        if (block!=null) try { return new ItemStack(block,1,a.gtId==0?a.meta:a.gtId).func_82833_r(); }
        catch (RuntimeException ignored) {}
        return a.block;
    }
    private void row(NBTTagCompound n,int b) {
        if (num("tab")==3) {
            label(n.func_74779_i("name"),14,b+8,WHITE);
            if (state.func_74767_n("owner")) button("撤销",260,b+3,44,17,"revoke "+n.func_74779_i("key"),false);
            return;
        }
        ManaPoint a=new ManaPoint(n);
        boolean chosen=n.func_74767_n("sel");
        button(chosen?"√":"+",9,b+2,18,20,"pick "+a.key,chosen);
        String prefix=a.tank?"["+ManaFluid.label(a.fluid)+"·"+"下上北南西东?".charAt(a.side>=0 && a.side<6?a.side:6)+"] ":"";
        String title=prefix+(a.alias.isEmpty()?"":a.alias+" · ")+name(a);
        label(cut(title,149),32,b+2,WHITE);
        label(cut("维度 "+a.dim+"   "+a.x+", "+a.y+", "+a.z,149),32,b+13,DIM);
        String status=n.func_74779_i("status");
        label(status,185,b+2,a.broken?0xFF9084:MINT);
        String desc=a.mode==0?(a.isFlower()?"仅抽取":a.extractable?"可抽取 / 输入":"仅输入"):
            a.mode==1?(a.unlimited()?"不扣存量":"保留 "+a.reserve):"P"+a.priority+"  "+(a.limit==0?"不限速":a.limit+"/t");
        label(cut(desc,81),185,b+13,DIM);
        button("传送",269,b+3,35,17,"tp "+a.key,false);
    }
    @Override public void func_73863_a(int mouseX,int mouseY,float partial) {
        mx=mouseX; my=mouseY; hits.clear();
        func_146276_q_();
        rect(0,0,314,230,0xff77c1a5); rect(1,1,312,228,0xff101b25);
        label("无线魔力分配器",9,7,MINT);
        label(cut("+"+flow("in")+"   -"+flow("out")+" /t",133),82,7,GOLD);
        button(state.func_74767_n("demand")?"按需抽取":"持续补满",217,4,65,15,"mode",true);
        button("×",286,4,20,15,"exit",false);
        rect(8,21,298,10,0xff233141);
        rect(8,21,(int)(298L*num("mana")/ManaTile.MAX),10,0xff227671);
        label((state.func_74767_n("infinite")?"无限供魔 · 缓存 ":"")+String.format(Locale.ROOT,"%,d / 1,000,000,000",num("mana")),11,22,WHITE);
        int tab=num("tab");
        button("抽取点 "+num("n1"),8,34,77,14,"tab 1",tab==1);
        button("输入点 "+num("n2"),87,34,77,14,"tab 2",tab==2);
        button("待设置 "+num("n0"),166,34,81,14,"tab 0",tab==0);
        button("授权",249,34,57,14,"tab 3",tab==3);
        if (tab!=3) {
            search.func_146194_f();
            if (search.func_146179_b().isEmpty() && !search.func_146206_l()) label("名称 / 坐标",12,53,DIM);
            button("搜索",103,50,35,14,"find",false);
            button(num("sel")==0?"全选":"取消 "+num("sel"),141,50,56,14,"all",false);
        } else label("已授权玩家",9,53,DIM);
        button("<",202,50,20,14,"page -",false);
        label(num("page")+" / "+num("pages"),229,53,DIM);
        button(">",286,50,20,14,"page +",false);
        NBTTagList rows=state.func_150295_c("rows",10);
        for (int i=0;i<ManaMenu.SIZE;i++) {
            rect(8,67+i*26,298,24,(i&1)==0?0xff182934:0xff1d2e38);
            if (i<rows.func_74745_c()) row(rows.func_150305_b(i),67+i*26);
        }
        if (rows.func_74745_c()==0) label(tab==3?"暂无授权玩家":"暂无目标 · 用森林法杖绑定后查看待设置",27,112,DIM);
        if (tab==3) {
            if (state.func_74767_n("owner")) {
                value.func_146194_f();
                button("添加授权",115,179,66,15,"grant",false);
                label("输入在线玩家名",9,201,DIM);
            } else label("仅放置者可修改授权",9,183,DIM);
        } else {
            value.func_146194_f();
            button("改名",115,179,37,15,"name",false);
            if (value.func_146179_b().isEmpty() && !value.func_146206_l()) label("名称或数值",12,182,DIM);
            if (tab==1) button("最低保留量",155,179,74,15,"keep",false);
            if (tab==2) {
                button("限速 /t",155,179,58,15,"rate",false);
                button("优先级",216,179,53,15,"prio",false);
            }
            button("设为抽取点",8,197,72,15,"source",false);
            button("设为输入点",83,197,72,15,"sink",false);
            button(confirm.isEmpty()?"解绑":"确认解绑",158,197,62,15,"remove",false);
            if (state.func_74767_n("fluidControls")) {
                button("GTNL",223,197,41,15,"gtnl",false);
                button("TST",266,197,40,15,"tst",false);
            } else label("已选 "+num("sel"),230,200,GOLD);
        }
        String msg=state.func_74779_i("msg");
        label(cut(msg.isEmpty()?(tab!=3 && state.func_74767_n("fluidControls")?"勾选容器 → 选 GTNL 或 TST → 设方向 · 1 魔力 = 1 mB":tab==3?"仅放置者可增删授权":tab==2?"左框填数值或名称再点操作 · 限速 0 表示不限，优先级越大越先":"先选择目标，再输入数值或名称并点击操作"):msg,296),9,216,msg.isEmpty()?DIM:GOLD);
    }
    @Override protected void func_73864_a(int a,int b,int button) {
        search.func_146192_a(a,b,button); value.func_146192_a(a,b,button);
        for (Hit h:hits) if (h.inside(a,b)) {
            String cmd=h.action;
            if (cmd.equals("exit")) { field_146297_k.func_147108_a(null); return; }
            if (cmd.equals("remove") && confirm.isEmpty()) { confirm=cmd; return; }
            confirm="";
            if (cmd.startsWith("tab ")) search.func_146180_a("");
            if (cmd.equals("find")) cmd+=" "+search.func_146179_b();
            else if (cmd.matches("name|keep|rate|prio|grant")) cmd+=" "+value.func_146179_b();
            send(id,cmd); return;
        }
    }
    @Override protected void func_73869_a(char c,int code) {
        if (code==Keyboard.KEY_ESCAPE) { field_146297_k.func_147108_a(null); return; }
        if (code==Keyboard.KEY_RETURN && search.func_146206_l()) send(id,"find "+search.func_146179_b());
        else if (!search.func_146201_a(c,code)) value.func_146201_a(c,code);
    }
}