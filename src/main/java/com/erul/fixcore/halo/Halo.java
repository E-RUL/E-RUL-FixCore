package com.erul.fixcore.halo;

import static com.erul.fixcore.halo.Ability.*;
import static com.erul.fixcore.halo.Settings.Value.*;

import appeng.api.networking.IGrid;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLEventChannel;
import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.internal.FMLProxyPacket;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import java.util.Queue;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;
import org.apache.logging.log4j.LogManager;

/** World-owned settings. Netty only copies input. All state and world changes run on the tick thread. */
public final class Halo {
    static final String CHANNEL = "erul:halo";
    static final int SWITCH=1, NUMBER=2, PIN=3, USE=4, HISTORY=5, REMOVE=6, CLEAR=7, SPECIAL=8, BIND_AE=12;
    static final int SYNC=10, LIST=11;
    static final int BUILDING_SUPPLY_QUERY=13, BUILDING_SUPPLY_RESULT=14;
    static final int ACCELERATION_DISPLAY=15, ARM_AE=16;
    static final int SET_HELD=17, BREAK_PARTICLES=18;
    static FMLEventChannel channel;
    // Entity equality uses the numeric entity ID, which is shared by the two sides in singleplayer.
    private static final Map<EntityPlayer, Session> sessions = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<EntityPlayer, Session> local = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Queue<Request> requests = new ConcurrentLinkedQueue<>();
    // The integrated host can receive the first login packet before the local player exists.
    private static volatile EntityPlayerMP host;
    private static volatile byte[] hostSnapshot;
    private static final Queue<byte[]> hostHistory = new ConcurrentLinkedQueue<>();
    private static Method entityData;
    private static long permission;
    private static int tick;

    static final class Session {
        Settings settings = new Settings();
        NBTTagCompound aeBinding;
        IGrid aeGrid;
        Ability previewTool;
        ItemStack previewStack, activeTool;
        int lastAction = -1;
        int refreshAt = -1;
        int historyPage;
        int lastSupplyQuery;
        int bindingUntil;
        long nextMine;
        boolean grantedFlight, flightAdjusted, stepAdjusted;
        float oldFlySpeed, oldStep;
        boolean single, chaining;
    }

    public static void register(File configDirectory) {
        try {
            entityData = Entity.class.getMethod("getEntityData");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Forge player data missing", e);
        }
        Configuration config = new Configuration(new File(configDirectory, "erul-halo.cfg"));
        config.load();
        permission = 0;
        for (Ability a : Ability.ALL) {
            if (config.get("abilities", a.name(), true, a.label).getBoolean(true)) permission |= a.bit();
        }
        if (config.hasChanged()) config.save();
        channel = NetworkRegistry.INSTANCE.newEventDrivenChannel(CHANNEL);
        Halo server = new Halo();
        channel.register(server);
        FMLCommonHandler.instance().bus().register(server);
        HaloMining mining = new HaloMining();
        MinecraftForge.EVENT_BUS.register(mining);
        MinecraftForge.EVENT_BUS.register(new HaloCombat());
        Effects effects = new Effects();
        MinecraftForge.EVENT_BUS.register(effects);
        FMLCommonHandler.instance().bus().register(effects);
        if (FMLCommonHandler.instance().getSide().isClient()) HaloClient.register();
        LogManager.getLogger("erulfixcore").info("全息控制环已注册 · erul:halo");
    }

    public static void stop() {
        HaloMining.clear();
        HaloAcceleration.stop();
        host=null;
        hostSnapshot=null;
        hostHistory.clear();
        requests.clear();
        synchronized (sessions) {
            sessions.keySet().removeIf(p -> p == null || !p.field_70170_p.field_72995_K);
        }
    }

    private static Map<EntityPlayer,Session> side(EntityPlayer p) {
        return p!=null && p.field_70170_p!=null && p.field_70170_p.field_72995_K ? local : sessions;
    }

    static Session session(EntityPlayer player) { return side(player).get(player); }
    static void attach(EntityPlayer player, Session session) { side(player).put(player,session); }
    static void detach(EntityPlayer player) { side(player).remove(player); }

    public static boolean active(EntityPlayer player, Ability ability) {
        Session s = session(player);
        return s != null && s.settings.on(ability);
    }

    public static boolean singleBreak(EntityPlayer player) {
        Session session = session(player);
        return session != null && session.single;
    }

    public static double blockReach(EntityPlayer player, double original) {
        Session session = player == null ? null : session(player);
        int reach = session == null ? 0 : session.settings.get(REACH);
        return reach == 0 ? original : reach;
    }

    public static double verticalSpeed(EntityPlayer player,double vanilla) {
        Session s=session(player);
        return s!=null && s.settings.on(FLY) ? vanilla*s.settings.get(VERTICAL)/10d : vanilla;
    }

    public static double viewSpeed(IAttributeInstance speed) {
        // Remove only the synchronized Halo multiplier when vanilla reads speed for FOV.
        AttributeModifier halo=speed.func_111127_a(Effects.WALK_MOD);
        double actual=speed.func_111126_e();
        return halo==null ? actual : actual/(1+halo.func_111164_d());
    }

    private static NBTTagCompound persistent(EntityPlayer player) {
        try {
            NBTTagCompound data = (NBTTagCompound) entityData.invoke(player);
            if (!data.func_74764_b("PlayerPersisted")) data.func_74782_a("PlayerPersisted", new NBTTagCompound());
            return data.func_74775_l("PlayerPersisted");
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot access Forge player data", failure);
        }
    }

    private static void save(EntityPlayer player, Session s) {
        NBTTagCompound tag = new NBTTagCompound();
        Settings cfg = s.settings;
        for (Ability a : Ability.ALL) {
            tag.func_74757_a(a.name(),cfg.on(a));
            if (cfg.allowsHeld(a)) tag.func_74757_a("held_"+a.name(),true);
        }
        for (Settings.Value v : Settings.Value.ALL) tag.func_74768_a("v_"+v.name(),cfg.get(v));
        for (int i=0;i<cfg.pins.length;i++) tag.func_74778_a("pin"+i,cfg.pins[i].name());
        tag.func_74757_a("ownsFlight",s.grantedFlight);
        if (s.aeBinding != null && !s.aeBinding.func_82582_d()) tag.func_74782_a("aeBinding",s.aeBinding.func_74737_b());
        persistent(player).func_74782_a("ERULHalo",tag);
    }

    static void flightOwnership(EntityPlayer player, Session s, boolean granted) {
        s.grantedFlight = granted;
        if (!player.field_70170_p.field_72995_K) save(player,s);
    }

    private void load(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP)) return;
        Session s = new Session();
        Settings cfg = s.settings;
        cfg.allowed = permission;
        NBTTagCompound tag = persistent(player).func_74775_l("ERULHalo");
        s.aeBinding = tag.func_150297_b("aeBinding",10) ? tag.func_74775_l("aeBinding") : null;
        cfg.aeBound = s.aeBinding!=null && !s.aeBinding.func_82582_d();
        if (AeBinding.isNetworkSource(s.aeBinding)) AeBinding.grid((EntityPlayerMP)player,s,s.aeBinding);
        for (Ability a : Ability.ALL) {
            if (tag.func_74767_n(a.name())) cfg.set(a,true);
            if (tag.func_74767_n("held_"+a.name())) cfg.setHeld(a,true);
        }
        for (Settings.Value v : Settings.Value.ALL) {
            String key = "v_"+v.name();
            cfg.set(v,tag.func_74764_b(key) ? tag.func_74762_e(key) : v.initial);
        }
        String[] pins = new String[cfg.pins.length];
        for (int i=0;i<pins.length;i++) pins[i]=tag.func_74779_i("pin"+i);
        cfg.restorePins(pins);
        s.grantedFlight = tag.func_74767_n("ownsFlight");
        attach(player,s);
        if (FMLCommonHandler.instance().getSide().isClient()
                && player.func_70005_c_().equals(FMLCommonHandler.instance().getMinecraftServerInstance().func_71214_G())) {
            host=(EntityPlayerMP)player;
        }
        sync((EntityPlayerMP)player,cfg);
    }

    @SubscribeEvent public void login(PlayerEvent.PlayerLoggedInEvent e) { load(e.player); }
    @SubscribeEvent public void respawn(PlayerEvent.PlayerRespawnEvent e) { load(e.player); }
    @SubscribeEvent public void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        Session s=session(e.player);
        if (s == null) load(e.player);
        else if (e.player instanceof EntityPlayerMP) {
            s.settings.aeBindingArmed=false;
            sync((EntityPlayerMP)e.player,s.settings);
        }
    }
    @SubscribeEvent public void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (host==e.player) {
            host=null;
            hostSnapshot=null;
            hostHistory.clear();
        }
        detach(e.player);
    }

    static boolean localPlayer(EntityPlayer player) {
        EntityPlayerMP owner=host;
        return owner!=null && player!=null && owner.func_70005_c_().equals(player.func_70005_c_());
    }

    static byte[] snapshot() { return hostSnapshot; }
    static byte[] nextHistory() { return hostHistory.poll(); }

    static boolean localRequest(EntityPlayer player, ByteBuf input) {
        EntityPlayerMP owner=host;
        if (owner==null || !localPlayer(player)) return false;
        requests.add(new Request(owner,input));
        return true;
    }

    static void deliver(EntityPlayerMP player,ByteBuf b) {
        // Forge 1.7.10 sends the entire backing array, including unused capacity.
        byte[] data=new byte[b.readableBytes()];
        b.readBytes(data);
        if (player!=host) {
            channel.sendTo(new FMLProxyPacket(Unpooled.wrappedBuffer(data),CHANNEL),player);
            return;
        }
        if (data[0]==SYNC) hostSnapshot=data;
        else hostHistory.add(data);
    }

    private static void sync(EntityPlayerMP player, Settings cfg) {
        ByteBuf b = Unpooled.buffer();
        b.writeByte(SYNC).writeLong(cfg.allowed).writeLong(cfg.enabled);
        for (int n : cfg.values) b.writeInt(n);
        for (Ability pin : cfg.pins) b.writeByte(pin.ordinal());
        b.writeByte(cfg.rates.length);
        for (int rate : cfg.rates) b.writeInt(rate);
        b.writeBoolean(cfg.aeBound).writeBoolean(cfg.aeBindingArmed).writeLong(cfg.heldOptions);
        deliver(player,b);
    }

    private static void history(EntityPlayerMP player, int page) {
        String text=HaloAcceleration.history(player.func_110124_au(),page);
        byte[] bytes=text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 30000) return;
        ByteBuf b=Unpooled.buffer().writeByte(LIST).writeBytes(bytes);
        deliver(player,b);
    }

    static final class Request {
        final EntityPlayerMP player;
        final int action, a, b, c, d, flags, dim;
        Request(EntityPlayerMP player, ByteBuf input) {
            this.player=player;
            action=input.readUnsignedByte();
            dim=input.readInt();
            a=input.readInt();
            b=input.readInt();
            c=input.readInt();
            d=input.readInt();
            flags=input.readInt();
        }

        void apply(Session s) {
            Settings cfg=s.settings;
            switch (action) {
                case SYNC:
                    sync(player,cfg);
                    return;
                case SWITCH:
                    if (a < 0 || a >= Ability.ALL.length) return;
                    cfg.set(Ability.ALL[a],b==1);
                    break;
                case SET_HELD:
                    if (a < 0 || a >= Ability.ALL.length || (b!=0 && b!=1)) return;
                    cfg.setHeld(Ability.ALL[a],b==1);
                    break;
                case NUMBER:
                    if (a < 0 || a >= Settings.Value.ALL.length) return;
                    cfg.set(Settings.Value.ALL[a],b);
                    break;
                case PIN:
                    if (b < 0 || b >= Ability.ALL.length) return;
                    cfg.pin(a,Ability.ALL[b]);
                    break;
                case ARM_AE:
                    cfg.aeBindingArmed=a==1 && cfg.aeEnabled() && player.field_71093_bK==dim;
                    s.bindingUntil=tick+600;
                    sync(player,cfg);
                    return;
                case BIND_AE:
                    bindAe(s);
                    return;
                case BUILDING_SUPPLY_QUERY:
                    quoteBuildingSupply(s);
                    return;
                case USE:
                case SPECIAL:
                    if (s.lastAction == tick || player.field_70128_L
                            || player.func_110143_aJ()<=0 || player.field_71093_bK!=dim) return;
                    s.lastAction=tick;
                    Interactions.use(player,s,this);
                    return;
                case HISTORY:
                    if (!cfg.permits(TIME)) return;
                    s.historyPage=Math.max(0,a);
                    history(player,s.historyPage);
                    return;
                case REMOVE:
                case CLEAR:
                    if (!cfg.permits(TIME) || !cfg.usable(TIME,player)) return;
                    HaloAcceleration.requestManagement(player,action==CLEAR?3:2,a,b,c,d);
                    s.refreshAt=tick+2;
                    return;
                default:return;
            }
            save(player,s);
            sync(player,cfg);
        }

        private void bindAe(Session session) {
            Settings cfg = session.settings;
            if (!cfg.aeBindingArmed || !cfg.aeEnabled()) return;
            cfg.aeBindingArmed=false;
            NBTTagCompound binding = player.field_71093_bK==dim && player.func_70694_bm()==null
                && HaloBuilding.isTarget(HaloRayTrace.block(player),a,b,c,d)
                ? AeBinding.bind(player,a,b,c,d,session) : null;
            if (binding == null) {
                sync(player,cfg);
                player.func_145747_a(new ChatComponentText("绑定失败。请检查网络和权限，再点绑定重试。"));
                return;
            }
            session.aeBinding = binding;
            cfg.aeBound=true;
            save(player,session);
            sync(player,cfg);
            player.func_145747_a(new ChatComponentText("AE 绑定已更新。AE 取材与优先存入共用此网络，跨维度时按网络连接状态读取。"));
        }

        private void quoteBuildingSupply(Session session) {
            if (tick - session.lastSupplyQuery < 4 || player.field_71093_bK != dim
                    || !session.settings.usable(BUILD,player)
                    || !session.settings.on(SUPPLY) || session.settings.get(CORE) != 0
                    || player.field_71075_bZ.field_75098_d) return;
            session.lastSupplyQuery = tick;
            MovingObjectPosition hit = HaloRayTrace.block(player);
            if (!HaloBuilding.isTarget(hit, a, b, c, d)) return;
            BuildingContext context = BuildingContext.create(player, session, hit);
            if (context == null) return;
            ItemStack material = InventorySupplier.material(context);
            if (material == null) return;
            int count = 0;
            try {
                count = AeBinding.available(player, session, material, BuildingContext.MAX_BLOCKS);
            } catch (RuntimeException failure) {
                LogManager.getLogger("erulfixcore").debug("Halo ME supply preview failed", failure);
            }
            ByteBuf result = Unpooled.buffer().writeByte(BUILDING_SUPPLY_RESULT).writeInt(flags).writeInt(count);
            ByteBufUtils.writeItemStack(result, material);
            deliver(player, result);
        }
    }

    @SubscribeEvent public void receive(FMLNetworkEvent.ServerCustomPacketEvent e) {
        if (!(e.handler instanceof NetHandlerPlayServer)) return;
        ByteBuf input=e.packet.payload();
        if (input.readableBytes()==25) requests.add(new Request(((NetHandlerPlayServer)e.handler).field_147369_b,input));
    }

    @SubscribeEvent public void serverTick(TickEvent.ServerTickEvent e) {
        if (e.phase==TickEvent.Phase.END) {
            HaloAcceleration.tick();
            HaloHarvest.tick();
            return;
        }
        if (e.phase!=TickEvent.Phase.START) return;
        tick++;
        for (int i=0;i<512;i++) {
            Request r=requests.poll();
            if (r==null) break;
            Session s=session(r.player);
            if (s!=null && !r.player.field_70128_L && r.player.field_70170_p.field_73010_i.contains(r.player)) {
                r.apply(s);
            }
        }
        HaloBuilding.tick();
        HaloMining.tick();
    }

    @SubscribeEvent public void refresh(TickEvent.PlayerTickEvent e) {
        if (e.phase!=TickEvent.Phase.END || !(e.player instanceof EntityPlayerMP)) return;
        Session s=session(e.player);
        if (s!=null && s.settings.aeBindingArmed && tick-s.bindingUntil>=0) {
            s.settings.aeBindingArmed=false;
            sync((EntityPlayerMP)e.player,s.settings);
        }
        if (s!=null && s.refreshAt==tick) {
            s.refreshAt=-1;
            history((EntityPlayerMP)e.player,s.historyPage);
        }
    }
}
