/*
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: MIT
 */
package com.erul.fixcore.halo;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.BlockSnapshot;

/** Accesses Forge's World snapshot fields while keeping the offline FixCore compile surface SRG-only. */
final class ForgeBlockSnapshots {
    private static final Field CAPTURING = field("captureBlockSnapshots");
    private static final Field SNAPSHOTS = field("capturedBlockSnapshots");
    private static final Field RESTORING = field("restoringBlockSnapshots");
    private static final Method COMMIT = method("markAndNotifyBlock",
        int.class, int.class, int.class, Chunk.class, Block.class, Block.class, int.class);

    private ForgeBlockSnapshots() {}

    static boolean capturing(World world) {
        return getBoolean(CAPTURING, world);
    }

    @SuppressWarnings("unchecked")
    static List<BlockSnapshot> list(World world) {
        try {
            return (List<BlockSnapshot>) SNAPSHOTS.get(world);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot read Forge block snapshots", failure);
        }
    }

    static void capturing(World world, boolean value) {
        setBoolean(CAPTURING, world, value);
    }

    static void restoring(World world, boolean value) {
        setBoolean(RESTORING, world, value);
    }

    static void commit(World world, List<BlockSnapshot> snapshots) {
        for (BlockSnapshot snapshot : snapshots) {
            Block placed = world.func_147439_a(snapshot.x, snapshot.y, snapshot.z);
            placed.func_149726_b(world, snapshot.x, snapshot.y, snapshot.z);
            try {
                if (COMMIT == null) throw new NoSuchMethodException("markAndNotifyBlock");
                COMMIT.invoke(world, snapshot.x, snapshot.y, snapshot.z, null,
                    snapshot.replacedBlock, placed, snapshot.flag);
            } catch (ReflectiveOperationException failure) {
                world.func_147471_g(snapshot.x, snapshot.y, snapshot.z);
                world.func_147460_e(snapshot.x, snapshot.y, snapshot.z, snapshot.replacedBlock);
            }
        }
    }

    private static Field field(String name) {
        try {
            Field field = World.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    private static Method method(String name, Class<?>... parameterTypes) {
        try {
            Method method = World.class.getDeclaredMethod(name, parameterTypes);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException failure) {
            return null;
        }
    }

    private static boolean getBoolean(Field field, World world) {
        try {
            return field.getBoolean(world);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot read Forge block snapshot state", failure);
        }
    }

    private static void setBoolean(Field field, World world, boolean value) {
        try {
            field.setBoolean(world, value);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot update Forge block snapshot state", failure);
        }
    }
}
