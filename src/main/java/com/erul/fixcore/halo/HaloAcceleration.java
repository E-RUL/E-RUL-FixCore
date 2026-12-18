/*
 * Adapted from TenkeiTech 1.1.7 UniversalWandAccelerationHandler.
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.erul.fixcore.halo;

import static com.erul.fixcore.halo.Ability.TIME;
import static com.erul.fixcore.halo.Settings.Value.DURATION;
import static com.erul.fixcore.halo.Settings.Value.ENGINE;
import static com.erul.fixcore.halo.Settings.Value.RATE;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.common.tileentities.machines.multi.MTEBrickedBlastFurnace;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/** Time acceleration driven by ring settings, with its own saved targets and owner checks. */
public final class HaloAcceleration {
    public interface Research { void erul$accelerateResearch(int extra); }
    public interface Assembly { boolean erul$isBlocked(); }

    private static final String DATA_NAME = "ERULHaloAcceleration";
    static final int SHORT_DURATION = 600;
    static final int DISPLAY_RANGE = 64;
    static final int SYNC_INTERVAL = 20;
    private static final int HISTORY_PAGE_SIZE = 8;
    private static final ThreadLocal<TileEntity> UPDATING = new ThreadLocal<>();
    private static final ThreadLocal<TileEntity> COMPLETING = new ThreadLocal<>();
    private static final ConcurrentHashMap<Target, Task> TASKS = new ConcurrentHashMap<>();
    private static HaloAccelerationData saved;
    private static int saveClock;

    private HaloAcceleration() {}

    static boolean use(EntityPlayerMP player, int x, int y, int z, int side, boolean cancel) {
        Halo.Session session = Halo.session(player);
        if (session == null || !session.settings.usable(TIME, player)
                || side < 0 || side >= 6 || !validTarget(player.field_70170_p, x, y, z)) return false;
        if (!player.func_82247_a(x, y, z, side, null) || !player.field_70170_p.func_72962_a(player, x, y, z)) return false;
        PlayerInteractEvent interaction;
        try (HaloHand ignored=HaloHand.empty(player)) {
            interaction = ForgeEventFactory.onPlayerInteract(player,
                PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK, x, y, z, side, player.field_70170_p);
        }
        if (interaction.isCanceled() || interaction.useBlock == cpw.mods.fml.common.eventhandler.Event.Result.DENY
                || interaction.useItem == cpw.mods.fml.common.eventhandler.Event.Result.DENY) return false;

        ensureLoaded();
        Target target = new Target(player.field_71093_bK, x, y, z);
        Task existing = TASKS.get(target);
        UUID owner = player.func_110124_au();
        if (existing != null && !existing.owner.equals(owner)) {
            player.func_145747_a(new ChatComponentText("§e全息环 §f这个目标由其他玩家加速。"));
            return false;
        }
        if (cancel) {
            if (existing == null) return false;
            remove(existing);
            persist();
            player.func_145747_a(new ChatComponentText("§e全息环 §f已取消该目标的时间加速。"));
            return true;
        }

        int rate = session.settings.get(RATE);
        if (rate <= 0 || java.util.Arrays.binarySearch(session.settings.rates, rate) < 0) {
            player.func_145747_a(new ChatComponentText("§e全息环 §f请先选择加速倍率。"));
            return false;
        }
        Task task = existing == null ? new Task(target, owner) : existing;
        task.rate = rate;
        task.probe = new ActivityProbe();
        task.mode = session.settings.get(DURATION);
        task.gtMode = session.settings.get(ENGINE) == 1;
        task.remaining = task.mode == 0 ? SHORT_DURATION : -1;
        task.syncTicks = SYNC_INTERVAL; // Publish after the first tick computes the throttle state.
        task.name = blockName(player.field_70170_p, x, y, z);
        TASKS.put(target, task);
        persist();
        player.func_145747_a(new ChatComponentText("§e全息环 §f已施加 ×" + rate + (task.gtMode ? " GT" : " 普通") + " 加速。"));
        return true;
    }

    static void requestManagement(EntityPlayerMP player, int operation, int dimension, int x, int y, int z) {
        ensureLoaded();
        UUID owner = player.func_110124_au();
        if (operation == 3) {
            boolean changed = false;
            for (Task task : TASKS.values()) {
                if (task.owner.equals(owner) && remove(task)) changed = true;
            }
            if (changed) persist();
            return;
        }
        if (operation != 2) return;
        Target target = new Target(dimension, x, y, z);
        Task task = TASKS.get(target);
        if (task != null && task.owner.equals(owner) && remove(task)) persist();
    }

    private static boolean remove(Task task) {
        if (!TASKS.remove(task.target, task)) return false;
        syncDisplay(task, 0);
        return true;
    }

    // As in TenkeiTech 1.1.7, nearby players see the block state, never the owner's panel or history.
    private static void syncDisplay(Task task, int remaining) {
        Target target = task.target;
        WorldServer world = DimensionManager.getWorld(target.dimension);
        if (world == null) return;
        for (Object viewer : world.field_73010_i) {
            if (!(viewer instanceof EntityPlayerMP)) continue;
            EntityPlayerMP player = (EntityPlayerMP) viewer;
            if (player.field_71135_a == null || !target.near(player)) continue;
            ByteBuf packet = Unpooled.buffer(26);
            packet.writeByte(Halo.ACCELERATION_DISPLAY).writeInt(target.dimension)
                .writeInt(target.x).writeInt(target.y).writeInt(target.z)
                .writeInt(task.rate).writeInt(remaining).writeBoolean(task.throttled);
            Halo.deliver(player, packet);
        }
    }

    static String history(UUID owner, int requestedPage) {
        ensureLoaded();
        List<Task> entries = new ArrayList<>();
        for (Task task : TASKS.values()) if (task.owner.equals(owner)) entries.add(task);
        entries.sort(Comparator.comparingInt((Task task) -> task.target.dimension)
            .thenComparingInt(task -> task.target.x).thenComparingInt(task -> task.target.y)
            .thenComparingInt(task -> task.target.z));
        int pages = Math.max(1, (entries.size() + HISTORY_PAGE_SIZE - 1) / HISTORY_PAGE_SIZE);
        int page = Math.max(0, Math.min(pages - 1, requestedPage));
        StringBuilder result = new StringBuilder().append(page).append(',').append(pages).append(',').append(entries.size());
        int start = page * HISTORY_PAGE_SIZE;
        int end = Math.min(entries.size(), start + HISTORY_PAGE_SIZE);
        for (int i = start; i < end; i++) {
            Task task = entries.get(i);
            String name = Base64.getEncoder().encodeToString(task.name.getBytes(StandardCharsets.UTF_8));
            result.append(';').append(task.target.dimension).append(',').append(task.target.x).append(',')
                .append(task.target.y).append(',').append(task.target.z).append(',').append(task.rate).append(',')
                .append(task.mode == 1 ? 1 : 0).append(',').append(task.mode).append(',').append(name).append(',')
                .append(task.gtMode ? 1 : 0);
        }
        return result.toString();
    }

    static void tick() {
        ensureLoaded();
        if (TASKS.isEmpty()) return;
        for (Map.Entry<Target, Task> entry : TASKS.entrySet()) {
            Target target = entry.getKey();
            Task task = entry.getValue();
            WorldServer world = DimensionManager.getWorld(target.dimension);
            if (world == null || !loaded(world, target)) continue;
            if (!validTarget(world, target.x, target.y, target.z)) {
                if (remove(task)) persist();
                continue;
            }
            accelerate(world, target, task);
            if (TASKS.get(target) != task) continue;
            if (task.remaining > 0 && --task.remaining == 0) {
                if (remove(task)) persist();
                continue;
            }
            if (++task.syncTicks >= SYNC_INTERVAL) {
                task.syncTicks = 0;
                syncDisplay(task, task.remaining);
            }
            if (task.remaining > 0 && ++saveClock >= 20) {
                saveClock = 0;
                persist();
            }
        }
    }

    public static boolean isUpdating(IMetaTileEntity machine) {
        TileEntity tile = UPDATING.get();
        return tile != null && tile == machine.getBaseMetaTileEntity();
    }

    public static boolean isCompleting(IMetaTileEntity machine) {
        TileEntity tile = COMPLETING.get();
        return tile != null && tile == machine.getBaseMetaTileEntity();
    }

    private static void gtTick(TileEntity tile, boolean completing) {
        UPDATING.set(tile);
        if (completing) COMPLETING.set(tile);
        try {
            tile.func_145845_h();
        } finally {
            COMPLETING.remove();
            UPDATING.remove();
        }
    }

    static void stop() {
        TASKS.clear();
        saved = null;
        saveClock = 0;
        UPDATING.remove();
        COMPLETING.remove();
    }

    private static void accelerate(WorldServer world, Target target, Task task) {
        TileEntity tile = world.func_147438_o(target.x, target.y, target.z);
        Block block = world.func_147439_a(target.x, target.y, target.z);
        int rate = task.rate;
        task.throttled = task.mode == 1 && task.probe.isIdle(tile);
        if (task.throttled) rate = Math.min(rate, 4);
        if (task.gtMode && tile instanceof IGregTechTileEntity
                && accelerateGt((IGregTechTileEntity) tile, tile, rate)) return;
        for (int i = 0; i < rate && TASKS.get(target) == task; i++) {
            if (!loaded(world, target) || world.func_147439_a(target.x, target.y, target.z) != block
                    || world.func_147438_o(target.x, target.y, target.z) != tile) return;
            if (tile != null) {
                if (!validTile(world, tile)) return;
                if (task.gtMode && tile instanceof IGregTechTileEntity) {
                    IGregTechTileEntity base = (IGregTechTileEntity) tile;
                    IMetaTileEntity meta = base.getMetaTileEntity();
                    if (meta instanceof Assembly && (((Assembly) meta).erul$isBlocked() || !base.isActive())) break;
                    gtTick(tile, false);
                } else tile.func_145845_h();
            } else if (block.func_149653_t()) {
                block.func_149674_a(world, target.x, target.y, target.z, world.field_73012_v);
            } else {
                if (remove(task)) persist();
                return;
            }
        }
    }

    private static boolean accelerateGt(IGregTechTileEntity base, TileEntity tile, int rate) {
        IMetaTileEntity meta = base.getMetaTileEntity();
        if (!base.isActive()) return true;
        if (meta instanceof Research) {
            ((Research) meta).erul$accelerateResearch(rate);
            return true;
        }
        if (meta instanceof Assembly) return false;
        if (!(meta instanceof MTEBasicMachine) && !(meta instanceof MTEMultiBlockBase)
                && !(meta instanceof MTEBrickedBlastFurnace)) return base.getMaxProgress() < 2;
        if (!base.isAllowedToWork() || !validTile(tile.func_145831_w(), tile)) return true;
        int remaining = rate;
        World world = tile.func_145831_w();
        Block block = world.func_147439_a(tile.field_145851_c, tile.field_145848_d, tile.field_145849_e);
        while (remaining > 0 && validTile(world, tile) && base.isActive() && base.isAllowedToWork()
                && base.getMetaTileEntity() == meta && world.func_72899_e(tile.field_145851_c, tile.field_145848_d, tile.field_145849_e)
                && world.func_147438_o(tile.field_145851_c, tile.field_145848_d, tile.field_145849_e) == tile
                && world.func_147439_a(tile.field_145851_c, tile.field_145848_d, tile.field_145849_e) == block) {
            int maximum = gtMaximum(meta);
            int progress = gtProgress(meta);
            if (maximum <= 0 || progress < 0 || progress >= maximum) return true;
            int toFinish = Math.max(1, maximum - progress);
            if (remaining < toFinish) {
                setGtProgress(meta, progress + remaining);
                return true;
            }
            setGtProgress(meta, maximum - 1);
            gtTick(tile, true);
            remaining -= toFinish;
            if (base.getMetaTileEntity() == meta && gtMaximum(meta) == maximum
                    && gtProgress(meta) >= Math.max(1, maximum - 1)) return true;
        }
        return true;
    }

    private static int gtProgress(IMetaTileEntity meta) {
        if (meta instanceof MTEBrickedBlastFurnace) return ((MTEBrickedBlastFurnace) meta).mProgresstime;
        if (meta instanceof MTEBasicMachine) return ((MTEBasicMachine) meta).mProgresstime;
        return ((MTEMultiBlockBase) meta).mProgresstime;
    }

    private static int gtMaximum(IMetaTileEntity meta) {
        if (meta instanceof MTEBrickedBlastFurnace) return ((MTEBrickedBlastFurnace) meta).mMaxProgresstime;
        if (meta instanceof MTEBasicMachine) return ((MTEBasicMachine) meta).mMaxProgresstime;
        return ((MTEMultiBlockBase) meta).mMaxProgresstime;
    }

    private static void setGtProgress(IMetaTileEntity meta, int value) {
        if (meta instanceof MTEBrickedBlastFurnace) ((MTEBrickedBlastFurnace) meta).mProgresstime = value;
        else if (meta instanceof MTEBasicMachine) ((MTEBasicMachine) meta).mProgresstime = value;
        else ((MTEMultiBlockBase) meta).mProgresstime = value;
    }

    private static boolean validTarget(World world, int x, int y, int z) {
        if (world == null || !world.func_72899_e(x, y, z) || world.func_147437_c(x, y, z)) return false;
        TileEntity tile = world.func_147438_o(x, y, z);
        return tile == null ? world.func_147439_a(x, y, z).func_149653_t() : validTile(world, tile);
    }

    private static boolean validTile(World world, TileEntity tile) {
        return tile != null && !tile.func_145837_r() && tile.func_145831_w() == world;
    }

    private static boolean loaded(World world, Target target) {
        return world.func_72863_F().func_73149_a(target.x >> 4, target.z >> 4);
    }

    private static String blockName(World world, int x, int y, int z) {
        Block block = world.func_147439_a(x, y, z);
        return block.func_149739_a();
    }

    private static void ensureLoaded() {
        if (saved != null) return;
        WorldServer overworld = DimensionManager.getWorld(0);
        if (overworld == null) return;
        WorldSavedData data = overworld.func_72943_a(HaloAccelerationData.class, DATA_NAME);
        if (data instanceof HaloAccelerationData) saved = (HaloAccelerationData) data;
        else {
            saved = new HaloAccelerationData(DATA_NAME);
            overworld.func_72823_a(DATA_NAME, saved);
        }
        for (Task task : saved.tasks) TASKS.put(task.target, task);
    }

    private static void persist() {
        if (saved == null) {
            ensureLoaded();
            if (saved == null) return;
        }
        saved.tasks.clear();
        saved.tasks.addAll(TASKS.values());
        saved.func_76185_a();
    }

    static final class Target {
        final int dimension, x, y, z;
        Target(int dimension, int x, int y, int z) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
        }
        boolean near(net.minecraft.entity.Entity viewer) {
            return viewer.field_71093_bK == dimension
                && viewer.func_70092_e(x + .5, y + .5, z + .5) <= DISPLAY_RANGE * DISPLAY_RANGE;
        }
        @Override public boolean equals(Object value) {
            if (!(value instanceof Target)) return false;
            Target other = (Target) value;
            return dimension == other.dimension && x == other.x && y == other.y && z == other.z;
        }
        @Override public int hashCode() { return (((dimension * 31) + x) * 31 + y) * 31 + z; }
    }

    private static final class ActivityProbe {

        private java.lang.ref.WeakReference<TileEntity> target = new java.lang.ref.WeakReference<>(null);
        private long fingerprint;
        private boolean sampled, observedWorking, known;
        private int idleTicks, sampleTicks;
        private int retryTicks;

        boolean isIdle(TileEntity tile) {
            if (tile != target.get()) {
                target = new java.lang.ref.WeakReference<>(tile);
                sampled = false;
                observedWorking = false;
                known = false;
                idleTicks = 0;
                sampleTicks = 0;
                retryTicks = 0;
            }
            if (retryTicks > 0) {
                retryTicks--;
                return false;
            }
            try {
                return sample(tile);
            } catch (Exception ignored) {
                retryTicks = 200;
                return false;
            }
        }

        private boolean sample(TileEntity tile) {
            if (tile instanceof IGregTechTileEntity) {
                known = true;
                if (((IGregTechTileEntity) tile).isActive()) {
                    observedWorking = true;
                    idleTicks = 0;
                } else idleTicks++;
            } else if (tile instanceof IInventory || tile instanceof IFluidHandler) {
                idleTicks++;
                if (++sampleTicks >= 5) {
                    sampleTicks = 0;
                    known = false;
                    long current = 1;
                    if (tile instanceof IInventory) {
                        IInventory inventory = (IInventory) tile;
                        if (inventory.func_70302_i_() > 64) return false;
                        for (int slot = 0; slot < inventory.func_70302_i_(); slot++) {
                            ItemStack stack = inventory.func_70301_a(slot);
                            current = current * 31 + (stack == null ? 0 : itemStackHash(stack));
                        }
                    }
                    if (tile instanceof IFluidHandler) {
                        IFluidHandler fluid = (IFluidHandler) tile;
                        FluidTankInfo[] tanks = fluid.getTankInfo(ForgeDirection.UNKNOWN);
                        if (tanks == null || tanks.length > 16) return false;
                        for (FluidTankInfo tank : tanks)
                            current = current * 31 + (tank == null || tank.fluid == null ? 0
                                : tank.fluid.getFluidID() * 31L + tank.fluid.amount
                                    + (tank.fluid.tag == null ? 0 : tank.fluid.tag.hashCode()));
                    }
                    if (!sampled || current != fingerprint) {
                        if (sampled) observedWorking = true;
                        fingerprint = current;
                        sampled = true;
                        idleTicks = 0;
                    }
                    known = true;
                }
            } else return false;
            return known && observedWorking && idleTicks > 200;
        }

        private static long itemStackHash(ItemStack stack) {
            return ((long) net.minecraft.item.Item.func_150891_b(stack.func_77973_b()) * 31 + stack.func_77960_j()) * 31
                + stack.field_77994_a
                + (stack.func_77978_p() == null ? 0
                    : stack.func_77978_p()
                        .hashCode());
        }
    }

    private static final class Task {
        ActivityProbe probe = new ActivityProbe();
        final Target target;
        final UUID owner;
        int rate, mode, remaining, syncTicks;
        boolean gtMode, throttled;
        String name = "";
        Task(Target target, UUID owner) { this.target = target; this.owner = owner; }
    }

    // MapStorage restores permanent targets through the public (String) constructor.
    public static final class HaloAccelerationData extends WorldSavedData {
        final List<Task> tasks = new ArrayList<>();

        public HaloAccelerationData(String name) { super(name); }

        @Override public void func_76184_a(NBTTagCompound root) {
            tasks.clear();
            NBTTagList list = root.func_150295_c("Tasks", 10);
            for (int i = 0; i < list.func_74745_c(); i++) {
                NBTTagCompound tag = list.func_150305_b(i);
                Target target = new Target(tag.func_74762_e("Dimension"), tag.func_74762_e("X"),
                    tag.func_74762_e("Y"), tag.func_74762_e("Z"));
                UUID owner = new UUID(tag.func_74763_f("OwnerMost"), tag.func_74763_f("OwnerLeast"));
                Task task = new Task(target, owner);
                task.rate = tag.func_74762_e("Rate");
                task.mode = tag.func_74762_e("Mode");
                task.remaining = tag.func_74762_e("Remaining");
                task.gtMode = tag.func_74767_n("GtMode");
                task.name = tag.func_74779_i("Name");
                if (task.rate <= 0 || task.mode < 0 || task.mode > 2) continue;
                if (task.mode == 0 && task.remaining <= 0) continue;
                if (task.mode != 0) task.remaining = -1;
                task.syncTicks = SYNC_INTERVAL;
                tasks.add(task);
            }
        }

        @Override public void func_76187_b(NBTTagCompound root) {
            NBTTagList list = new NBTTagList();
            for (Task task : tasks) {
                NBTTagCompound tag = new NBTTagCompound();
                tag.func_74768_a("Dimension", task.target.dimension);
                tag.func_74768_a("X", task.target.x);
                tag.func_74768_a("Y", task.target.y);
                tag.func_74768_a("Z", task.target.z);
                tag.func_74772_a("OwnerMost", task.owner.getMostSignificantBits());
                tag.func_74772_a("OwnerLeast", task.owner.getLeastSignificantBits());
                tag.func_74768_a("Rate", task.rate);
                tag.func_74768_a("Mode", task.mode);
                tag.func_74768_a("Remaining", task.remaining);
                tag.func_74757_a("GtMode", task.gtMode);
                tag.func_74778_a("Name", task.name);
                list.func_74742_a(tag);
            }
            root.func_74782_a("Tasks", list);
        }
    }
}
