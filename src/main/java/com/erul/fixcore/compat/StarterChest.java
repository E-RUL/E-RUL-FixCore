package com.erul.fixcore.compat;

import betterquesting.api.utils.BigItemStack;
import java.util.Arrays;
import java.util.UUID;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/** The starter quest predates several changes to the world's numeric item IDs. */
public final class StarterChest {
    public static final UUID QUEST = UUID.fromString("304bd5b7-1188-4c22-9cd0-ae2c984e4727");
    private static final String CHEST = "avaritiaddons:CompressedChest";
    private static final String[] NAMES = new String[37];

    static {
        // Slot numbers in the chest, independent of BQ's reward index and NBT list order.
        Arrays.fill(NAMES, 0, 8, "ae2fc:multi_fluid_storage64");
        Arrays.fill(NAMES, 8, 26, "appliedenergistics2:item.ItemAdvancedStorageCell.256k");
        NAMES[26] = NAMES[27] = "appliedenergistics2:item.ItemMultiPart";
        NAMES[28] = "appliedenergistics2:tile.BlockController";
        NAMES[29] = "appliedenergistics2:tile.BlockCreativeEnergyController";
        NAMES[30] = "appliedenergistics2:tile.BlockDrive";
        NAMES[31] = "appliedenergistics2:tile.BlockInterface";
        NAMES[32] = CHEST;
        NAMES[33] = "sciencenotleisure:part_universal_export_bus";
        NAMES[34] = "sciencenotleisure:part_universal_import_bus";
        NAMES[35] = "sciencenotleisure:part_universal_storage_bus";
        NAMES[36] = "sciencenotleisure:pigmee_fumo";
    }

    private StarterChest() {}

    /** Validate on BQ's canClaim path. Only write to the per-claim copy. */
    public static boolean resolve(BigItemStack reward, boolean write) {
        if (!CHEST.equals(Item.field_150901_e.func_148750_c(reward.getBaseStack().func_77973_b()))) return true;
        NBTTagCompound tag = reward.GetTagCompound();
        if (tag == null) return true;
        NBTTagList contents = tag.func_150295_c("Contents", 10);
        if (contents.func_74745_c() != NAMES.length) return true;

        boolean[] seen = new boolean[NAMES.length];
        for (int i = 0; i < NAMES.length; i++) {
            NBTTagCompound stack = contents.func_150305_b(i);
            int slot = stack.func_74762_e("Slot");
            if (!stack.func_150297_b("Slot", 99) || slot < 0 || slot >= NAMES.length || seen[slot]) return false;
            seen[slot] = true;
            Item item = (Item) Item.field_150901_e.func_82594_a(NAMES[slot]);
            if (item == null) return false;
            int id = Item.func_150891_b(item);
            if (id <= 0 || id > Short.MAX_VALUE || Item.func_150899_d(id) != item) return false;
            if (write) stack.func_74777_a("id", (short) id);
        }
        return true;
    }
}
