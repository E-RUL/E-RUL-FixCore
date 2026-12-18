package com.erul.fixcore.halo;

import java.util.Iterator;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.MovingObjectPosition;
import static com.erul.fixcore.halo.Ability.BUILD;
import static com.erul.fixcore.halo.Settings.Value.CORE;

/** Runs the native TenkeiTech construction snapshots from per-player Halo settings. */
final class HaloBuilding {
    private static final int SNAPSHOTS_PER_TICK = 8;
    private static final ConcurrentHashMap<UUID, BuildingJob> JOBS = new ConcurrentHashMap<>();

    private HaloBuilding() {}

    static boolean start(EntityPlayerMP player, MovingObjectPosition hit) {
        Halo.Session session = Halo.session(player);
        if (session == null || !validOwner(player, session, session.settings.get(CORE))) return false;
        BuildingContext context = BuildingContext.create(player, session, hit);
        if (context == null) return false;
        return enqueue(player, new BuildingJob(context));
    }

    static boolean placeInAir(EntityPlayerMP player) {
        Halo.Session session = Halo.session(player);
        if (!validOwner(player, session, 1)) return false;
        BuildingContext context = BuildingContext.createAir(player, session);
        if (context == null) return false;
        BuildingJob job = new BuildingJob(context);
        if (job.snapshots().isEmpty()) return false;
        boolean placed = job.executeNext() == BuildingSnapshot.Result.CHANGED;
        job.finish();
        return placed;
    }

    private static boolean enqueue(EntityPlayerMP player, BuildingJob job) {
        if (job.snapshots().isEmpty()) return false;
        JOBS.put(player.func_110124_au(), job);
        return true;
    }

    static boolean isTarget(MovingObjectPosition hit, int x, int y, int z, int side) {
        return hit != null && "BLOCK".equals(((Enum<?>) hit.field_72313_a).name())
            && hit.field_72311_b == x && hit.field_72312_c == y && hit.field_72309_d == z
            && hit.field_72310_e == side;
    }

    private static boolean validOwner(EntityPlayerMP player, Halo.Session session, int core) {
        return player != null && session != null && session.settings.usable(BUILD,player)
            && session.settings.get(CORE) == core
            && !player.field_70128_L;
    }

    static void tick() {
        Iterator<java.util.Map.Entry<UUID, BuildingJob>> entries = JOBS.entrySet().iterator();
        while (entries.hasNext()) {
            java.util.Map.Entry<UUID, BuildingJob> entry = entries.next();
            BuildingJob job = entry.getValue();
            if (!job.current()) {
                job.finish();
                JOBS.remove(entry.getKey(), job);
                continue;
            }
            int processed = 0;
            while (processed < SNAPSHOTS_PER_TICK && !job.finished() && job.current()) {
                BuildingSnapshot.Result result = job.executeNext();
                if (result == BuildingSnapshot.Result.STOP) break;
                processed++;
            }
            if (job.finished() || !job.current()) {
                job.finish();
                JOBS.remove(entry.getKey(), job);
            }
        }
    }

    static void clear() {
        for (BuildingJob job : JOBS.values()) job.finish();
        JOBS.clear();
    }

}
