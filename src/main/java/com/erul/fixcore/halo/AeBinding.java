package com.erul.fixcore.halo;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.config.SecurityPermissions;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.security.PlayerSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEItemStack;
import java.util.Iterator;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.ForgeDirection;

/** Shared player binding for AE building supply and block-drop storage. */
final class AeBinding {
    private AeBinding() {}

    static boolean isNetworkBinding(NBTTagCompound binding) {
        return binding != null && binding.func_150297_b("GridMost", 4)
            && binding.func_150297_b("GridLeast", 4);
    }

    static NBTTagCompound bind(EntityPlayerMP player, int x, int y, int z, int side, Halo.Session session) {
        World world = player.field_70170_p;
        // Halo.Request already matched this exact block and face against the server eye ray.
        if (!world.func_72899_e(x, y, z)) return null;
        TileEntity tile = world.func_147438_o(x, y, z);
        if (!(tile instanceof IGridHost) || tile.func_145837_r()) return null;
        ForgeDirection face = side >= 0 && side < 6 ? ForgeDirection.getOrientation(side) : ForgeDirection.UNKNOWN;
        IGridNode node = face == ForgeDirection.UNKNOWN ? null : ((IGridHost) tile).getGridNode(face);
        if (node == null) {
            face = ForgeDirection.UNKNOWN;
            node = ((IGridHost) tile).getGridNode(face);
        }
        IGrid grid = activeGrid(node);
        if (grid == null || !canUse(player, grid)) return null;

        NBTTagCompound binding = new NBTTagCompound();
        binding.func_74768_a("Dimension", world.field_73011_w.field_76574_g);
        binding.func_74768_a("X", x);
        binding.func_74768_a("Y", y);
        binding.func_74768_a("Z", z);
        binding.func_74768_a("Side", face.ordinal());
        UUID id = grid.getId();
        binding.func_74772_a("GridMost", id.getMostSignificantBits());
        binding.func_74772_a("GridLeast", id.getLeastSignificantBits());
        session.aeGrid = grid;
        return binding;
    }

    static IGrid grid(EntityPlayerMP player, Halo.Session session, NBTTagCompound binding) {
        if (player == null || binding == null || binding.func_82582_d()) return null;
        if (!isNetworkBinding(binding)) {
            WorldServer legacyWorld = DimensionManager.getWorld(binding.func_74762_e("dimension"));
            int x = binding.func_74762_e("x"), y = binding.func_74762_e("y"), z = binding.func_74762_e("z");
            if (legacyWorld == null || !legacyWorld.func_72899_e(x,y,z)) return null;
            TileEntity legacyTile = legacyWorld.func_147438_o(x,y,z);
            if (!(legacyTile instanceof IGridHost)) return null;
            return session.aeGrid = activeGrid(node((IGridHost) legacyTile,ForgeDirection.UNKNOWN));
        }
        UUID expected = new UUID(binding.func_74763_f("GridMost"), binding.func_74763_f("GridLeast"));
        IGrid cached = session.aeGrid;
        if (cached != null && expected.equals(cached.getId()) && !cached.isEmpty()) return cached;

        WorldServer boundWorld = DimensionManager.getWorld(binding.func_74762_e("Dimension"));
        if (boundWorld != null) {
            IGrid found = gridAt(boundWorld, binding, expected);
            if (found != null) return session.aeGrid = found;
        }

        // The bound block can be in another dimension or its chunk can unload while a
        // quantum-linked network remains active. Resolve the saved network ID from any
        // loaded node instead of requiring the player and binding to share a dimension.
        for (WorldServer world : DimensionManager.getWorlds()) {
            for (Object value : world.field_147482_g) {
                if (!(value instanceof IGridHost)) continue;
                IGrid found = gridForHost((IGridHost) value, expected);
                if (found != null) return session.aeGrid = found;
            }
        }
        session.aeGrid = null;
        return null;
    }

    private static IGrid gridAt(World world, NBTTagCompound binding, UUID expected) {
        int x = binding.func_74762_e("X"), y = binding.func_74762_e("Y"), z = binding.func_74762_e("Z");
        if (!world.func_72899_e(x, y, z)) return null;
        TileEntity tile = world.func_147438_o(x, y, z);
        if (!(tile instanceof IGridHost) || tile.func_145837_r()) return null;
        int side = binding.func_74762_e("Side");
        ForgeDirection face = side >= 0 && side < ForgeDirection.values().length
            ? ForgeDirection.getOrientation(side) : ForgeDirection.UNKNOWN;
        IGridNode node = node((IGridHost) tile, face);
        IGrid grid = activeGrid(node);
        return grid != null && expected.equals(grid.getId()) ? grid : gridForHost((IGridHost) tile, expected);
    }

    private static IGrid gridForHost(IGridHost host, UUID expected) {
        IGridNode node = node(host, ForgeDirection.UNKNOWN);
        IGrid grid = activeGrid(node);
        if (grid != null && expected.equals(grid.getId())) return grid;
        for (ForgeDirection face : ForgeDirection.VALID_DIRECTIONS) {
            node = host.getGridNode(face);
            grid = activeGrid(node);
            if (grid != null && expected.equals(grid.getId())) return grid;
        }
        return null;
    }

    private static IGridNode node(IGridHost host, ForgeDirection face) {
        IGridNode node = host.getGridNode(face);
        return node != null ? node : host.getGridNode(ForgeDirection.UNKNOWN);
    }

    private static IGrid activeGrid(IGridNode node) {
        if (node == null || !node.isActive()) return null;
        IGrid grid = node.getGrid();
        return grid == null || grid.isEmpty() ? null : grid;
    }

    private static boolean canUse(EntityPlayerMP player, IGrid grid) {
        ISecurityGrid security = grid.getCache(ISecurityGrid.class);
        return security == null || !security.isAvailable()
            || security.hasPermission(player, SecurityPermissions.EXTRACT)
            || security.hasPermission(player, SecurityPermissions.INJECT);
    }

    private static boolean allowed(EntityPlayerMP player, IGrid grid, SecurityPermissions permission) {
        ISecurityGrid security = grid.getCache(ISecurityGrid.class);
        return security == null || !security.isAvailable() || security.hasPermission(player, permission);
    }

    private static IMEMonitor<IAEItemStack> inventory(IGrid grid) {
        IStorageGrid storage = grid.getCache(IStorageGrid.class);
        return storage == null ? null : storage.getItemInventory();
    }

    static ItemStack insert(EntityPlayerMP player, Halo.Session session, ItemStack stack) {
        return insert(player, session, session.aeBinding, stack);
    }

    static ItemStack insert(EntityPlayerMP player, Halo.Session session, NBTTagCompound binding, ItemStack stack) {
        if (stack == null || stack.field_77994_a <= 0) return stack;
        IGrid grid = grid(player, session, binding);
        if (grid == null || !allowed(player, grid, SecurityPermissions.INJECT)) return stack;
        IMEMonitor<IAEItemStack> monitor = inventory(grid);
        if (monitor == null) return stack;
        IAEItemStack request = AEApi.instance().storage().createItemStack(stack.func_77946_l());
        if (request == null) return stack;
        request.setStackSize(stack.field_77994_a);
        IAEItemStack remaining = monitor.injectItems(request, Actionable.MODULATE, new PlayerSource(player, null));
        if (remaining == null) return null;
        ItemStack result = remaining.getItemStack();
        if (result == null) return stack;
        result.field_77994_a = (int) Math.min(Integer.MAX_VALUE, remaining.getStackSize());
        return result;
    }

    static int available(EntityPlayerMP player, Halo.Session session, ItemStack material, int limit) {
        if (material == null || limit <= 0) return 0;
        IGrid grid = grid(player, session, session.aeBinding);
        if (grid == null || !allowed(player, grid, SecurityPermissions.EXTRACT)) return 0;
        IMEMonitor<IAEItemStack> monitor = inventory(grid);
        if (monitor == null) return 0;
        IAEItemStack request = AEApi.instance().storage().createItemStack(material.func_77946_l());
        if (request == null) return 0;
        request.setStackSize(limit);
        IAEItemStack result = monitor.extractItems(request, Actionable.SIMULATE, new PlayerSource(player, null));
        return result == null ? 0 : (int) Math.min(limit, result.getStackSize());
    }

    static ItemStack extractOne(EntityPlayerMP player, Halo.Session session, ItemStack material) {
        if (available(player, session, material, 1) < 1) return null;
        IGrid grid = grid(player, session, session.aeBinding);
        if (grid == null || !allowed(player, grid, SecurityPermissions.EXTRACT)) return null;
        IMEMonitor<IAEItemStack> monitor = inventory(grid);
        if (monitor == null) return null;
        IAEItemStack request = AEApi.instance().storage().createItemStack(material.func_77946_l());
        if (request == null) return null;
        request.setStackSize(1);
        IAEItemStack result = monitor.extractItems(request, Actionable.MODULATE, new PlayerSource(player, null));
        if (result == null) return null;
        ItemStack stack = result.getItemStack();
        if (stack != null) stack.field_77994_a = 1;
        return stack;
    }

    static void refund(EntityPlayerMP player, Halo.Session session, Iterable<ItemStack> items) {
        for (ItemStack item : items) {
            if (item == null || item.field_77994_a <= 0) continue;
            ItemStack remaining = insert(player, session, item.func_77946_l());
            if (remaining == null || remaining.field_77994_a <= 0) continue;
            if (!player.field_71071_by.func_70441_a(remaining)) player.func_71019_a(remaining, false);
        }
    }

    static void collectDrops(EntityPlayerMP player, Halo.Session session, java.util.List<ItemStack> drops) {
        boolean collect = session.settings.on(Ability.COLLECT) || session.settings.on(Ability.STORE);
        if (!collect || drops.isEmpty()) return;
        Iterator<ItemStack> iterator = drops.iterator();
        while (iterator.hasNext()) {
            ItemStack original = iterator.next();
            if (original == null || original.field_77994_a <= 0) {
                iterator.remove();
                continue;
            }
            ItemStack remaining = session.settings.on(Ability.STORE)
                ? insert(player, session, original.func_77946_l()) : original.func_77946_l();
            if (remaining == null || remaining.field_77994_a <= 0) {
                iterator.remove();
                continue;
            }
            player.field_71071_by.func_70441_a(remaining);
            if (remaining.field_77994_a <= 0) iterator.remove();
            else original.field_77994_a = remaining.field_77994_a;
        }
    }

    static boolean isNetworkSource(NBTTagCompound binding) {
        return isNetworkBinding(binding);
    }

}
