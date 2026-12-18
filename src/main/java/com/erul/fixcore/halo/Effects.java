package com.erul.fixcore.halo;

import static com.erul.fixcore.halo.Ability.*;
import static com.erul.fixcore.halo.Settings.Value.*;

import com.erul.fixcore.early.HaloPotionAccess;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.network.play.server.S39PacketPlayerAbilities;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.world.BlockEvent;

public final class Effects {
    static final UUID WALK_MOD=UUID.fromString("ba63ecda-eef2-4287-85c4-6d38bffdf876");
    private static final UUID RESIST_MOD=UUID.fromString("19981777-a286-4835-ac01-40c429871936");

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase!=TickEvent.Phase.END) return;
        EntityPlayer p=e.player;
        Halo.Session session=Halo.session(p);
        if (session==null) return;
        Settings s=session.settings;
        if (s.on(FALL)||s.on(FLY)) p.field_70143_R=0;
        if (s.on(STEP)) {
            if (!session.stepAdjusted) session.oldStep=p.field_70138_W;
            session.stepAdjusted=true;
            p.field_70138_W=Math.max(p.field_70138_W,1.0f);
        } else if (session.stepAdjusted) {
            if (p.field_70138_W==1.0f) p.field_70138_W=session.oldStep;
            session.stepAdjusted=false;
        }
        if (!(p instanceof EntityPlayerMP)) return;
        EntityPlayerMP player=(EntityPlayerMP)p;
        PlayerCapabilities cap=p.field_71075_bZ;
        if (s.on(FLY) && !cap.field_75101_c) {
            cap.field_75101_c=true;
            cap.field_75100_b=true;
            Halo.flightOwnership(p,session,true);
            player.func_71016_p();
        } else if (s.on(HOVER) && cap.field_75101_c && !cap.field_75100_b) {
            cap.field_75100_b=true;
            // TenkeiTech treats sendPlayerAbilities as a new grant and relinquishes its wand's flight.
            // Only the flying state changed here. Leave the existing permission with its owner.
            if (player.field_71135_a!=null) player.field_71135_a.func_147359_a(new S39PacketPlayerAbilities(cap));
        } else if (!s.on(FLY) && session.grantedFlight) {
            if (!cap.field_75098_d) {
                cap.field_75100_b=false;
                cap.field_75101_c=false;
                player.func_71016_p();
            }
            Halo.flightOwnership(p,session,false);
        }
        double speed=0;
        if (p.func_70090_H()) {
            if (s.on(SWIM)) speed=1;
        } else if (s.on(SPEED) && !cap.field_75100_b) speed=s.get(WALK)/10d-1;
        update(p.func_110148_a(SharedMonsterAttributes.field_111263_d),WALK_MOD,speed,2);
        update(p.func_110148_a(SharedMonsterAttributes.field_111266_c),RESIST_MOD,s.on(KNOCKBACK)?1:0,0);
        if (s.on(PROTECT)) {
            p.func_70606_j(p.func_110138_aP());
            p.field_70143_R=0;
            p.field_70725_aQ=0;
            p.field_70737_aN=0;
        }
        if (s.on(FIRE) || s.on(PROTECT)) p.func_70066_B();
        if (s.on(AIR) || s.on(PROTECT)) p.func_70050_g(300);
        if (s.on(NIGHT) && p.field_70173_aa%20==0) {
            PotionEffect effect=p.func_70660_b(Potion.field_76439_r);
            if (effect==null || effect.func_76459_b()<240) p.func_70690_d(new PotionEffect(Potion.field_76439_r.field_76415_H,270,0,true));
        }
        if (s.on(PROTECT) || s.on(MILK) && p.field_70173_aa%10==0) {
            for (Object value:new ArrayList<>(p.func_70651_bq())) {
                PotionEffect effect=(PotionEffect)value;
                if (negative(effect)) p.func_82170_o(effect.func_76456_a());
            }
        }
    }

    private static boolean negative(PotionEffect effect) {
        int id=effect.func_76456_a();
        if (id < 0 || id >= Potion.field_76425_a.length) return false;
        Potion potion = Potion.field_76425_a[id];
        return potion != null && ((HaloPotionAccess) potion).erul$isBadEffect();
    }

    private static void update(IAttributeInstance attribute,UUID id,double amount,int op) {
        if (attribute==null) return;
        AttributeModifier prior=attribute.func_111127_a(id);
        if (prior!=null && prior.func_111164_d()==amount) return;
        if (prior!=null) attribute.func_111124_b(prior);
        if (amount!=0) attribute.func_111121_a(new AttributeModifier(id,"ERUL Halo",amount,op).func_111168_a(false));
    }

    @SubscribeEvent public void jump(LivingEvent.LivingJumpEvent e) {
        if (!(e.entityLiving instanceof EntityPlayer)) return;
        EntityPlayer p=(EntityPlayer)e.entityLiving;
        if (Halo.active(p,JUMP) && !p.field_71075_bZ.field_75100_b) {
            p.field_70181_x*=1.25+Halo.session(p).settings.get(HEIGHT)*.5;
        }
    }

    @SubscribeEvent public void attack(LivingAttackEvent e) {
        if (!(e.entityLiving instanceof EntityPlayer)) return;
        EntityPlayer p=(EntityPlayer)e.entityLiving;
        if (Halo.active(p,FIELD) || (Halo.active(p,FIRE) && e.source.func_76347_k())) e.setCanceled(true);
    }

    @SubscribeEvent public void fall(LivingFallEvent e) {
        if (e.entityLiving instanceof EntityPlayer && Halo.active((EntityPlayer)e.entityLiving,FALL)) e.setCanceled(true);
    }

    @SubscribeEvent public void harvest(PlayerEvent.HarvestCheck e) {
        if (Halo.singleBreak(e.entityPlayer)) e.success=true;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void cropItems(net.minecraftforge.event.entity.EntityJoinWorldEvent event) {
        if (!event.world.field_72995_K && event.entity instanceof net.minecraft.entity.item.EntityItem)
            HaloHarvest.capture(event);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void collect(BlockEvent.HarvestDropsEvent e) {
        if (e.world.field_72995_K || !(e.harvester instanceof EntityPlayerMP)) return;
        EntityPlayerMP player=(EntityPlayerMP)e.harvester;
        if (HaloHarvest.collecting(player,e.x,e.y,e.z)) return;
        Halo.Session session=Halo.session(player);
        if (session==null) return;
        AeBinding.collectDrops(player,session,e.drops);
    }

    @SubscribeEvent public void speed(PlayerEvent.BreakSpeed e) {
        EntityPlayer p=e.entityPlayer;
        Halo.Session session=Halo.session(p);
        if (session==null) return;
        Settings s=session.settings;
        if (s.usable(GUARD,p)) e.setCanceled(true);
        else if (s.usable(FAST,p) && !s.on(MINING)) e.newSpeed=Math.max(e.newSpeed,2048);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public void protect(BlockEvent.BreakEvent e) {
        EntityPlayer p=e.getPlayer();
        Halo.Session session=Halo.session(p);
        if (session==null) return;
        Settings s=session.settings;
        if (s.usable(GUARD,p)) {
            e.setCanceled(true);
            return;
        }
        if (session.single || s.usable(CHAIN,p) || s.get(COOLDOWN)==0) return;
        if (p.field_71071_by.func_70448_g()!=null && !s.usable(FAST,p)) return;
        long time=e.world.func_82737_E();
        if (time<session.nextMine) e.setCanceled(true);
        else session.nextMine=time+s.get(COOLDOWN);
    }

    public static boolean mine(EntityLivingBase entity, Ability ability) {
        if (!(entity instanceof EntityPlayer)) return false;
        EntityPlayer player=(EntityPlayer)entity;
        Halo.Session session=Halo.session(player);
        return session!=null && session.settings.usable(ability,player);
    }
}
