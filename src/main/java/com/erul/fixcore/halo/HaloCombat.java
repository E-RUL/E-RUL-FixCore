/*
 * Adapted from TenkeiTech 1.1.7 UniversalWandCombatHandler for item-independent melee.
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.erul.fixcore.halo;

import static com.erul.fixcore.halo.Ability.*;
import static com.erul.fixcore.halo.Settings.Value.AREA;
import static com.erul.fixcore.halo.Settings.Value.DAMAGE;

import com.erul.fixcore.early.HaloDropAccess;
import com.erul.fixcore.early.HaloLivingAccess;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityDragonPart;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.monster.EntityPigZombie;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import vazkii.botania.common.entity.EntityDoppleganger;

public final class HaloCombat {
    private final ThreadLocal<Boolean> attacking = new ThreadLocal<>();
    private final Map<EntityLivingBase, Boolean> rewarded = new WeakHashMap<>();
    private EntityLivingBase forcing;
    private boolean dropsAttempted;

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public void protect(LivingAttackEvent event) {
        if (!(event.entityLiving instanceof EntityPlayer)) return;
        EntityPlayer player = (EntityPlayer) event.entityLiving;
        Halo.Session session = Halo.session(player);
        if (session == null) return;
        if (session.settings.on(FIELD) || session.settings.on(PROTECT)
                || session.settings.on(STEALTH) && event.source.func_76346_g() instanceof EntityLiving) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void clearTargets(LivingEvent.LivingUpdateEvent event) {
        EntityLivingBase entity = event.entityLiving;
        if (entity.field_70170_p.field_72995_K) return;
        if (entity instanceof EntityLiving && HaloHooks.hidden(((EntityLiving) entity).func_70638_az()))
            ((EntityLiving) entity).func_70624_b(null);
        if (HaloHooks.hidden(entity.func_70643_av())) entity.func_70604_c(null);
        if (entity instanceof EntityCreature && HaloHooks.hidden(((EntityCreature) entity).func_70777_m()))
            ((EntityCreature) entity).func_70784_b(null);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void preventDeath(LivingDeathEvent event) {
        if (event.entityLiving instanceof EntityPlayer && Halo.active((EntityPlayer) event.entityLiving, PROTECT)) {
            event.setCanceled(true);
            event.entityLiving.func_70606_j(event.entityLiving.func_110138_aP());
        }
    }

    private static boolean eligible(EntityPlayer player, EntityLivingBase target) {
        if (target == null || target instanceof EntityPlayer || target.field_70128_L || target.func_110143_aJ() <= 0
                || target.field_70170_p != player.field_70170_p || player.func_142014_c(target)) return false;
        if (target instanceof EntityTameable && ((EntityTameable) target).func_70909_n()) {
            EntityLivingBase owner = ((EntityTameable) target).func_70902_q();
            if (owner == null || owner == player || player.func_142014_c(owner)) return false;
        }
        return !((HaloLivingAccess) target).erul$isDead();
    }

    // Run before the held item or the victim gets to turn the attack into a damage calculation.
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void kill(AttackEntityEvent event) {
        EntityPlayer player = event.entityPlayer;
        if (event.isCanceled() || player.field_70170_p.field_72995_K || player.field_70128_L || attacking.get() != null) return;
        Halo.Session session = Halo.session(player);
        if (session == null || !session.settings.on(KILL)) return;
        Object parent = event.target instanceof EntityDragonPart ? ((EntityDragonPart) event.target).field_70259_a : event.target;
        if (!(parent instanceof EntityLivingBase)) return;
        EntityLivingBase target = (EntityLivingBase) parent;
        if (!eligible(player, target)) return;
        event.setCanceled(true);
        attack(player, target, event.target, session.settings, true);
    }

    // Run after other melee bonuses and before vanilla armor and resistance. Secondary
    // hits need the same base override, but must never start another area attack.
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void damage(LivingHurtEvent event) {
        if (event.entityLiving instanceof EntityPlayer && Halo.active((EntityPlayer) event.entityLiving, PROTECT)) {
            event.setCanceled(true);
            return;
        }
        Entity source = event.source.func_76346_g();
        if (event.isCanceled() || event.ammount <= 0 || !(source instanceof EntityPlayer)
                || source.field_70170_p.field_72995_K || source.field_70128_L || event.source.func_76364_f() != source
                || !"player".equals(event.source.func_76355_l())) return;
        EntityPlayer player = (EntityPlayer) source;
        Halo.Session session = Halo.session(player);
        if (session == null || !session.settings.on(AOE) || !eligible(player, event.entityLiving)) return;
        event.ammount = session.settings.get(DAMAGE);
        if (attacking.get() == null && session.settings.get(AREA) > 0)
            attack(player, event.entityLiving, event.entityLiving, session.settings, false);
    }

    private void attack(EntityPlayer player, EntityLivingBase primary, Entity center, Settings settings, boolean force) {
        int radius = settings.on(AOE) ? settings.get(AREA) : 0;
        double x = center.field_70165_t, y = center.field_70163_u, z = center.field_70161_v;
        World world = player.field_70170_p;
        attacking.set(true);
        try {
            if (force) forceKill(player, primary);
            if (radius == 0) return;
            AxisAlignedBB box = AxisAlignedBB.func_72330_a(x-radius, y-3, z-radius, x+radius, y+3, z+radius);
            for (Object value : new ArrayList<>(world.func_72872_a(EntityLivingBase.class, box))) {
                if (player.field_70128_L || player.field_70170_p != world) break;
                EntityLivingBase target = (EntityLivingBase) value;
                if (target == primary || !eligible(player, target)
                        || MinecraftForge.EVENT_BUS.post(new AttackEntityEvent(player, target)) || !eligible(player, target)) continue;
                if (force) forceKill(player, target);
                else target.func_70097_a(DamageSource.func_76365_a(player), settings.get(DAMAGE));
            }
        } finally {
            attacking.remove();
        }
    }

    private void forceKill(EntityPlayer player, EntityLivingBase target) {
        DamageSource source = DamageSource.func_76365_a(player);
        HaloLivingAccess access = (HaloLivingAccess) target;
        forcing = target;
        dropsAttempted = false;
        try {
            if (target instanceof EntityWither) ((EntityWither) target).func_82215_s(0);
            if (target instanceof EntityDoppleganger) ((EntityDoppleganger) target).setInvulTime(0);
            access.erul$setAttacker(player);
            access.erul$setRecentlyHit(100);
            float health = target.func_110143_aJ();
            target.func_110142_aN().func_94547_a(source, health, health);
            target.func_70606_j(0);
            if (!access.erul$isDead() && !target.field_70128_L) target.func_70645_a(source);
            if (!access.erul$isDead() && !target.field_70128_L) {
                // The native death handler declined. Never repeat a drop event it already posted.
                access.erul$setDead(true);
                target.func_70604_c(player);
                player.func_70074_a(target);
                if (!dropsAttempted && target.field_70170_p.func_82736_K().func_82766_b("doMobLoot"))
                    fallbackDrops(player, target, source, access);
                target.field_70170_p.func_72960_a(target, (byte) 3);
            }
            // Zero-health targets keep the native XP, delayed removal and boss animation.
            if (!target.field_70128_L && target.func_110143_aJ() > 0) target.field_70170_p.func_72900_e(target);
        } finally {
            forcing = null;
        }
    }

    private static void fallbackDrops(EntityPlayer player, EntityLivingBase target, DamageSource source, HaloLivingAccess access) {
        HaloDropAccess capture = (HaloDropAccess) target;
        boolean previous = capture.erul$isCapturing();
        ArrayList<EntityItem> items = capture.erul$getDrops();
        ArrayList<EntityItem> saved = new ArrayList<>(items);
        capture.erul$setCapturing(true);
        items.clear();
        try {
            int looting = EnchantmentHelper.func_77519_f(player);
            int roll = 200;
            if (access.erul$canDropLoot()) {
                access.erul$dropItems(true, looting);
                access.erul$dropEquipment(true, looting);
                roll = target.field_70170_p.field_73012_v.nextInt(200) - looting;
                if (roll < 5) access.erul$dropRare(roll <= 0 ? 1 : 0);
            }
            ArrayList<EntityItem> drops = new ArrayList<>(items);
            capture.erul$setCapturing(previous);
            if (!ForgeHooks.onLivingDrops(target, source, drops, looting, true, roll)) {
                for (EntityItem drop : drops) target.field_70170_p.func_72838_d(drop);
            }
        } finally {
            capture.erul$setCapturing(previous);
            items.clear();
            items.addAll(saved);
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST, receiveCanceled=true)
    public void drops(LivingDropsEvent event) {
        EntityLivingBase victim = event.entityLiving;
        if (victim.field_70170_p.field_72995_K) return;
        if (victim == forcing) dropsAttempted = true;
        Entity source = event.source.func_76346_g();
        if (event.isCanceled() || !(source instanceof EntityPlayer) || victim instanceof EntityPlayer
                || source.field_70128_L || source.field_70170_p != victim.field_70170_p) return;
        Halo.Session session = Halo.session((EntityPlayer) source);
        if (session == null || !session.settings.on(CAPTURE) && !session.settings.on(HEAD)
                || rewarded.put(victim, Boolean.TRUE) != null) return;
        if (session.settings.on(CAPTURE)) {
            int id = spawnEggId(victim);
            if (id > 0) addDrop(event, new ItemStack(Items.field_151063_bx, 1, id));
        }
        if (session.settings.on(HEAD)) {
            int skull = -1;
            if (victim instanceof EntitySkeleton) skull = ((EntitySkeleton) victim).func_82202_m() == 1 ? 1 : 0;
            else if (victim instanceof EntityZombie && !(victim instanceof EntityPigZombie)) skull = 2;
            else if (victim instanceof EntityCreeper) skull = 4;
            if (skull >= 0) addDrop(event, new ItemStack(Items.field_151144_bL, 1, skull));
        }
    }

    private static void addDrop(LivingDropsEvent event, ItemStack stack) {
        EntityLivingBase target = event.entityLiving;
        event.drops.add(new EntityItem(target.field_70170_p, target.field_70165_t, target.field_70163_u, target.field_70161_v, stack));
    }

    private static int spawnEggId(EntityLivingBase victim) {
        int id = EntityList.func_75619_a(victim);
        if (isRegisteredEgg(id, victim.getClass())) return id;
        // Special Mobs registers variant eggs only in the forward map, without classToIDMapping.
        int found = Integer.MAX_VALUE;
        for (Object key : EntityList.field_75627_a.keySet()) {
            if (!(key instanceof Integer)) continue;
            int candidate = (Integer) key;
            if (isRegisteredEgg(candidate, victim.getClass()))
                found = Math.min(found, candidate);
        }
        if (found != Integer.MAX_VALUE) return found;
        Class<?> base = null;
        for (Class<?> type = victim.getClass(); type != null; type = type.getSuperclass()) {
            if (type.getName()
                .startsWith("net.minecraft.entity.monster.")) {
                base = type;
                break;
            }
        }
        if (base == null) return -1;
        // Replaced vanilla mobs (for example Ender Expansion's Enderman) retain the nearest vanilla family egg.
        for (Object key : EntityList.field_75627_a.keySet()) {
            if (!(key instanceof Integer)) continue;
            int candidate = (Integer) key;
            if (candidate <= 0 || candidate > Short.MAX_VALUE) continue;
            Class<?> registered = EntityList.func_90035_a(candidate);
            if (registered != null && (registered == base || base.isAssignableFrom(registered) && base.getSimpleName()
                .equals("Entity" + EntityList.func_75617_a(candidate)))) found = Math.min(found, candidate);
        }
        return found == Integer.MAX_VALUE ? -1 : found;
    }

    private static boolean isRegisteredEgg(int id, Class<?> type) {
        return id > 0 && id <= Short.MAX_VALUE
            && EntityList.field_75627_a.containsKey(id)
            && EntityList.func_90035_a(id) == type;
    }
}
