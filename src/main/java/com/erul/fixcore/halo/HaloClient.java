package com.erul.fixcore.halo;

import static com.erul.fixcore.halo.Ability.*;
import static com.erul.fixcore.halo.Settings.Value.*;
import static com.erul.fixcore.halo.Panel.Page.*;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.common.network.internal.FMLProxyPacket;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.MovingObjectPosition;
import appeng.api.networking.IGridHost;
import net.minecraftforge.client.event.DrawBlockHighlightEvent;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public final class HaloClient {
    private final Minecraft mc=Minecraft.func_71410_x();
    private final HaloRenderer renderer=new HaloRenderer(this);
    private final HaloBuildingPreview buildingPreview=new HaloBuildingPreview();
    private final HaloAccelerationDisplay accelerationDisplay=new HaloAccelerationDisplay();
    private final KeyBinding openKey=key("全息控制环",Keyboard.KEY_RBRACKET);
    private final KeyBinding bedrock=key("强挖基岩",Keyboard.KEY_NONE);
    private final KeyBinding teleport=key("传送至目标上方",Keyboard.KEY_NONE);
    private final Queue<byte[]> pending=new ConcurrentLinkedQueue<>();
    private final ArrayDeque<Panel.Page> back=new ArrayDeque<>();
    final Panel[] panels=new Panel[Panel.NAMES.length];
    private final Panel.History history=new Panel.History();
    private Halo.Session session;
    private byte[] applied;
    private EntityPlayerSP player;
    private int dimension;
    static final int BOOT_MS=10000, QUICK_MS=400;
    private boolean open, first=true, editingFresh, useHeld;
    private boolean menuOpen;
    private int front, ratePage, duration, hotbar;
    private float originYaw;
    private float pointerX, pointerY;
    private long start, messageUntil;
    private String message="";
    private Ability selected;
    private Settings.Value number;
    private Panel.Page page=MAIN;
    Panel.Cell aim,slide;
    int dragMax,dragValue;
    private double dragPosition;
    String input="";

    static void register() {
        HaloClient client=new HaloClient();
        for (int i=0;i<client.panels.length;i++) client.panels[i]=new Panel();
        Halo.channel.register(client);
        FMLCommonHandler.instance().bus().register(client);
        MinecraftForge.EVENT_BUS.register(client);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void registerRecipes(codechicken.nei.event.NEIConfigsLoadedEvent event) {
        HaloRecipes.install();
    }

    private static KeyBinding key(String label,int code) {
        KeyBinding binding=new KeyBinding(label,code,"E-RUL · 全息控制环");
        ClientRegistry.registerKeyBinding(binding);
        return binding;
    }

    Settings settings() { return session.settings; }
    private static long now() { return System.nanoTime()/1000000L; }
    private void notice(String text) { message=text; messageUntil=now()+1800; }

    @SubscribeEvent public void packet(FMLNetworkEvent.ClientCustomPacketEvent e) {
        ByteBuf b=e.packet.payload();
        if (b.readableBytes()<=0 || b.readableBytes()>31000) return;
        byte[] bytes=new byte[b.readableBytes()];
        b.readBytes(bytes);
        pending.add(bytes);
    }

    @SubscribeEvent public void disconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent e) {
        pending.clear();
        pending.add(new byte[0]);
    }

    private void receive(byte[] bytes) {
        if (bytes.length==0) { reset(); first=true; return; }
        ByteBuf b=Unpooled.wrappedBuffer(bytes);
        int type=b.readUnsignedByte();
        if (type==Halo.BREAK_PARTICLES) {
            if (player==null || b.readableBytes()!=24 || player.field_71093_bK!=b.readInt()) return;
            int x=b.readInt(), y=b.readInt(), z=b.readInt();
            Block original=Block.func_149729_e(b.readInt());
            int metadata=b.readInt();
            if (original!=null && mc.field_71452_i!=null && player.field_70170_p.func_72899_e(x,y,z))
                mc.field_71452_i.func_147215_a(x,y,z,original,metadata);
            return;
        }
        if (type==Halo.ACCELERATION_DISPLAY) {
            if (player!=null) accelerationDisplay.receive(b,player);
            return;
        }
        if (type==Halo.BUILDING_SUPPLY_RESULT) {
            if (player!=null) buildingPreview.receive(b,player.field_70173_aa);
            return;
        }
        if (type==Halo.LIST) {
            history.parse(b.toString(StandardCharsets.UTF_8));
            if (open && page==HISTORY) rebuild();
            return;
        }
        if (type!=Halo.SYNC || b.readableBytes()<16+4*Settings.Value.ALL.length+7) return;
        Settings cfg=new Settings();
        cfg.allowed=b.readLong();
        cfg.enabled=b.readLong() & cfg.allowed;
        for (Settings.Value v:Settings.Value.ALL) cfg.values[v.ordinal()]=v.clamp(b.readInt());
        for (int i=0;i<cfg.pins.length;i++) {
            int pin=b.readUnsignedByte();
            if (pin>=Ability.ALL.length) return;
            cfg.pins[i]=Ability.ALL[pin];
        }
        int count=b.readUnsignedByte();
        int tail=b.readableBytes()-4*count-2;
        if (count==0 || count>128 || (tail!=0 && tail!=8)) return;
        cfg.rates=new int[count];
        for (int i=0;i<count;i++) cfg.rates[i]=b.readInt();
        cfg.aeBound=b.readBoolean();
        cfg.aeBindingArmed=b.readBoolean();
        if (tail==8) cfg.heldOptions=b.readLong() & cfg.allowed & HELD_OPTIONS;
        if (session==null) session=new Halo.Session();
        session.settings=cfg;
        Halo.attach(player,session);
        if (open && slide==null) rebuild();
    }

    void send(int op,int a,int b,int c,int d,int flags) {
        ByteBuf bytes=Unpooled.buffer(25);
        bytes.writeByte(op).writeInt(player.field_71093_bK).writeInt(a).writeInt(b).writeInt(c).writeInt(d).writeInt(flags);
        if (!Halo.localRequest(player,bytes)) Halo.channel.sendToServer(new FMLProxyPacket(bytes,Halo.CHANNEL));
    }
    private void send(int op,int a,int b) { send(op,a,b,0,0,0); }

    private void set(Settings.Value key,int value) {
        settings().set(key,value);
        send(Halo.NUMBER,key.ordinal(),value);
        rebuild();
    }

    private void stepRate(int direction) {
        int[] rates=settings().rates;
        if (rates.length==0) return;
        int index=Arrays.binarySearch(rates,settings().get(RATE));
        if (index<0) index=Math.max(0,Math.min(rates.length-1,-index-1));
        int next=Math.max(0,Math.min(rates.length-1,index+direction));
        set(RATE,rates[next]);
        notice(rates[next]==0?"加速倍率已关闭":"加速倍率  ×"+rates[next]);
    }

    private void reset() {
        if (player!=null) {
            if (session!=null && session.flightAdjusted) player.field_71075_bZ.func_75092_a(session.oldFlySpeed);
            Halo.detach(player);
        }
        player=null; session=null; applied=null; open=false; slide=null; aim=null; page=MAIN;
        useHeld=false; menuOpen=false; ratePage=0; messageUntil=0;
        history.parse("0,1,0");
        buildingPreview.reset();
        accelerationDisplay.clear();
        back.clear();
    }

    @SubscribeEvent public void clientTick(TickEvent.ClientTickEvent e) {
        if (e.phase==TickEvent.Phase.START) {
            if (player!=mc.field_71439_g || player!=null && dimension!=player.field_71093_bK) {
                reset();
                player=mc.field_71439_g;
                if (player!=null) dimension=player.field_71093_bK;
            }
            if (player==null) return;
            accelerationDisplay.expire(player.field_70173_aa);
            while (!pending.isEmpty()) {
                byte[] data=pending.poll();
                if (data==null) break;
                if (player==null && data.length>0) {
                    player=mc.field_71439_g;
                    dimension=player.field_71093_bK;
                }
                receive(data);
            }
            if (player==null) return;
            if (Halo.localPlayer(player)) {
                byte[] snapshot=Halo.snapshot();
                if (snapshot!=null && applied!=snapshot) {
                    receive(snapshot);
                    applied=snapshot;
                }
                byte[] entry;
                while ((entry=Halo.nextHistory())!=null) receive(entry);
            }
            if (session==null) {
                if (player.field_70173_aa%40==5 && player.field_70173_aa<200) send(Halo.SYNC,0,0);
                return;
            }
            if (open && player.field_70128_L) close();
            if (mc.field_71462_r==null) {
                menuOpen=false;
                if (slide!=null && !mc.field_71415_G) pop();
                if (open) suppressButtons();
            }
            movement();
        } else if (session!=null && open && page==NUMBER && mc.field_71462_r==null) {
            player.field_71071_by.field_70461_c=hotbar;
        }
    }

    private void movement() {
        Settings cfg=settings();
        if (cfg.on(HOVER) && player.field_71075_bZ.field_75101_c) player.field_71075_bZ.field_75100_b=true;
        boolean flying=player.field_71075_bZ.field_75100_b;
        if (cfg.on(FLY) && flying) {
            if (!session.flightAdjusted) session.oldFlySpeed=player.field_71075_bZ.func_75093_a();
            player.field_71075_bZ.func_75092_a(.05f*cfg.get(FLIGHT)/10f);
            session.flightAdjusted=true;
        } else if (session.flightAdjusted) {
            player.field_71075_bZ.func_75092_a(session.oldFlySpeed);
            session.flightAdjusted=false;
        }
        GameSettings keys=mc.field_71474_y;
        boolean moving=keys.field_74351_w.func_151470_d() || keys.field_74368_y.func_151470_d()
            || keys.field_74370_x.func_151470_d() || keys.field_74366_z.func_151470_d();
        if (flying && cfg.on(BRAKE) && !moving) {
            player.field_70159_w=0;
            player.field_70179_y=0;
        }
        if (flying && cfg.on(HOVER) && !keys.field_74314_A.func_151470_d() && !keys.field_74311_E.func_151470_d())
            player.field_70181_x=0;
        if (moving && cfg.on(OMNI) && !player.func_70093_af()) player.func_70031_b(true);
    }

    private void suppressButtons() {
        GameSettings keys=mc.field_71474_y;
        release(keys.field_74312_F);
        release(keys.field_74313_G);
        release(keys.field_74322_I);
    }
    private static void release(KeyBinding key) {
        KeyBinding.func_74510_a(key.func_151463_i(),false);
        while (key.func_151468_f()) { /* discard clicks queued before opening */ }
    }

    private void open() {
        open=true;
        page=MAIN;
        front=Panel.COMMON;
        // Anchor once to the viewing direction, including the reversed front-facing F5 camera.
        originYaw=player.field_70177_z+cameraOffset()-front*Panel.ANGLE;
        pointerX=pointerY=Float.NaN;
        start=now();
        duration=first || settings().get(ALWAYS_BOOT)==1 ? BOOT_MS : QUICK_MS;
        first=false;
        messageUntil=0;
        suppressButtons();
        mc.field_71442_b.func_78767_c();
        rebuild();
    }

    private void close() {
        if (!open) return;
        open=false;
        menuOpen=false;
        slide=null;
        page=MAIN;
        back.clear();
        suppressButtons();
        messageUntil=0;
    }

    private void rebuild() {
        for (int i=0;i<panels.length;i++) {
            if (i==front && page!=MAIN) panels[i].sub(i,page,settings(),selected,number,history,ratePage);
            else panels[i].main(i,settings(),ratePage);
        }
        aim=null;
    }

    private void push(Panel.Page next) {
        back.push(page);
        page=next;
        messageUntil=0;
        rebuild();
    }

    private void pop() {
        if (slide!=null) {
            slide=null;
            rebuild();
        } else if (back.isEmpty()) close();
        else { page=back.pop(); rebuild(); }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void gui(GuiOpenEvent e) {
        if (!open || e.gui==null) return;
        // Keep the current page across inventory tabs and pause-menu submenus.
        if (menuOpen || e.gui instanceof GuiContainer || e.gui instanceof GuiIngameMenu) {
            menuOpen=true;
            useHeld=false;
            if (slide!=null) pop();
            return;
        }
        close();
    }

    @SubscribeEvent public void keyboard(InputEvent.KeyInputEvent event) {
        if (session==null || player!=mc.field_71439_g || mc.field_71462_r!=null || !Keyboard.getEventKeyState()) return;
        int code=Keyboard.getEventKey();
        if (code==openKey.func_151463_i() && code!=0 && !Keyboard.isRepeatEvent()) {
            if (open) close(); else open();
            return;
        }
        if (!open) {
            if (Keyboard.isRepeatEvent() || code==0) return;
            if (code==teleport.func_151463_i()) { requestTeleport(); return; }
            MovingObjectPosition hit=mc.field_71476_x;
            if (!block(hit)) return;
            if (code==bedrock.func_151463_i() && settings().usable(BEDROCK,player)) sendHit(Halo.SPECIAL,hit,1);
            return;
        }
        if (page!=NUMBER) return;
        String next=input;
        char ch=Keyboard.getEventCharacter();
        if (code==Keyboard.KEY_RETURN || code==Keyboard.KEY_NUMPADENTER) { commit(); return; }
        if (code==Keyboard.KEY_BACK) next=input.isEmpty()?"":input.substring(0,input.length()-1);
        else if (ch>='0' && ch<='9' || ch=='.' && number.decimal()) next=(editingFresh?"":input)+ch;
        else return;
        if (next.length()<=10 && next.indexOf('.')==next.lastIndexOf('.')) input=next;
        editingFresh=false;
    }

    private void commit() {
        try {
            int value=new java.math.BigDecimal(input).movePointRight(number.decimal()?1:0).intValueExact();
            if (number.clamp(value)!=value) throw new ArithmeticException();
            set(number,value);
            pop();
        } catch (ArithmeticException | NumberFormatException invalid) {
            notice(number.decimal()?"请输入 0.1～10 倍，最多一位小数":"请输入 "+number.min+"～"+number.max+" 的整数");
            editingFresh=true;
        }
    }

    private void requestTeleport() {
        if (!settings().on(TELEPORT)) {
            player.func_145747_a(new net.minecraft.util.ChatComponentText("§e全息环 §f"+
                (settings().permits(TELEPORT)?"请先打开移动面板的传送开关":"服主已禁用传送")));
            return;
        }
        send(Halo.SPECIAL,0,0,0,0,2);
    }
    private static boolean block(MovingObjectPosition hit) {
        return hit!=null && "BLOCK".equals(((Enum<?>)hit.field_72313_a).name());
    }
    private void sendHit(int op,MovingObjectPosition hit,int flags) {
        send(op,hit.field_72311_b,hit.field_72312_c,hit.field_72309_d,hit.field_72310_e,flags);
    }

    // Only GregTech's renderer receives this copy. Other highlight listeners see the real hand.
    public static DrawBlockHighlightEvent gtHighlight(DrawBlockHighlightEvent event) {
        if (event.player==null) return event;
        Halo.Session local=Halo.session(event.player);
        Ability tool=local==null ? null : local.settings.gtTool();
        if (tool==null || !local.settings.usable(tool,event.currentItem!=null || event.player.func_70694_bm()!=null)) return event;
        if (local.previewTool!=tool) {
            local.previewStack=GtTools.create(tool);
            local.previewTool=tool;
        }
        return new DrawBlockHighlightEvent(event.context,event.player,event.target,event.subID,local.previewStack,event.partialTicks);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public void mouse(MouseEvent e) {
        if (session==null || player!=mc.field_71439_g || mc.field_71462_r!=null) return;
        if (!open && e.button>=0 && e.buttonstate && e.button-100==teleport.func_151463_i()) {
            requestTeleport();
            e.setCanceled(true);
            return;
        }
        if (e.button==1 && !e.buttonstate) useHeld=false;
        if (!open && e.dwheel!=0 && settings().on(TIME)
                && (Keyboard.isKeyDown(Keyboard.KEY_LSHIFT)||Keyboard.isKeyDown(Keyboard.KEY_RSHIFT))) {
            e.setCanceled(true);
            stepRate(Integer.signum(e.dwheel));
            return;
        }
        if (open) {
            if (e.dwheel!=0 && slide==null && page!=NUMBER && !booting()
                    && (Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT))) {
                e.setCanceled(true);
                if (timingPage()) {
                    stepRate(Integer.signum(e.dwheel));
                } else {
                    int distance=VIEW_DISTANCE.clamp(settings().get(VIEW_DISTANCE)-Integer.signum(e.dwheel)*5);
                    set(VIEW_DISTANCE,distance);
                    notice("面板距离  "+distance+"%");
                }
                return;
            }
            if (e.button>=0 || (e.dwheel!=0 && (slide!=null || page==NUMBER))) e.setCanceled(true);
            if (e.button==0 && !e.buttonstate && slide!=null) {
                Settings.Value key=slide.key;
                slide=null;
                set(key,dragValue);
                notice(key.label+"  "+key.display(dragValue));
            } else if (slide==null && e.buttonstate && (e.button==0 || e.button==1)) {
                boolean skip=booting();
                start=now()-duration;
                if (skip) return;
                // A settings sync can rebuild the cells between drawing and clicking.
                aim=panels[front].aim(pointerX,pointerY);
                if (aim!=null) click(aim,e.button==1);
            }
            return;
        }
        if (e.button!=1 || !e.buttonstate) return;
        if (useHeld) { e.setCanceled(true); return; }
        Settings s=settings();
        boolean holding=player.func_70694_bm()!=null;
        MovingObjectPosition hit=mc.field_71476_x;
        boolean ctrl=Keyboard.isKeyDown(Keyboard.KEY_LCONTROL)||Keyboard.isKeyDown(Keyboard.KEY_RCONTROL);
        boolean shift=Keyboard.isKeyDown(Keyboard.KEY_LSHIFT)||Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
        if (!holding && s.wantsBinding(shift,ctrl)
                && block(hit) && player.field_70170_p.func_147438_o(hit.field_72311_b,hit.field_72312_c,hit.field_72309_d) instanceof IGridHost) {
            e.setCanceled(true);
            useHeld=true;
            s.aeBindingArmed=false;
            send(Halo.BIND_AE,hit.field_72311_b,hit.field_72312_c,hit.field_72309_d,hit.field_72310_e,0);
            return;
        }
        if (!block(hit)) {
            if (holding && (!s.usable(BUILD,true) || s.get(CORE)!=1)) return;
            if (s.gtTool()!=null) {
                e.setCanceled(true);
                useHeld=true;
                return;
            }
            if (hit!=null && "ENTITY".equals(((Enum<?>)hit.field_72313_a).name())) return;
            if (s.on(SINGLE)||s.on(BUILD)||s.on(TIME)) {
                e.setCanceled(true);
                useHeld=true;
                if (s.on(BUILD) && s.get(CORE)==1) send(Halo.USE,0,0,0,-1,0);
            }
            return;
        }
        boolean sneak=player.func_70093_af() || mc.field_71474_y.field_74311_E.func_151470_d();
        Interactions.Action action=Interactions.choose(s,player.field_70170_p,hit.field_72311_b,hit.field_72312_c,hit.field_72309_d,sneak,holding);
        if (action==Interactions.Action.PASS) return;
        e.setCanceled(true);
        useHeld=true;
        sendHit(Halo.USE,hit,Interactions.flags(action,s,sneak,ctrl));
    }

    private void click(Panel.Cell c,boolean right) {
        Settings cfg=settings();
        switch (c.kind) {
            case HELD_OPTION:
                if (!cfg.permits(c.ability)) { notice("服主已禁用 "+c.ability.label); return; }
                boolean allow=!cfg.allowsHeld(c.ability);
                cfg.setHeld(c.ability,allow);
                send(Halo.SET_HELD,c.ability.ordinal(),allow?1:0);
                notice(c.ability.label+(allow?" · 非空手可用":" · 仅空手可用"));
                rebuild();
                break;
            case BINDING:
                if (!cfg.aeEnabled()) { notice("请先开启 AE 取材或 AE 优先存入"); return; }
                cfg.aeBindingArmed=!cfg.aeBindingArmed;
                send(Halo.ARM_AE,cfg.aeBindingArmed?1:0,0);
                notice(cfg.aeBindingArmed?"收环后 30 秒内空手 Shift＋右键 ME 设备或线缆":"已取消本次绑定");
                rebuild();
                break;
            case TOOLS:
                selected=cfg.toolChoice();
                push(DETAIL);
                break;
            case TOOL_PIN:
            case TOGGLE:
                if (toolPage()) selected=c.ability;
                else if (!right && !(c.ability==TIME && timingPage()) && !(page==DETAIL && c.ability==MINING)) {
                    selected=c.ability;
                    if (page!=DETAIL) push(DETAIL);
                    return;
                }
                if (!cfg.permits(c.ability)) { notice("服主已禁用 "+c.text); return; }
                long prior=cfg.enabled;
                boolean state=!cfg.on(c.ability);
                cfg.set(c.ability,state);
                String text=c.ability.label+(state?"已开启":"已关闭");
                if (state && c.ability==TELEPORT)
                    text+=teleport.func_151463_i()==0?" · 请在控制设置绑定「传送至目标上方」":" · 收环后按传送键，持物也可用";
                if (state && c.ability==CATALYST && HaloRecipes.markerItem()==null)
                    text+=" · 未找到超级样板总成的催化剂标记，按原配方处理";
                if (state && (c.ability==STORE || c.ability==SUPPLY) && !cfg.aeBound)
                    text+=" · ME 未绑定，请在采收或建造页点击绑定";
                for (Ability a:Ability.ALL) if (a!=c.ability && (prior&a.bit())!=0 && !cfg.on(a)) text+=" · 已关闭"+a.label;
                notice(text);
                send(Halo.SWITCH,c.ability.ordinal(),state?1:0);
                rebuild();
                break;
            case CHOICE:
                set(c.key,c.id);
                if (c.key==ALWAYS_BOOT) notice(c.id==1?"每次开环播放 10 秒加载":"仅首次开环播放 10 秒加载");
                if (c.key==ENGINE || c.key==RATE || c.key==DURATION) notice("加速配置已更新 · 对目标重新施加后生效");
                break;
            case SLIDE:
                if (right) {
                    number=c.key;
                    input=number.format(cfg.get(number));
                    editingFresh=true;
                    hotbar=player.field_71071_by.field_70461_c;
                    push(NUMBER);
                } else {
                    slide=c;
                    dragValue=cfg.get(c.key);
                    dragPosition=dragValue;
                    dragMax=c.key.rail(dragValue);
                    messageUntil=0;
                    Mouse.getDX();
                    Mouse.getDY();
                }
                break;
            case STEP_VALUE:
                input=number.format(number.clamp((long)parseNumber()+c.id));
                editingFresh=true;
                break;
            case CONFIRM_VALUE:commit();break;
            case MORE:push(MORE);break;
            case PIN:
                if (timingPage()) selected=TIME;
                push(PINS);
                break;
            case PLACE:
                cfg.pin(c.id,selected);
                send(Halo.PIN,c.id,selected.ordinal());
                notice("已更新常用面板");
                page=MAIN;
                back.clear();
                rebuild();
                break;
            case BACK:pop();break;
            case HISTORY:push(HISTORY); send(Halo.HISTORY,0,0);break;
            case REFRESH:send(Halo.HISTORY,history.page,0);break;
            case NEXT:send(Halo.HISTORY,history.page+1,0);break;
            case PREVIOUS:send(Halo.HISTORY,history.page-1,0);break;
            case REMOVE:
                if (!canManage()) return;
                int[] pos=history.coords.get(c.id);
                send(Halo.REMOVE,pos[0],pos[1],pos[2],pos[3],0);
                break;
            case CLEAR:push(CONFIRM);break;
            case CONFIRM_CLEAR:
                if (!canManage()) return;
                send(Halo.CLEAR,0,0);
                pop();
                break;
            case RATES:ratePage=(ratePage+1)%((cfg.rates.length+9)/10);rebuild();break;
            default:break;
        }
    }

    private int parseNumber() {
        try { return new java.math.BigDecimal(input).movePointRight(number.decimal()?1:0).intValueExact(); }
        catch (ArithmeticException | NumberFormatException e) { return settings().get(number); }
    }

    private boolean canManage() {
        if (settings().usable(TIME,player)) return true;
        notice(settings().on(TIME)?"请腾空主手或打开非空手可用":"请先开启时间加速");
        return false;
    }

    @SubscribeEvent public void frame(TickEvent.RenderTickEvent e) {
        if (e.phase!=TickEvent.Phase.START || !open || slide==null || mc.field_71462_r!=null) return;
        int dx=Mouse.getDX();
        Mouse.getDY();
        double gain=(dragMax-slide.key.min)/360d;
        if (Keyboard.isKeyDown(Keyboard.KEY_LSHIFT)) gain=Math.min(gain,.15);
        dragPosition=Math.max(slide.key.min,Math.min(dragMax,dragPosition+dx*gain));
        dragValue=(int)Math.round(dragPosition);
    }

    private boolean booting() {
        return duration==BOOT_MS && now()-start<BOOT_MS;
    }

    void point(float x,float y) {
        if (slide!=null) return;
        pointerX=x;
        pointerY=y;
        aim=panels[front].aim(x,y);
    }

    private void select(int index) {
        if (index!=front) {
            front=index;
            if (page!=MAIN) {
                back.clear();
                page=MAIN;
                rebuild();
            }
        }
    }

    @SubscribeEvent public void mask(RenderGameOverlayEvent.Pre e) {
        if (!open) return;
        switch (e.type) {
            case CHAT: case CROSSHAIRS: case TEXT: e.setCanceled(true); break;
            default:break;
        }
    }

    private int cameraOffset() {
        return mc.field_71474_y.field_74320_O==2 ? 180 : 0;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void world(RenderWorldLastEvent e) {
        if (player==null || player!=mc.field_71439_g) return;
        buildingPreview.render(player,this);
        if (mc.field_71474_y.field_74319_N) return;
        accelerationDisplay.render(mc,player.field_70173_aa,e.partialTicks);
        if (!open) return;
        float yaw=player.field_70126_B+(player.field_70177_z-player.field_70126_B)*e.partialTicks+cameraOffset()-originYaw;
        if (slide==null && mc.field_71462_r==null) select(Panel.front(yaw));
        renderer.render(player,e.partialTicks,originYaw,front,now()-start,duration);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void overlay(RenderGameOverlayEvent.Post e) {
        if (e.type!=RenderGameOverlayEvent.ElementType.ALL || mc.field_71462_r!=null
                || player==null || player!=mc.field_71439_g || mc.field_71474_y.field_74319_N) return;
        boolean binding=session!=null && settings().aeBindingArmed;
        if (open ? booting() : !binding && now()>=messageUntil) return;
        int width=e.resolution.func_78326_a(), height=e.resolution.func_78328_b();
        String closed=binding && now()>=messageUntil ? "等待绑定 · 空手 Shift＋右键 ME 设备或线缆" : message;
        renderer.hint(open ? hint() : closed,width,height,open);
    }

    private boolean timingPage() {
        return page==MAIN && front==1 || page==DETAIL && selected==TIME;
    }

    private boolean toolPage() {
        return page==DETAIL && selected!=null && (selected.bit() & GT_MASK)!=0;
    }

    private String hint() {
        if (now()<messageUntil) return message;
        if (slide!=null) return slide.text+"  "+slide.key.display(dragValue)+" · 松开确认";
        if (page==NUMBER) return "输入数值 · Enter 确认 · 点击返回取消";
        if (pointerY<0) return "低头查看控制环";
        if (pointerY>=Panel.HEIGHT) return "抬头查看控制环";
        if (aim!=null && aim.key==REACH && aim.kind==Panel.Kind.SLIDE) return "方块交互距离 · 0 恢复默认 · 左键拖动 · 右键输入";
        if (aim!=null && aim.ability==MINING && page==MAIN) return "挖掘覆盖 · 左键调速度与等级 · 右键开关";
        if (aim!=null && aim.kind==Panel.Kind.SLIDE) return "左键按住左右调节 · Shift 微调 · 右键输入数值";
        if (aim!=null && aim.key==ALWAYS_BOOT) return "每次开环播放 10 秒加载 · 加载时点击可跳过";
        if (aim!=null && aim.kind==Panel.Kind.HELD_OPTION) return aim.ability.label+" · 开启后主手拿着物品也能使用";
        if (toolPage()) return "左侧选择工具 · 右侧单独设置持物可用";
        if (aim!=null && aim.kind==Panel.Kind.TOOLS) return "点击选择 GT 工具 · 每次启用一种";
        if (aim!=null && aim.kind==Panel.Kind.TOOL_PIN) return "GT 工具 · "+aim.ability.label+" · 左键选工具 · 右键开关";
        if (aim!=null && aim.kind==Panel.Kind.BINDING) return settings().aeBindingArmed
            ? "点击取消本次绑定" : "点击后 30 秒内收环 · 空手 Shift＋右键 ME 设备或线缆";
        if (timingPage()) return aim!=null && aim.kind==Panel.Kind.TOGGLE
            ? "时间加速 · 点击开关 · Shift＋滚轮调整倍率"
            : "Shift＋滚轮调整倍率 · Shift＋右键施加 · Ctrl＋Shift＋右键取消自己的目标";
        if (aim!=null && aim.kind==Panel.Kind.TOGGLE) return aim.text+" · 右键开关 · 左键详情";
        return page==MAIN?"移动视角瞄准 · 右键开关 · 左键详情":"点击选择 · 返回上页";
    }
}
