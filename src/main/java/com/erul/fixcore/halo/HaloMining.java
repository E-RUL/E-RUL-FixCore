package com.erul.fixcore.halo;

import static com.erul.fixcore.halo.Ability.BEDROCK;
import static com.erul.fixcore.halo.Ability.CHAIN;
import static com.erul.fixcore.halo.Ability.GUARD;
import static com.erul.fixcore.halo.Ability.MINING;
import static com.erul.fixcore.halo.Settings.Value.DIG_LEVEL;
import static com.erul.fixcore.halo.Settings.Value.DIG_SPEED;
import static com.erul.fixcore.halo.Ability.SMALL;
import static com.erul.fixcore.halo.Settings.Value.LIMIT;
import static com.erul.fixcore.halo.Settings.Value.RADIUS;

import cpw.mods.fml.common.eventhandler.EventPriority;
import com.erul.fixcore.early.HaloBlockDrops;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import gregtech.common.blocks.GTBlockOre;

/** Independent block chaining and forced bedrock removal for the control ring. */
public final class HaloMining {
    private static final int BLOCKS_PER_TICK = 8;
    private static final int SEARCH_BUDGET = 4096;
    private static final ConcurrentHashMap<UUID, Task> TASKS = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> BUILDING_REMOVAL = new ThreadLocal<>();

    public static boolean overrides(EntityPlayer player) {
        Halo.Session session = Halo.session(player);
        return session != null && session.settings.on(MINING) && !player.field_71075_bZ.field_75098_d
            && !session.single && !Boolean.TRUE.equals(BUILDING_REMOVAL.get());
    }

    public static boolean meetsLevel(EntityPlayer player, Block block, int metadata) {
        return ((HaloBlockDrops) block).erul$harvestLevel(metadata) <= Halo.session(player).settings.get(DIG_LEVEL);
    }

    public static float strength(EntityPlayer player, Block block, World world, int x, int y, int z) {
        if (Halo.session(player).settings.usable(GUARD,player)) return 0;
        if (!meetsLevel(player, block, world.func_72805_g(x,y,z))) return 0;
        float hardness = block.func_149712_f(world,x,y,z);
        if (hardness < 0) return 0;
        return hardness == 0 ? 1 : Halo.session(player).settings.get(DIG_SPEED) / hardness / 30f;
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public void onLeftClick(PlayerInteractEvent event) {
        if (event.action != PlayerInteractEvent.Action.LEFT_CLICK_BLOCK || !overrides(event.entityPlayer)) return;
        Block block = event.world.func_147439_a(event.x, event.y, event.z);
        int metadata = event.world.func_72805_g(event.x, event.y, event.z);
        if (!meetsLevel(event.entityPlayer, block, metadata)) event.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void onBreak(BlockEvent.BreakEvent event) {
        if (event.world.field_72995_K || !(event.getPlayer() instanceof EntityPlayerMP) || event.isCanceled()
                || Boolean.TRUE.equals(BUILDING_REMOVAL.get())) return;
        EntityPlayerMP player = (EntityPlayerMP) event.getPlayer();
        Halo.Session session = Halo.session(player);
        if (session == null || !session.settings.usable(CHAIN,player) || session.settings.usable(GUARD,player)
                || session.single || session.chaining || HaloHand.hidden(player)) return;
        Block target = event.block;
        int metadata = event.blockMetadata;
        if (target == Blocks.field_150350_a || target.func_149716_u() || target == Blocks.field_150357_h) return;
        if (overrides(player) && !meetsLevel(player, target, metadata)) return;
        World world = event.world;
        boolean gtOreTarget = target instanceof GTBlockOre;
        boolean targetSmall = gtOreTarget && ((GTBlockOre) target).isSmallOre(metadata);
        boolean includeSmall = session.settings.on(SMALL);
        HaloChainSearch search = new HaloChainSearch(event.x, event.y, event.z, session.settings.get(LIMIT) - 1,
            session.settings.get(RADIUS), (x, y, z) -> world.func_72899_e(x, y, z)
                && matchesTarget(world, x, y, z, target, metadata, gtOreTarget, targetSmall, includeSmall)
                && world.func_147439_a(x, y, z).func_149712_f(world, x, y, z) >= 0);
        TASKS.put(player.func_110124_au(), new Task(player, session, event, search));
    }

    static void tick() {
        Iterator<java.util.Map.Entry<UUID, Task>> entries = TASKS.entrySet().iterator();
        while (entries.hasNext()) {
            java.util.Map.Entry<UUID, Task> entry = entries.next();
            Task task = entry.getValue();
            if (!task.current()) {
                TASKS.remove(entry.getKey(), task);
                continue;
            }
            World world = task.world;
            if (!world.func_72899_e(task.originX, task.originY, task.originZ)
                    || world.func_147439_a(task.originX, task.originY, task.originZ) == task.target) {
                // A later handler may have canceled the original break.
                TASKS.remove(entry.getKey(), task);
                continue;
            }
            task.search.advance(SEARCH_BUDGET - task.positions.size(),
                (x, y, z) -> task.positions.addLast(new int[] { x, y, z }));
            int broken = 0;
            while (broken < BLOCKS_PER_TICK && !task.positions.isEmpty() && task.current()) {
                int[] position = task.positions.removeFirst();
                int x = position[0], y = position[1], z = position[2];
                if (!task.search.matches(x,y,z) || !world.func_72962_a(task.player,x,y,z)
                        || !task.player.func_82247_a(x,y,z,1,null)) continue;
                if (overrides(task.player) && !meetsLevel(task.player, world.func_147439_a(x,y,z),
                        world.func_72805_g(x,y,z))) continue;
                task.session.chaining = true;
                boolean removed;
                try (HaloHand ignored=HaloHand.empty(task.player)) {
                    removed = task.player.field_71134_c.func_73084_b(x, y, z);
                } finally {
                    task.session.chaining = false;
                }
                if (removed) broken++;
            }
            if ((task.positions.isEmpty() && task.search.isFinished()) || !task.current()) TASKS.remove(entry.getKey(), task);
        }
    }

    static boolean breakBedrock(EntityPlayerMP player, int x, int y, int z) {
        Halo.Session session = Halo.session(player);
        World world = player.field_70170_p;
        if (session == null || !session.settings.usable(BEDROCK,player) || session.settings.on(GUARD)
                || !world.func_72899_e(x, y, z)
                || world.func_147439_a(x, y, z) != Blocks.field_150357_h
                || !world.func_72962_a(player, x, y, z) || !player.func_82247_a(x, y, z, 1, null)) return false;
        BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(x, y, z, world, Blocks.field_150357_h,
            world.func_72805_g(x, y, z), player);
        if (net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) return false;
        if (!world.func_147468_f(x, y, z) || world.func_147439_a(x, y, z) == Blocks.field_150357_h) return false;
        if (!player.field_71075_bZ.field_75098_d) {
            Item item = Item.func_150898_a(Blocks.field_150357_h);
            if (item != null) {
                ItemStack drop = new ItemStack(item, 1, 0);
                if (!player.field_71071_by.func_70441_a(drop)) player.func_71019_a(drop, false);
            }
            player.func_71020_j(0.005f);
        }
        return true;
    }

    static void clear() { TASKS.clear(); }

    static BuildingRemovalScope beginBuildingRemoval() { return new BuildingRemovalScope(); }

    static final class BuildingRemovalScope implements AutoCloseable {
        private final Boolean previous = BUILDING_REMOVAL.get();
        private boolean closed;

        private BuildingRemovalScope() { BUILDING_REMOVAL.set(true); }

        @Override public void close() {
            if (closed) return;
            closed = true;
            if (previous == null) BUILDING_REMOVAL.remove();
            else BUILDING_REMOVAL.set(previous);
        }
    }

    private static boolean matchesTarget(World world, int x, int y, int z, Block target, int metadata,
                                         boolean gtOreTarget, boolean targetSmall, boolean includeSmall) {
        if (gtOreTarget) {
            Block block = world.func_147439_a(x, y, z);
            if (!(block instanceof GTBlockOre)) return false;
            return includeSmall || ((GTBlockOre) block).isSmallOre(world.func_72805_g(x, y, z)) == targetSmall;
        }
        return world.func_147439_a(x, y, z) == target && world.func_72805_g(x, y, z) == metadata;
    }

    private static final class Task {
        final EntityPlayerMP player;
        final Halo.Session session;
        final World world;
        final int originX, originY, originZ;
        final Block target;
        final HaloChainSearch search;
        final ArrayDeque<int[]> positions = new ArrayDeque<>();

        Task(EntityPlayerMP player, Halo.Session session, BlockEvent.BreakEvent event, HaloChainSearch search) {
            this.player = player;
            this.session = session;
            this.world = event.world;
            this.originX = event.x;
            this.originY = event.y;
            this.originZ = event.z;
            this.target = event.block;
            this.search = search;
        }

        boolean current() {
            return Halo.session(player) == session && !player.field_70128_L && player.field_70170_p == world
                && session.settings.usable(CHAIN,player) && !session.settings.usable(GUARD,player)
                && world.field_73010_i.contains(player);
        }
    }
}
