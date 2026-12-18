/*
 * Adapted from TenkeiTech 1.1.7 UniversalWandCropHarvest and CropsNhHarvestCompat.
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.erul.fixcore.halo;

import static com.erul.fixcore.halo.Ability.GUARD;
import static com.erul.fixcore.halo.Ability.HARVEST;
import static com.erul.fixcore.halo.Ability.STICKS;

import com.erul.fixcore.early.HaloBlockDrops;
import com.gtnewhorizon.cropsnh.api.ICropStickTile;
import cpw.mods.fml.common.eventhandler.Event;
import ic2.api.crops.ICropTile;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.block.IGrowable;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.BlockStem;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Item;
import net.minecraft.init.Items;
import net.minecraft.world.World;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.WorldServer;
import net.minecraft.init.Blocks;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.world.BlockEvent;

/** Direct automated crop harvesting from the player's own Halo settings. */
final class HaloHarvest {
    private static int cursor;
    private static final ThreadLocal<HarvestScope> ACTIVE = new ThreadLocal<>();

    private HaloHarvest() {}

    static void tick() {
        List<EntityPlayerMP> players = new ArrayList<>();
        for (WorldServer world : net.minecraftforge.common.DimensionManager.getWorlds())
            for (Object value : world.field_73010_i)
                if (value instanceof EntityPlayerMP) players.add((EntityPlayerMP) value);
        if (players.isEmpty()) return;
        cursor = Math.floorMod(cursor, players.size());
        for (int index = 0; index < players.size(); index++) {
            EntityPlayerMP player = players.get((cursor + index) % players.size());
            if (player.field_70173_aa % 10 != 0) continue;
            Halo.Session session = Halo.session(player);
            if (session == null || !session.settings.usable(HARVEST,player) || session.settings.on(GUARD)) continue;
            try (HaloHand ignored=HaloHand.empty(player)) {
                harvestNearby(player, session);
            }
        }
        cursor++;
    }

    private static void harvestNearby(EntityPlayerMP player, Halo.Session session) {
        int centerX = (int)Math.floor(player.field_70165_t);
        int centerY = (int)Math.floor(player.field_70163_u);
        int centerZ = (int)Math.floor(player.field_70161_v);
        int harvested = 0;
        for (int y = centerY - 1; y <= centerY + 2 && harvested < 2; y++)
            for (int x = centerX - 4; x <= centerX + 4 && harvested < 2; x++)
                for (int z = centerZ - 4; z <= centerZ + 4 && harvested < 2; z++) {
                    if (player.func_70092_e(x + .5, y + .5, z + .5) > 36
                            || !player.field_70170_p.func_72899_e(x, y, z)) continue;
                    Block block = player.field_70170_p.func_147439_a(x, y, z);
                    int metadata = player.field_70170_p.func_72805_g(x, y, z);
                    TileEntity tile = player.field_70170_p.func_147438_o(x, y, z);
                    if (tile instanceof ICropTile && !(tile instanceof ICropStickTile)) {
                        if (!session.settings.on(STICKS) || !canEdit(player,x,y,z)) continue;
                        ICropTile crop = (ICropTile)tile;
                        if (crop.getCrop()==null || !crop.getCrop().canBeHarvested(crop)
                                || !postBreakEvent(player, block, metadata, x, y, z)) continue;
                        ItemStack[] drops = crop.harvest_automated(false);
                        List<ItemStack> items = new ArrayList<>();
                        if (drops != null) for (ItemStack stack : drops) if (stack != null) items.add(stack);
                        AeBinding.collectDrops(player, session, items);
                        for (ItemStack stack : items) if (stack.field_77994_a > 0)
                            player.field_70170_p.func_72838_d(new net.minecraft.entity.item.EntityItem(
                                player.field_70170_p,x+.5,y+.5,z+.5,stack));
                        harvested++;
                        continue;
                    }
                    if (block instanceof BlockStem && metadata >= 7) {
                        for (int dx = -1; dx <= 1 && harvested < 2; dx++)
                            for (int dz = -1; dz <= 1 && harvested < 2; dz++) {
                                if (Math.abs(dx) + Math.abs(dz) != 1) continue;
                                int fruitX = x + dx, fruitZ = z + dz;
                                if (!player.field_70170_p.func_72899_e(fruitX, y, fruitZ)) continue;
                                Block fruit = player.field_70170_p.func_147439_a(fruitX, y, fruitZ);
                                if ((fruit == Blocks.field_150423_aK || fruit == Blocks.field_150440_ba)
                                        && canEdit(player,fruitX,y,fruitZ)
                                        && harvestFruit(player, session, fruitX, y, fruitZ)) harvested++;
                            }
                    } else if ((tile instanceof ICropStickTile || block instanceof BlockBush || block == Blocks.field_150388_bm)
                            && harvest(player, session.settings.on(STICKS), x, y, z)) harvested++;
                }
    }

    // Native crop handlers may spawn items directly, or fire a harvest event with a
    // null harvester. Capture only the synchronous drops from this crop, then release
    // the buffer outside the scope so leftovers cannot be inserted a second time.
    private static final class HarvestScope implements AutoCloseable {
        final EntityPlayerMP player;
        final Halo.Session session;
        final World world;
        final int x, y, z;
        final List<ItemStack> drops = new ArrayList<>();

        HarvestScope(EntityPlayerMP player, Halo.Session session, int x, int y, int z) {
            this.player = player;
            this.session = session;
            this.world = player.field_70170_p;
            this.x = x;
            this.y = y;
            this.z = z;
            ACTIVE.set(this);
        }

        @Override public void close() {
            ACTIVE.remove();
            AeBinding.collectDrops(player, session, drops);
            for (ItemStack stack : drops) {
                EntityItem item = new EntityItem(world, x+.5, y+.5, z+.5, stack);
                item.field_145804_b = 10;
                world.func_72838_d(item);
            }
        }
    }

    private static HarvestScope begin(EntityPlayerMP player, Halo.Session session, int x, int y, int z) {
        if (session == null || ACTIVE.get() != null
                || !session.settings.on(Ability.STORE) && !session.settings.on(Ability.COLLECT)) return null;
        return new HarvestScope(player, session, x, y, z);
    }

    static boolean collecting(EntityPlayerMP player, int x, int y, int z) {
        HarvestScope scope = ACTIVE.get();
        return scope != null && scope.player == player && scope.x == x && scope.y == y && scope.z == z;
    }

    static void capture(EntityJoinWorldEvent event) {
        HarvestScope scope = ACTIVE.get();
        if (scope == null || scope.world != event.world || !(event.entity instanceof EntityItem)) return;
        EntityItem item = (EntityItem) event.entity;
        if (item.field_70128_L || item.func_70092_e(scope.x+.5, scope.y+.5, scope.z+.5) > 2.25) return;
        ItemStack stack = item.func_92059_d();
        if (stack == null || stack.field_77994_a <= 0) return;
        scope.drops.add(stack.func_77946_l());
        item.field_98038_p = false;
        item.func_70106_y();
        event.setCanceled(true);
    }

    private static boolean harvestFruit(EntityPlayerMP player, Halo.Session session, int x, int y, int z) {
        try (HarvestScope ignored = begin(player, session, x, y, z)) {
            return player.field_71134_c.func_73084_b(x, y, z);
        }
    }

    private static boolean isMature(World world, int x, int y, int z) {
        if (!world.func_72899_e(x, y, z)) return false;
        Block crop = world.func_147439_a(x, y, z);
        int age = world.func_72805_g(x, y, z);
        if (crop instanceof BlockCrops) return age == 7;
        if (crop == Blocks.field_150388_bm) return age == 3;
        // Other bush crops may expose their growth limit through IGrowable rather than BlockCrops.
        // Only their native activation is used below; this does not authorize a guessed reset or seed.
        return crop instanceof BlockBush && crop instanceof IGrowable
            && !((IGrowable) crop).func_149851_a(world, x, y, z, false);
    }

    private static boolean harvest(EntityPlayerMP player, boolean sticks, int x, int y, int z) {
        World world = player.field_70170_p;
        TileEntity originalTile = world.func_147438_o(x, y, z);
        boolean cropSticks = originalTile instanceof ICropStickTile;
        if (cropSticks ? !sticks || !((ICropStickTile) originalTile).canHarvest() : !isMature(world, x, y, z)) return false;
        if (!canEdit(player, x, y, z)) return false;
        try (HarvestScope ignored = begin(player, Halo.session(player), x, y, z)) {
            return activateCrop(player, x, y, z, originalTile);
        }
    }

    private static boolean activateCrop(EntityPlayerMP player, int x, int y, int z, TileEntity originalTile) {
        World world = player.field_70170_p;
        Block crop = world.func_147439_a(x, y, z);
        int age = world.func_72805_g(x, y, z);
        PlayerInteractEvent event = ForgeEventFactory
            .onPlayerInteract(player, PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK, x, y, z, 1, world);
        // EnderCore can harvest and cancel the interaction in the same event.
        if (world.func_147439_a(x, y, z) != crop || world.func_72805_g(x, y, z) != age) return true;
        if (event.isCanceled() || event.useBlock == Event.Result.DENY) return false;
        if (originalTile instanceof ICropStickTile) {
            if (world.func_147438_o(x, y, z) != originalTile) return true;
            ICropStickTile tile = (ICropStickTile) originalTile;
            return tile.canHarvest() && tile.doPlayerHarvest(player, false);
        }
        if (crop.func_149727_a(world, x, y, z, player, 1, 0.5F, 0.5F, 0.5F)) return true;
        if (world.func_147439_a(x, y, z) != crop || world.func_72805_g(x, y, z) != age) return true;
        // Unknown mod plants must implement their own harvest; never guess their seed or reset state.
        Item seed = crop == Blocks.field_150464_aj ? Items.field_151014_N
            : crop == Blocks.field_150459_bM ? Items.field_151172_bF
                : crop == Blocks.field_150469_bN ? Items.field_151174_bG : crop == Blocks.field_150388_bm ? Items.field_151075_bm : null;
        if (seed == null) return false;
        ArrayList<ItemStack> drops = new ArrayList<>(((HaloBlockDrops) crop).erul$getDrops(world, x, y, z, age, 0));
        boolean reserved = false;
        for (ItemStack drop : drops) {
            if (drop != null && drop.func_77973_b() == seed && drop.field_77994_a > 0) {
                drop.field_77994_a--;
                reserved = true;
                break;
            }
        }
        if (!reserved || !world.func_72921_c(x, y, z, 0, 3)) return false;
        if (!world.func_82736_K()
            .func_82766_b("doTileDrops")) return true;
        float chance = ForgeEventFactory.fireBlockHarvesting(drops, world, crop, x, y, z, age, 0, 1F, false, player);
        for (ItemStack drop : drops) {
            if (drop != null && drop.field_77994_a > 0 && world.field_73012_v.nextFloat() <= chance) {
                net.minecraft.entity.item.EntityItem item = new net.minecraft.entity.item.EntityItem(
                    world,
                    x + 0.5D,
                    y + 0.5D,
                    z + 0.5D,
                    drop);
                item.field_145804_b = 10;
                world.func_72838_d(item);
            }
        }
        return true;
    }

    private static boolean postBreakEvent(EntityPlayerMP player, Block block, int metadata, int x, int y, int z) {
        BlockEvent.BreakEvent event = ForgeHooks.onBlockBreakEvent(player.field_70170_p,
            player.field_71134_c.func_73081_b(), player, x, y, z);
        return event != null && !event.isCanceled() && event.block == block && event.blockMetadata == metadata;
    }

    private static boolean canEdit(EntityPlayerMP player,int x,int y,int z) {
        return player.field_70170_p.func_72962_a(player,x,y,z)
            && player.func_82247_a(x,y,z,1,null);
    }
}
