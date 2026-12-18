package com.erul.fixcore.halo;

import net.minecraft.entity.player.EntityPlayer;

/** Keep native block callbacks from using or damaging the real item for a virtual action. */
public final class HaloHand implements AutoCloseable {
    private static final ThreadLocal<EntityPlayer> EMPTY = new ThreadLocal<>();
    private final EntityPlayer previous;

    private HaloHand(EntityPlayer player) {
        previous = EMPTY.get();
        EMPTY.set(player);
    }

    static HaloHand empty(EntityPlayer player) {
        return player.func_70694_bm() == null ? null : new HaloHand(player);
    }

    public static boolean hidden(EntityPlayer player) {
        return EMPTY.get() == player;
    }

    @Override public void close() {
        if (previous == null) EMPTY.remove();
        else EMPTY.set(previous);
    }
}
