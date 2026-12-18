/*
 * Adapted from TenkeiTech 1.1.7 for E-RUL Halo.
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.erul.fixcore.halo;

/** TT enhanced chain search. Scans concentric shells on the server tick, skipping the origin. */
final class HaloChainSearch {

    @FunctionalInterface
    public interface Matcher {

        boolean matches(int x, int y, int z);
    }

    @FunctionalInterface
    public interface Result {

        void accept(int x, int y, int z);
    }

    private final int sx, sy, sz, limit, radius;
    private final Matcher matcher;
    private int distance = 1, dx = -1, dy = -1, dz, outerZ = -1, innerZ;
    private int found;
    private boolean finished;
    private static final int[] SKIP = new int[0];

    HaloChainSearch(int sx, int sy, int sz, int limit, int radius, Matcher matcher) {
        this.sx = sx;
        this.sy = sy;
        this.sz = sz;
        this.limit = limit;
        this.radius = radius;
        this.matcher = matcher;
        finished = limit <= 0;
    }

    public boolean isFinished() {
        return finished;
    }

    boolean matches(int x, int y, int z) {
        return matcher.matches(x, y, z);
    }

    public int advance(int budget, Result result) {
        int scanned = 0;
        while (!finished && scanned < budget) {
            int[] position = nextEnhanced();
            if (position == null) {
                finished = true;
                break;
            }
            scanned++;
            if (position.length == 0) continue;
            int x = position[0], y = position[1], z = position[2];
            if (!matcher.matches(x, y, z)) continue;
            found++;
            result.accept(x, y, z);
            if (found >= limit) finished = true;
        }
        return scanned;
    }

    private int[] nextEnhanced() {
        if (distance <= radius) {
            if (outerZ < 0) {
                int planar = dx * dx + dy * dy;
                int outer = distance * distance;
                int inner = (distance - 1) * (distance - 1);
                if (planar <= outer) {
                    outerZ = (int) Math.sqrt(outer - planar);
                    innerZ = planar > inner ? 0 : (int) Math.sqrt(inner - planar) + 1;
                    dz = -outerZ;
                }
                if (outerZ < 0 || innerZ > outerZ) {
                    nextRow();
                    return SKIP;
                }
            }
            if (dz > -innerZ && dz < innerZ) dz = innerZ;
            int[] position = new int[] { sx + dx, sy + dy, sz + dz++ };
            if (dz > outerZ) nextRow();
            return position;
        }
        return null;
    }

    private void nextRow() {
        outerZ = -1;
        if (++dy > distance) {
            dy = -distance;
            if (++dx > distance) {
                distance++;
                dx = dy = -distance;
            }
        }
    }
}
