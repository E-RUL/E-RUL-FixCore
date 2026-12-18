/*
 * SPDX-FileCopyrightText: 2021 ThetaDev
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: MIT
 */
package com.erul.fixcore.halo;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import static com.erul.fixcore.halo.Ability.BUILD;
import static com.erul.fixcore.halo.Settings.Value.CORE;

/** Port of TenkeiTech's 1.7.10 placement context, attached to a player's Halo session. */
final class BuildingContext {
    static final int MAX_BLOCKS = 1024;
    static final int ANGEL_DISTANCE = 16;
    static final int DESTRUCTION_BLOCKS = 81;

    static final class Position {
        final int x, y, z;

        Position(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        Position offset(ForgeDirection direction) {
            return new Position(x + direction.offsetX, y + direction.offsetY, z + direction.offsetZ);
        }

        long key() {
            return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (y & 0xFFFL);
        }
    }

    final EntityPlayer player;
    final World world;
    final Halo.Session session;
    final MovingObjectPosition hit;
    final Position origin;
    final Block target;
    final int metadata;
    final ForgeDirection face;
    final float hitX, hitY, hitZ;
    final int core;
    final boolean air;
    private final int machineId;

    private BuildingContext(EntityPlayer player, Halo.Session session, MovingObjectPosition hit, boolean air) {
        this.player = player;
        this.world = player.field_70170_p;
        this.session = session;
        this.hit = hit;
        this.origin = new Position(hit.field_72311_b, hit.field_72312_c, hit.field_72309_d);
        this.target = world.func_147439_a(origin.x, origin.y, origin.z);
        this.metadata = world.func_72805_g(origin.x, origin.y, origin.z);
        this.face = ForgeDirection.getOrientation(hit.field_72310_e);
        this.hitX = (float) (hit.field_72307_f.field_72450_a - origin.x);
        this.hitY = (float) (hit.field_72307_f.field_72448_b - origin.y);
        this.hitZ = (float) (hit.field_72307_f.field_72449_c - origin.z);
        this.core = session.settings.get(CORE);
        this.air = air;
        this.machineId = BuildingMaterial.machineId(world, origin);
    }

    static BuildingContext create(EntityPlayer player, Halo.Session session, MovingObjectPosition hit) {
        if (player == null || session == null || hit == null
                || !"BLOCK".equals(((Enum<?>) hit.field_72313_a).name())
                || hit.field_72310_e < 0 || hit.field_72310_e > 5 || hit.field_72307_f == null
                || !loaded(player.field_70170_p, hit.field_72311_b, hit.field_72312_c, hit.field_72309_d)) return null;
        BuildingContext context = new BuildingContext(player, session, hit, false);
        return context.core == 1
            ? (context.target != net.minecraft.init.Blocks.field_150350_a ? context : null)
            : context.matches(context.origin) ? context : null;
    }

    static BuildingContext createAir(EntityPlayer player, Halo.Session session) {
        if (player == null || player.field_70170_p == null || session == null || session.settings.get(CORE) != 1
                || !player.field_71075_bZ.field_75098_d && player.field_70143_R > 10F) return null;
        Vec3 look = player.func_70040_Z();
        if (look == null) return null;
        int x = (int) Math.round(player.field_70165_t + look.field_72450_a * 2D);
        int y = (int) Math.round((player.field_70121_D.field_72338_b + player.field_70121_D.field_72337_e) / 2D
            + look.field_72448_b * 2D);
        int z = (int) Math.round(player.field_70161_v + look.field_72449_c * 2D);
        if (!loaded(player.field_70170_p, x, y, z)) return null;
        ForgeDirection direction = Math.abs(look.field_72450_a) >= Math.abs(look.field_72448_b)
            && Math.abs(look.field_72450_a) >= Math.abs(look.field_72449_c)
                ? (look.field_72450_a > 0D ? ForgeDirection.EAST : ForgeDirection.WEST)
                : Math.abs(look.field_72448_b) >= Math.abs(look.field_72449_c)
                    ? (look.field_72448_b > 0D ? ForgeDirection.UP : ForgeDirection.DOWN)
                    : (look.field_72449_c > 0D ? ForgeDirection.SOUTH : ForgeDirection.NORTH);
        return new BuildingContext(player, session,
            new MovingObjectPosition(x, y, z, direction.ordinal(),
                Vec3.func_72443_a(x + 0.5D, y + 0.5D, z + 0.5D)), true);
    }

    boolean supportsPlacement(Position source) {
        if (core != 1) return matches(source);
        return loaded(world, source.x, source.y, source.z)
            && world.func_147439_a(source.x, source.y, source.z) == target
            && world.func_72805_g(source.x, source.y, source.z) == metadata;
    }

    boolean isActive() {
        return !player.field_70128_L && player.field_70170_p == world
            && Halo.session(player) == session && session.settings.on(BUILD)
            && session.settings.get(CORE) == core;
    }

    boolean permeable(Position position) {
        return loaded(world, position.x, position.y, position.z)
            && world.func_147439_a(position.x, position.y, position.z)
                .func_149668_a(world, position.x, position.y, position.z) == null;
    }

    boolean matches(Position source) {
        if (!loaded(world, source.x, source.y, source.z)
                || world.func_147439_a(source.x, source.y, source.z) != target
                || world.func_72805_g(source.x, source.y, source.z) != metadata
                || target == net.minecraft.init.Blocks.field_150350_a
                || target.func_149712_f(world, source.x, source.y, source.z) < 0) return false;
        if (!target.func_149716_u()) return true;
        return core == 0 && machineId > 0 && BuildingMaterial.machineId(world, source) == machineId;
    }

    static boolean loaded(World world, int x, int y, int z) {
        return y >= 0 && y < world.func_72800_K()
            && world.func_72863_F().func_73149_a(x >> 4, z >> 4);
    }
}
