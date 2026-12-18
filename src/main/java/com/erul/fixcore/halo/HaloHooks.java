package com.erul.fixcore.halo;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;

/** Direct hooks from other installed mods into the player's Halo settings. */
public final class HaloHooks {
    private HaloHooks() {}

    public static boolean hidden(net.minecraft.entity.Entity target) {
        return target instanceof EntityPlayer && Halo.active((EntityPlayer) target, Ability.STEALTH);
    }

    public static double containerDistance(EntityPlayer player, double x, double y, double z) {
        double distance = player.func_70092_e(x, y, z);
        double reach = Halo.blockReach(player, 0);
        // Container checks measure feet to block center, while targeting measures eyes to face.
        return reach > 0 && distance <= (reach + 2.5) * (reach + 2.5) ? 0 : distance;
    }

    public static boolean passive(boolean original, EntityLivingBase living, String name) {
        return original || living instanceof EntityPlayer
            && Halo.active((EntityPlayer) living, Ability.valueOf(name));
    }

    public static boolean suppressWarp(EntityPlayer player) {
        return Halo.active(player,Ability.WARP);
    }

    public static boolean hazard(boolean original, EntityLivingBase living, Object hazard) {
        return passive(original, living, "SPACE".equals(String.valueOf(hazard)) ? "SPACE" : "HAZMAT");
    }

    public static int bees(int original, EntityLivingBase living) {
        return passive(false, living, "BEE") ? Math.max(original, 4) : original;
    }

    public static float vis(float original, EntityPlayer player) {
        return Halo.active(player, Ability.VIS) ? Math.max(original, 0.20f) : original;
    }

    public static ItemStack goggles(InventoryPlayer inventory, int slot) {
        if (slot == 3 && Halo.active(inventory.field_70458_d, Ability.GOGGLES))
            return new ItemStack(thaumcraft.common.config.ConfigItems.itemGoggles);
        return inventory.func_70440_f(slot);
    }
}
