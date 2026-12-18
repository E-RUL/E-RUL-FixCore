package com.erul.fixcore.halo;

import static com.erul.fixcore.halo.Ability.*;
import static com.erul.fixcore.halo.Settings.Value.*;

import io.netty.buffer.Unpooled;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S0BPacketAnimation;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraftforge.common.IShearable;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import xonin.backhand.api.core.BackhandUtils;

final class Interactions {
    private static final long ACTIONS=Ability.mask(SINGLE,TIME,BUILD,SHEARS,HOE);
    private static final ClassValue<Boolean> INTERACTIVE=new ClassValue<Boolean>() {
        @Override protected Boolean computeValue(Class<?> c) {
            try {
                return c.getMethod("func_149727_a",World.class,int.class,int.class,int.class,
                    EntityPlayer.class,int.class,float.class,float.class,float.class).getDeclaringClass()!=Block.class;
            } catch (NoSuchMethodException e) {
                return true;
            }
        }
    };

    enum Action { PASS, SINGLE_BREAK, ACCELERATE, CONSTRUCT, TOOL, TILL, SHEAR }

    // Keep the two modifier bits and bind a tool click to the selection at press time.
    static int flags(Action action,Settings cfg,boolean sneak,boolean ctrl) {
        int tool=action==Action.TOOL ? cfg.gtTool().ordinal()<<8 : 0;
        return tool | (action.ordinal()<<2) | (sneak?1:0) | (ctrl?2:0);
    }

    static Action choose(Settings s,World w,int x,int y,int z,boolean sneak,boolean holding) {
        long active=holding ? s.enabled & s.heldOptions : s.enabled;
        if ((active & GT_MASK)!=0) return Action.TOOL;
        if ((active & ACTIONS)==0) return Action.PASS;
        Block block=w.func_147439_a(x,y,z);
        boolean device=w.func_147438_o(x,y,z)!=null || INTERACTIVE.get(block.getClass());
        if (!sneak && device) return Action.PASS;
        if (sneak) {
            if (s.usable(TIME,holding)) return Action.ACCELERATE;
            if (s.usable(SINGLE,holding)) return Action.SINGLE_BREAK;
            if (s.usable(BUILD,holding)) return Action.CONSTRUCT;
        }
        if (s.usable(HOE,holding) && (block==Blocks.field_150346_d || block==Blocks.field_150349_c)) return Action.TILL;
        if (s.usable(SHEARS,holding) && block instanceof IShearable) return Action.SHEAR;
        if (s.usable(BUILD,holding)) return Action.CONSTRUCT;
        return s.usable(SINGLE,holding) ? Action.SINGLE_BREAK : Action.PASS;
    }

    private static void notice(EntityPlayerMP p,String text) {
        p.func_145747_a(new ChatComponentText("§e全息环 §f"+text));
    }

    static void use(EntityPlayerMP p,Halo.Session session,Halo.Request input) {
        int x=input.a,y=input.b,z=input.c;
        Settings s=session.settings;
        World w=p.field_70170_p;
        if (input.d==-1 && input.action==Halo.USE) {
            if (input.flags==0 && s.gtTool()==null && s.usable(BUILD,p) && s.get(CORE)==1)
                HaloBuilding.placeInAir(p);
            return;
        }
        MovingObjectPosition hit=HaloRayTrace.block(p);
        if (hit==null || !"BLOCK".equals(((Enum<?>)hit.field_72313_a).name()) ||
            hit.field_72311_b!=x || hit.field_72312_c!=y || hit.field_72309_d!=z ||
            !w.func_72899_e(x,y,z) || !w.func_72962_a(p,x,y,z)) return;
        int side=hit.field_72310_e;
        if (side<0 || side>=6 || !p.func_82247_a(x,y,z,side,null)) return;
        if (input.action==Halo.SPECIAL) {
            if (input.flags==1 && s.usable(BEDROCK,p) && !s.on(GUARD)) HaloMining.breakBedrock(p,x,y,z);
            if (input.flags==2 && s.usable(TELEPORT,p) && w.func_147437_c(x,y+1,z) && w.func_147437_c(x,y+2,z)
                    && w.func_147439_a(x,y,z).func_149688_o().func_76220_a()) {
                p.func_70634_a(x+.5,y+1,z+.5);
            }
            return;
        }
        boolean sneak=(input.flags&1)!=0;
        Action action=choose(s,w,x,y,z,sneak,p.func_70694_bm()!=null);
        Ability tool=s.gtTool();
        // The view may have changed between the physical click and this server tick.
        // Never fall through to a different operation after an inventory or mode change.
        if (action==Action.PASS || flags(action,s,sneak,(input.flags&2)!=0)!=input.flags) return;
        if ((s.usable(GUARD,p) && (action==Action.SINGLE_BREAK || action==Action.SHEAR))
                || (s.on(GUARD) && action==Action.CONSTRUCT && s.get(CORE)==2)) {
            notice(p,"防误挖已拦截");
            return;
        }
        float fx=(float)(hit.field_72307_f.field_72450_a-x);
        float fy=(float)(hit.field_72307_f.field_72448_b-y);
        float fz=(float)(hit.field_72307_f.field_72449_c-z);
        boolean allowItem=true;
        if (action!=Action.CONSTRUCT && action!=Action.ACCELERATE) {
            PlayerInteractEvent event;
            try (HaloHand ignored=HaloHand.empty(p)) {
                event=ForgeEventFactory.onPlayerInteract(p,PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK,x,y,z,side,w);
            }
            if (event.isCanceled() || event.useBlock==cpw.mods.fml.common.eventhandler.Event.Result.DENY) return;
            allowItem=event.useItem!=cpw.mods.fml.common.eventhandler.Event.Result.DENY;
        }
        switch (action) {
            case SINGLE_BREAK:
                Block original=w.func_147439_a(x,y,z);
                if (original==Blocks.field_150350_a || original.func_149712_f(w,x,y,z)<0) return;
                int metadata=w.func_72805_g(x,y,z);
                ItemStack offhand=BackhandUtils.getOffhandItem(p);
                session.single=true;
                try (HaloHand ignored=HaloHand.empty(p)) {
                    if (!p.field_71134_c.func_73084_b(x,y,z)) return;
                } finally {
                    session.single=false;
                }
                // Vanilla sends event 2001 to bystanders only. Keep the full block ID for EndlessIDs.
                Halo.deliver(p,Unpooled.buffer(25).writeByte(Halo.BREAK_PARTICLES).writeInt(p.field_71093_bK)
                    .writeInt(x).writeInt(y).writeInt(z).writeInt(Block.func_149682_b(original)).writeInt(metadata));
                p.field_71135_a.func_147359_a(new S0BPacketAnimation(p,0));
                if (allowItem && offhand!=null && offhand.field_77994_a>0 && offhand.func_77973_b() instanceof ItemBlock
                        && offhand==BackhandUtils.getOffhandItem(p) && w.func_147437_c(x,y,z)) {
                    // Use the newly vacated cell and the original hit face before the next machine tick.
                    BackhandUtils.useOffhandItem(p,false,() -> {
                        if (!p.func_82247_a(x,y,z,side,offhand)) return;
                        p.field_71134_c.func_73078_a(p,w,offhand,x,y,z,side,fx,fy,fz);
                        if (offhand.field_77994_a<=0 && BackhandUtils.getOffhandItem(p)==offhand)
                            BackhandUtils.setPlayerOffhandItem(p,null);
                    });
                }
                break;
            case ACCELERATE:
                if ((input.flags&2)!=0) HaloAcceleration.use(p,x,y,z,side,true);
                else if (s.get(RATE)==0) notice(p,"请先选择加速倍率");
                else HaloAcceleration.use(p,x,y,z,side,false);
                break;
            case CONSTRUCT:
                if (side==input.d && !HaloBuilding.start(p,hit))
                    notice(p, "没有可用建材或可放置的位置。");
                break;
            case TOOL:
                if (allowItem && tool!=null && tool==s.gtTool() && s.usable(tool,p)
                        && GtTools.use(p,session,x,y,z,side,fx,fy,fz,sneak))
                    p.field_71135_a.func_147359_a(new S0BPacketAnimation(p,0));
                break;
            case TILL:
                new ItemStack(Items.field_151012_L).func_77943_a(p,w,x,y,z,side,fx,fy,fz);
                break;
            case SHEAR:
                ItemStack shears=new ItemStack(Items.field_151097_aZ);
                IShearable target=(IShearable)w.func_147439_a(x,y,z);
                if (!target.isShearable(shears,w,x,y,z)) return;
                if (net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.world.BlockEvent.BreakEvent(
                        x,y,z,w,(Block)target,w.func_72805_g(x,y,z),p))) return;
                java.util.List<ItemStack> drops=target.onSheared(shears,w,x,y,z,0);
                if (w.func_147468_f(x,y,z)) for (ItemStack stack:drops) p.func_71019_a(stack,false);
                break;
            default:break;
        }
    }
}
