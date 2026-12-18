package com.erul.fixcore.editor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Stores workbench edits separately from machine recipes and preserves the native recipe order. */
final class CraftingOverrides {
    private static final Logger LOG = LogManager.getLogger("erulfixcore");
    private static final int LIMIT = 16 * 1024 * 1024;
    private final Path file;
    private List<IRecipe> original = Collections.emptyList();
    private List<Row> originalRows;
    private Map<List<?>, String> ores = Collections.emptyMap();
    private Map<String, Entry> saved = Collections.emptyMap();
    private Map<String, Entry> active = Collections.emptyMap();
    private Map<IRecipe, IRecipe> liveReplacements = new IdentityHashMap<>();
    private List<IRecipe> liveAdditions = Collections.emptyList();
    private volatile List<IRecipe> preview;
    private String error;
    private int skipped;

    CraftingOverrides(Path config) {
        file = config.resolve("erul-crafting-overrides.dat");
    }

    @SuppressWarnings("unchecked")
    private static List<IRecipe> registry() {
        return CraftingManager.func_77594_a().func_77592_b();
    }

    synchronized String load() {
        if (preview != null) unload();
        original = new ArrayList<>(registry());
        ores = CraftingDraft.oreNames();
        saved = Collections.emptyMap();
        active = Collections.emptyMap();
        preview = original;
        error = null;
        skipped = 0;
        try {
            Map<String, Entry> entries = read();
            prepare(entries);
            saved = entries;
            apply();
            return "工作台配方已加载";
        } catch (IOException | RuntimeException failure) {
            error = "工作台配方加载失败：" + failure.getMessage();
            LOG.error("Could not load crafting recipe overrides", failure);
            return error;
        }
    }

    synchronized void unload() {
        List<IRecipe> current = registry();
        // Restore individual entries so recipes installed by another mod during the session survive.
        for (int i = 0; i < current.size(); i++) {
            IRecipe before = liveReplacements.get(current.get(i));
            if (before != null) current.set(i, before);
        }
        for (IRecipe added : liveAdditions) current.removeIf(recipe -> recipe == added);
        liveReplacements.clear();
        liveAdditions = Collections.emptyList();
        original = Collections.emptyList();
        originalRows = null;
        ores = Collections.emptyMap();
        saved = active = Collections.emptyMap();
        preview = null;
    }

    List<IRecipe> preview(List<IRecipe> fallback) {
        List<IRecipe> value = preview;
        return value == null ? fallback : new ArrayList<>(value);
    }

    synchronized String reload(boolean apply) {
        if (error != null) return error;
        int changed = 0;
        for (Map.Entry<String, Entry> row : saved.entrySet()) {
            Entry before = active.get(row.getKey());
            if (before == null || !Objects.equals(row.getValue().draft, before.draft)) changed++;
        }
        for (String id : active.keySet()) if (!saved.containsKey(id)) changed++;
        if (changed == 0) return "工作台配方没有待重载改动";
        if (!apply) return "工作台配方有 " + changed + " 条待应用";
        try {
            apply();
            return "工作台配方已应用 " + changed + " 条改动";
        } catch (RuntimeException failure) {
            return "工作台配方应用失败：" + failure.getMessage();
        }
    }

    String notice() { return error == null ? "" : error; }

    synchronized int skipped() { return skipped; }

    synchronized List<Row> rows() {
        refreshOriginals();
        if (originalRows == null) {
            originalRows = new ArrayList<>();
            for (IRecipe recipe : original) {
                CraftingDraft draft = CraftingDraft.read(recipe, ores);
                if (draft != null) originalRows.add(new Row(recipe, null, draft));
            }
        }
        List<Row> rows = new ArrayList<>(originalRows);
        for (Entry entry : saved.values()) {
            if (entry.base == null && entry.draft != null) {
                rows.add(new Row(null, entry.id, CraftingDraft.fromTag(entry.draft)));
            }
        }
        return rows;
    }

    synchronized CraftingDraft draft(Row row) {
        Entry entry = entry(row);
        return CraftingDraft.fromTag(entry == null || entry.draft == null ? row.base.toTag() : entry.draft);
    }

    // Search only reads the grid. Copying every unedited recipe through NBT stalls the client.
    synchronized CraftingDraft forSearch(Row row) {
        Entry entry = entry(row);
        return entry == null || entry.draft == null ? row.base : CraftingDraft.fromTag(entry.draft);
    }

    synchronized boolean edited(Row row) { return entry(row) != null; }

    synchronized boolean removed(Row row) {
        Entry entry = entry(row);
        return entry != null && entry.draft == null;
    }

    private Entry entry(Row row) {
        if (row == null) return null;
        return saved.get(row.id == null ? row.key().toString() : row.id);
    }

    synchronized Row save(Row row, CraftingDraft draft, boolean restore) throws IOException {
        if (error != null || preview == null) throw new IOException(error == null ? "世界已关闭" : error);
        refreshOriginals();
        Map<String, Entry> next = new LinkedHashMap<>(saved);
        NBTTagCompound base = row == null || row.original == null ? null : row.key();
        String id = base != null ? base.toString() : row != null ? row.id : UUID.randomUUID().toString();
        NBTTagCompound value = draft == null ? null : draft.toTag();
        if (base != null) find(base);
        if (restore || base == null && value == null
            || base != null && base.func_74775_l("recipe").equals(value)) next.remove(id);
        else next.put(id, new Entry(id, base, value));
        RecipeList plan = prepare(next);
        write(next);
        saved = next;
        preview = plan.preview;
        if (base != null || value == null) return row;
        return new Row(null, id, CraftingDraft.fromTag(value));
    }

    synchronized String conflict(Row selected, CraftingDraft draft, World world) {
        IRecipe candidate = draft.build(selected == null ? null : selected.original);
        InventoryCrafting inventory = new InventoryCrafting(new Container() {
            @Override public boolean func_75145_c(EntityPlayer player) { return true; }
        }, 3, 3);
        for (int i = 0; i < draft.grid.length; i++) {
            ItemStack stack = CraftingDraft.sample(draft.grid[i]);
            if (stack != null) inventory.func_70299_a(i, stack.func_77946_l());
        }
        int matches = 0;
        String first = "";
        Entry own = entry(selected);
        for (IRecipe recipe : preview == null ? registry() : preview) {
            if (selected != null && recipe == selected.original || own != null && recipe == own.recipe) continue;
            try {
                if (!recipe.func_77569_a(inventory, world)) continue;
                ItemStack output = recipe.func_77572_b(inventory);
                if (matches++ == 0 && output != null) first = " · " + output.func_82833_r();
            } catch (RuntimeException ignored) {
                // Some special recipes require a player or their own container.
            }
        }
        if (!candidate.func_77569_a(inventory, world)) return "这组样品无法验证配方匹配";
        return matches == 0 ? "当前样品未发现冲突" : "当前样品还匹配 " + matches + " 条配方" + first;
    }

    private RecipeList prepare(Map<String, Entry> entries) {
        Map<IRecipe, Entry> replacements = new IdentityHashMap<>();
        RecipeList plan = new RecipeList();
        for (Entry entry : entries.values()) {
            IRecipe base;
            try {
                base = entry.base == null ? null : find(entry.base);
            } catch (IllegalArgumentException stale) {
                plan.skipped++;
                LOG.warn("Skipped E-RUL crafting override {}: {}", entry.id, stale.getMessage());
                continue;
            }
            if (entry.recipe == null && entry.draft != null) {
                entry.recipe = CraftingDraft.fromTag(entry.draft).build(base);
            }
            if (base == null) plan.additions.add(entry.recipe);
            else replacements.put(base, entry);
        }
        for (IRecipe recipe : original) {
            Entry entry = replacements.get(recipe);
            if (entry == null) {
                plan.preview.add(recipe);
                plan.live.add(recipe);
            } else {
                IRecipe replacement = entry.recipe == null ? new DisabledRecipe() : entry.recipe;
                if (entry.recipe != null) plan.preview.add(replacement);
                plan.live.add(replacement);
                plan.replaced.put(replacement, recipe);
            }
        }
        plan.preview.addAll(plan.additions);
        plan.live.addAll(plan.additions);
        return plan;
    }

    private IRecipe find(NBTTagCompound key) {
        IRecipe match = null;
        NBTTagCompound savedRecipe = key.func_74775_l("recipe");
        for (IRecipe recipe : original) {
            if (!recipe.getClass().getName().equals(key.func_74779_i("type"))) continue;
            ItemStack output = recipe.func_77571_b();
            if (output == null || RecipeDraft.registeredName(output) == null
                || !RecipeDraft.writeItems(Collections.singletonList(output))
                    .equals(savedRecipe.func_150295_c("output", 10))) continue;
            CraftingDraft draft = CraftingDraft.read(recipe, ores);
            if (draft == null || !draft.toTag().equals(savedRecipe)) continue;
            if (match != null) throw new IllegalArgumentException("找到多条相同的原配方");
            match = recipe;
        }
        if (match == null) throw new IllegalArgumentException("找不到已保存覆盖的原配方");
        return match;
    }

    private void apply() {
        refreshOriginals();
        RecipeList plan = prepare(saved);
        List<IRecipe> current = registry();
        List<IRecipe> next = plan.live;
        for (int i = 0; i < Math.min(current.size(), next.size()); i++) current.set(i, next.get(i));
        while (current.size() > next.size()) current.remove(current.size() - 1);
        if (current.size() < next.size()) current.addAll(next.subList(current.size(), next.size()));
        liveReplacements = plan.replaced;
        liveAdditions = plan.additions;
        skipped = plan.skipped;
        active = saved;
        preview = plan.preview;
    }

    private void refreshOriginals() {
        if (preview == null) return;
        Map<IRecipe, Boolean> additions = new IdentityHashMap<>();
        for (IRecipe recipe : liveAdditions) additions.put(recipe, Boolean.TRUE);
        List<IRecipe> current = new ArrayList<>();
        for (IRecipe recipe : new ArrayList<>(registry())) {
            if (!additions.containsKey(recipe)) current.add(liveReplacements.getOrDefault(recipe, recipe));
        }
        if (!original.equals(current)) {
            original = current;
            originalRows = null;
            preview = prepare(saved).preview;
        }
    }

    private Map<String, Entry> read() throws IOException {
        Map<String, Entry> result = new LinkedHashMap<>();
        if (Files.notExists(file)) return result;
        if (Files.size(file) > LIMIT) throw new IOException("合成配方文件过大");
        NBTTagCompound root = CompressedStreamTools.func_152457_a(Files.readAllBytes(file), new NBTSizeTracker(LIMIT));
        if (root.func_74762_e("version") != 1 || !root.func_150297_b("entries", 9)) {
            throw new IOException("未知的合成配方文件格式");
        }
        NBTTagList entries = root.func_150295_c("entries", 10);
        for (int i = 0; i < entries.func_74745_c(); i++) {
            NBTTagCompound row = entries.func_150305_b(i);
            NBTTagCompound base = row.func_150297_b("base", 10) ? row.func_74775_l("base") : null;
            NBTTagCompound draft = row.func_150297_b("draft", 10) ? row.func_74775_l("draft") : null;
            String id = base == null ? UUID.fromString(row.func_74779_i("id")).toString() : base.toString();
            if (draft == null && base == null || result.put(id, new Entry(id, base, draft)) != null) {
                throw new IOException("无效或重复的合成配方");
            }
        }
        return result;
    }

    private void write(Map<String, Entry> entries) throws IOException {
        NBTTagCompound root = new NBTTagCompound();
        root.func_74768_a("version", 1);
        NBTTagList rows = new NBTTagList();
        for (Entry entry : entries.values()) {
            NBTTagCompound row = new NBTTagCompound();
            if (entry.base == null) row.func_74778_a("id", entry.id);
            else row.func_74782_a("base", entry.base);
            if (entry.draft != null) row.func_74782_a("draft", entry.draft);
            rows.func_74742_a(row);
        }
        root.func_74782_a("entries", rows);
        byte[] bytes = CompressedStreamTools.func_74798_a(root);
        if (bytes.length > LIMIT) throw new IOException("合成配方文件过大");
        CompressedStreamTools.func_152457_a(bytes, new NBTSizeTracker(LIMIT));
        Path temp = Files.createTempFile(file.getParent(), "erul-crafting-", ".tmp");
        try {
            Files.write(temp, bytes);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static final class Row {
        final IRecipe original;
        final String id;
        final CraftingDraft base;

        Row(IRecipe original, String id, CraftingDraft base) {
            this.original = original;
            this.id = id;
            this.base = base;
        }

        NBTTagCompound key() {
            NBTTagCompound key = new NBTTagCompound();
            key.func_74778_a("type", original.getClass().getName());
            key.func_74782_a("recipe", base.toTag());
            return key;
        }
    }

    private static final class Entry {
        final String id;
        final NBTTagCompound base;
        final NBTTagCompound draft;
        IRecipe recipe;

        Entry(String id, NBTTagCompound base, NBTTagCompound draft) {
            this.id = id;
            this.base = base;
            this.draft = draft;
        }
    }

    private static final class RecipeList {
        int skipped;
        final List<IRecipe> preview = new ArrayList<>();
        final List<IRecipe> live = new ArrayList<>();
        final List<IRecipe> additions = new ArrayList<>();
        final Map<IRecipe, IRecipe> replaced = new IdentityHashMap<>();
    }

    private static final class DisabledRecipe implements IRecipe {
        @Override public boolean func_77569_a(InventoryCrafting inventory, World world) { return false; }
        @Override public ItemStack func_77572_b(InventoryCrafting inventory) { return null; }
        @Override public int func_77570_a() { return 0; }
        @Override public ItemStack func_77571_b() { return null; }
    }
}
