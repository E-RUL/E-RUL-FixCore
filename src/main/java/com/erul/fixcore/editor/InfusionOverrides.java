package com.erul.fixcore.editor;

import gregtech.GTMod;
import gregtech.api.recipe.RecipeCategory;
import gregtech.api.util.GTRecipe;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import thaumcraft.api.ThaumcraftApi;
import thaumcraft.api.crafting.InfusionRecipe;
import thaumcraft.api.research.ResearchCategories;
import thaumcraft.api.research.ResearchCategoryList;
import thaumcraft.api.research.ResearchItem;
import thaumcraft.api.research.ResearchPage;

final class InfusionOverrides {
    private static final Logger LOG = LogManager.getLogger("erulfixcore");
    private static final long MAX_NBT = 16L * 1024 * 1024;
    private final Path file;
    private final Map<UUID, Saved> entries = new LinkedHashMap<>();
    private final Map<UUID, Change> active = new LinkedHashMap<>();
    private Map<UUID, Saved> startupEntries;
    private boolean worldLoaded;
    private RecipeReloadReport reloadReport;
    private String notice = "";
    private boolean unreadable;

    InfusionOverrides(Path dir) {
        file = dir.resolve("erul-infusion-overrides.dat");
    }

    synchronized boolean readable() { return !unreadable; }

    synchronized int skipped() {
        return startupEntries == null ? 0 : startupEntries.size() - active.size();
    }

    synchronized void reset() {
        unload();
        startupEntries = null;
        entries.clear();
    }

    synchronized void load() {
        unload();
        if (startupEntries == null) {
            read();
            startupEntries = new LinkedHashMap<>(entries);
        }
        worldLoaded = true;
        int skipped = 0;
        for (Map.Entry<UUID, Saved> entry : startupEntries.entrySet()) {
            try {
                Saved saved = entry.getValue();
                InfusionRecipe original = resolveOriginal(saved);
                active.put(entry.getKey(), apply(original, saved.draft().build(original)));
            } catch (RuntimeException | LinkageError error) {
                skipped++;
                LOG.error("Skipped saved infusion recipe {}", entry.getKey(), error);
                if (reloadReport != null) reloadReport.failure(RecipeReloadReport.label(entry.getValue().row, true), error);
            }
        }
        for (Map.Entry<UUID, Saved> entry : entries.entrySet()) {
            Saved saved = entry.getValue();
            Change applied = active.get(entry.getKey());
            try {
                saved.original = applied == null ? resolveOriginal(saved) : applied.original;
                saved.preview = saved == startupEntries.get(entry.getKey()) && applied != null
                    ? applied.updated : saved.draft().build(saved.original);
            } catch (RuntimeException | LinkageError error) {
                LOG.warn("Could not show saved infusion recipe {}", entry.getKey(), error);
            }
        }
        if (!unreadable) notice = skipped == 0 ? "" : skipped + " 条注魔配方未加载，详情见日志";
        if (!entries.isEmpty() || !active.isEmpty()) GTMod.proxy.reloadNEICache();
    }

    synchronized List<String> reload(boolean apply) {
        RecipeReloadReport report = new RecipeReloadReport();
        if (unreadable) {
            report.lines().add("§c奥术注魔 · " + notice);
            return report.lines();
        }
        Map<UUID, Saved> previous = startupEntries;
        NBTTagList oldRows = rows(previous);
        NBTTagList newRows = rows(entries);
        if (apply && !RecipeReloadReport.index(newRows, true).equals(RecipeReloadReport.index(oldRows, true))) {
            startupEntries = new LinkedHashMap<>(entries);
            reloadReport = report;
            try {
                load();
            } catch (RuntimeException | LinkageError error) {
                report.failure("注魔配方池", error);
                LOG.error("Could not reload infusion recipe pools", error);
            } finally {
                reloadReport = null;
            }
            if (report.failed()) {
                startupEntries = previous;
                load();
            }
        }
        report.finish("奥术注魔配方池", oldRows, newRows, true, apply);
        return report.lines();
    }

    private void read() {
        unreadable = false;
        notice = "";
        if (Files.notExists(file)) return;
        NBTTagList list;
        try {
            if (Files.size(file) > MAX_NBT) throw new IOException("文件超过大小上限");
            NBTTagCompound data = CompressedStreamTools.func_152457_a(Files.readAllBytes(file),
                new NBTSizeTracker(MAX_NBT));
            if (data.func_74762_e("version") != 1 || !data.func_150297_b("recipes", 9)) {
                throw new IOException("未知的注魔配方文件格式");
            }
            list = data.func_150295_c("recipes", 10);
        } catch (IOException | RuntimeException error) {
            unreadable = true;
            notice = "无法读取注魔配方文件，文件已保留";
            LOG.error(notice, error);
            return;
        }
        for (int i = 0; i < list.func_74745_c(); i++) {
            NBTTagCompound row = list.func_150305_b(i);
            try {
                UUID id = UUID.fromString(row.func_74779_i("id"));
                if (entries.containsKey(id)) throw new IllegalArgumentException("重复的注魔配方编号");
                entries.put(id, new Saved(row));
            } catch (RuntimeException | LinkageError error) {
                LOG.error("Skipped saved infusion recipe {}", i, error);
            }
        }
    }

    private static InfusionRecipe resolveOriginal(Saved saved) {
        NBTTagCompound origin = saved.origin();
        if (origin == null) return null;
        InfusionRecipe original = findOriginal(origin);
        if (original == null) throw new IllegalArgumentException("原注魔配方已变更或缺失");
        return original;
    }

    synchronized void unload() {
        boolean wasLoaded = worldLoaded;
        worldLoaded = false;
        List<Change> reverse = new ArrayList<>(active.values());
        Collections.reverse(reverse);
        for (Change change : reverse) change.undo();
        active.clear();
        for (Saved saved : entries.values()) {
            saved.original = null;
            saved.preview = null;
        }
        InfusionProjections.clearMatrixTail();
        if (wasLoaded) GTMod.proxy.reloadNEICache();
    }

    synchronized List<Object> neiRecipes(List<Object> recipes) {
        if (!worldLoaded || (entries.isEmpty() && active.isEmpty())) return recipes;
        List<Object> result = new ArrayList<>(recipes);
        active.forEach((id, change) -> {
            Saved latest = entries.get(id);
            InfusionRecipe preview = latest == null ? change.original
                : latest.preview == null ? change.updated : latest.preview;
            if (preview == change.updated) return;
            int index = result.indexOf(change.updated);
            if (index < 0) return;
            if (preview == null) result.remove(index);
            else result.set(index, preview);
        });
        entries.forEach((id, saved) -> {
            if (active.containsKey(id) || saved.preview == null) return;
            int index = saved.original == null ? -1 : result.indexOf(saved.original);
            if (index < 0) result.add(saved.preview);
            else result.set(index, saved.preview);
        });
        return result;
    }

    synchronized Collection<GTRecipe> gtnlNeiRecipes(RecipeCategory category, Collection<GTRecipe> recipes) {
        if (!worldLoaded || category.recipeMap != GtnlInfusionProjection.map()
            || category != category.recipeMap.getDefaultRecipeCategory()) return recipes;
        Map<GTRecipe, GTRecipe> hidden = new IdentityHashMap<>();
        List<GTRecipe> additions = new ArrayList<>();
        active.forEach((id, change) -> {
            Saved saved = entries.get(id);
            if (saved != null && (saved.preview == null || saved.preview == change.updated)) return;
            infusionPreview(change.updated, saved == null ? change.original : saved.preview, hidden, additions);
        });
        entries.forEach((id, saved) -> {
            if (!active.containsKey(id) && saved.preview != null) {
                infusionPreview(saved.original, saved.preview, hidden, additions);
            }
        });
        return RecipeNeiPreview.overlay(recipes, hidden, additions);
    }

    private static void infusionPreview(InfusionRecipe live, InfusionRecipe preview,
        Map<GTRecipe, GTRecipe> hidden, List<GTRecipe> additions) {
        try {
            List<GTRecipe> previous = new ArrayList<>();
            GtnlInfusionProjection.originals(live, previous);
            List<GTRecipe> replacement = preview == null ? Collections.emptyList() : GtnlInfusionProjection.preview(preview);
            previous.forEach(row -> hidden.put(row, null));
            additions.addAll(replacement);
        } catch (RuntimeException | LinkageError error) {
            LOG.warn("Could not display saved GTNL infusion recipe", error);
        }
    }

    synchronized List<InfusionRecipe> recipes() {
        List<InfusionRecipe> result = new ArrayList<>();
        for (Object recipe : neiRecipes(ThaumcraftApi.getCraftingRecipes())) {
            if (recipe instanceof InfusionRecipe && (InfusionDraft.supports((InfusionRecipe) recipe)
                || saved((InfusionRecipe) recipe) != null)) result.add((InfusionRecipe) recipe);
        }
        return result;
    }

    synchronized InfusionDraft draft(InfusionRecipe recipe) {
        Saved entry = saved(recipe);
        return entry == null ? InfusionDraft.read(recipe) : entry.draft();
    }

    synchronized boolean edited(InfusionRecipe recipe) { return saved(recipe) != null; }

    synchronized String notice() { return notice; }

    synchronized InfusionRecipe save(InfusionRecipe current, InfusionDraft data) throws IOException {
        SaveResult target = target(current);
        InfusionRecipe updated = data.build(target.original);
        rejectDuplicateInputs(neiRecipes(ThaumcraftApi.getCraftingRecipes()), current, updated);
        Map<UUID, Saved> next = new LinkedHashMap<>(entries);
        UUID id = target.id == null ? UUID.randomUUID() : target.id;
        NBTTagCompound row = new NBTTagCompound();
        row.func_74778_a("id", id.toString());
        row.func_74782_a("draft", data.toTag());
        if (target.original != null) row.func_74782_a("original", key(target.original));
        Saved replacement = new Saved(row);
        replacement.original = target.original;
        replacement.preview = updated;
        next.put(id, replacement);
        write(next);
        entries.put(id, replacement);
        GTMod.proxy.reloadNEICache();
        return updated;
    }

    synchronized InfusionRecipe revert(InfusionRecipe recipe) throws IOException {
        SaveResult target = target(recipe);
        if (target.id == null) return recipe;
        Map<UUID, Saved> next = new LinkedHashMap<>(entries);
        next.remove(target.id);
        write(next);
        entries.remove(target.id);
        GTMod.proxy.reloadNEICache();
        return target.original;
    }

    private SaveResult target(InfusionRecipe current) throws IOException {
        if (unreadable) throw new IOException(notice);
        for (Map.Entry<UUID, Saved> entry : entries.entrySet()) {
            Saved saved = entry.getValue();
            if (current != null && saved.preview == current) return new SaveResult(entry.getKey(), saved.original);
        }
        for (Map.Entry<UUID, Change> entry : active.entrySet()) {
            if (current != null && entry.getValue().original == current) return new SaveResult(entry.getKey(), current);
        }
        if (current != null) {
            if (!InfusionDraft.supports(current) || !ThaumcraftApi.getCraftingRecipes().contains(current)
                || findOriginal(key(current)) != current) {
                throw new IllegalArgumentException("原注魔配方已变更或无法唯一识别");
            }
        }
        return new SaveResult(null, current);
    }

    private Saved saved(InfusionRecipe recipe) {
        if (recipe == null) return null;
        for (Saved entry : entries.values()) {
            if (entry.preview == recipe) return entry;
        }
        return null;
    }

    private static NBTTagCompound key(InfusionRecipe recipe) {
        NBTTagCompound key = InfusionDraft.read(recipe).toTag();
        key.func_74778_a("type", recipe.getClass().getName());
        key.func_74768_a("outputAmount", ((ItemStack) recipe.getRecipeOutput()).field_77994_a);
        return key;
    }

    private static InfusionRecipe findOriginal(NBTTagCompound key) {
        InfusionRecipe result = null;
        for (Object object : ThaumcraftApi.getCraftingRecipes()) {
            if (!(object instanceof InfusionRecipe)) continue;
            InfusionRecipe recipe = (InfusionRecipe) object;
            if (!recipe.getClass().getName().equals(key.func_74779_i("type")) || !InfusionDraft.supports(recipe)
                || !key.equals(key(recipe))) continue;
            if (result != null) return null;
            result = recipe;
        }
        return result;
    }

    private static Change apply(InfusionRecipe original, InfusionRecipe updated) {
        List<Object> registry = ThaumcraftApi.getCraftingRecipes();
        int position = original == null ? registry.size() : registry.indexOf(original);
        if (position < 0) throw new IllegalArgumentException("原注魔配方已离开配方表");
        rejectDuplicateInputs(registry, original, updated);
        InfusionProjections.Rows originalRows = InfusionProjections.originals(original);
        originalRows.remove();
        InfusionProjections.Rows rows;
        try {
            rows = InfusionProjections.add(updated);
            if ((!originalRows.matrix.isEmpty() && rows.matrix.isEmpty())
                || (!originalRows.sanctum.isEmpty() && rows.sanctum.isEmpty())
                || (!originalRows.gtnl.isEmpty() && rows.gtnl.isEmpty())) {
                rows.remove();
                throw new IllegalArgumentException("修改后的配方无法由原有机器映射，请检查材料和产物");
            }
        } catch (RuntimeException | LinkageError failure) {
            originalRows.restore();
            throw failure;
        }
        Change change = new Change(original, updated, position, originalRows, rows);
        change.show();
        return change;
    }

    private static void rejectDuplicateInputs(List<Object> recipes, InfusionRecipe original, InfusionRecipe updated) {
        ItemStack center = updated.getRecipeInput();
        Map<NBTTagCompound, Integer> outer = ingredientKeys(updated);
        if (original != null && sameCenter(center, original.getRecipeInput())
            && outer.equals(ingredientKeys(original))) return;
        for (Object candidate : recipes) {
            if (!(candidate instanceof InfusionRecipe) || candidate == original) continue;
            InfusionRecipe other = (InfusionRecipe) candidate;
            if (other.getComponents() != null && sameCenter(center, other.getRecipeInput())
                && outer.equals(ingredientKeys(other))) {
                throw new IllegalArgumentException("已有注魔配方使用相同的中心和外围材料");
            }
        }
    }

    private static boolean sameCenter(ItemStack first, ItemStack second) {
        return second != null && first.func_77969_a(second) && ItemStack.func_77970_a(first, second);
    }

    private static Map<NBTTagCompound, Integer> ingredientKeys(InfusionRecipe recipe) {
        Map<NBTTagCompound, Integer> keys = new LinkedHashMap<>();
        for (ItemStack stack : recipe.getComponents()) {
            if (stack == null || stack.func_77973_b() == null) continue;
            NBTTagCompound key = RecipeDraft.writeItems(Collections.singletonList(InfusionDraft.one(stack)))
                .func_150305_b(0);
            keys.merge(key, 1, Integer::sum);
        }
        return keys;
    }

    private void write(Map<UUID, Saved> updated) throws IOException {
        NBTTagCompound root = new NBTTagCompound();
        root.func_74768_a("version", 1);
        root.func_74782_a("recipes", rows(updated));
        byte[] bytes = CompressedStreamTools.func_74798_a(root);
        if (bytes.length > MAX_NBT) throw new IOException("注魔配方文件超过大小上限");
        CompressedStreamTools.func_152457_a(bytes, new NBTSizeTracker(MAX_NBT));
        Path temp = Files.createTempFile(file.getParent(), "erul-infusion-", ".tmp");
        try {
            Files.write(temp, bytes);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static NBTTagList rows(Map<UUID, Saved> entries) {
        NBTTagList list = new NBTTagList();
        for (Saved saved : entries.values()) list.func_74742_a(saved.row);
        return list;
    }

    private static void swapPages(InfusionRecipe before, InfusionRecipe after) {
        if (before == null) return;
        for (ResearchCategoryList category : ResearchCategories.researchCategories.values()) {
            for (ResearchItem research : category.research.values()) {
                ResearchPage[] pages = research.getPages();
                if (pages == null) continue;
                for (ResearchPage page : pages) {
                    if (page == null) continue;
                    if (page.recipe == before) {
                        page.recipe = after;
                        page.recipeOutput = (ItemStack) after.getRecipeOutput();
                    } else if (page.recipe instanceof InfusionRecipe[]) {
                        InfusionRecipe[] group = (InfusionRecipe[]) page.recipe;
                        for (int i = 0; i < group.length; i++) {
                            if (group[i] == before) group[i] = after;
                        }
                    }
                }
            }
        }
    }

    private static final class Saved {
        final NBTTagCompound row;
        InfusionRecipe original;
        InfusionRecipe preview;

        Saved(NBTTagCompound row) { this.row = row; }
        NBTTagCompound origin() { return row.func_150297_b("original", 10) ? row.func_74775_l("original") : null; }
        InfusionDraft draft() { return InfusionDraft.fromTag(row.func_74775_l("draft")); }
    }

    private static final class SaveResult {
        final UUID id;
        final InfusionRecipe original;

        SaveResult(UUID id, InfusionRecipe original) {
            this.id = id;
            this.original = original;
        }
    }

    private static final class Change {
        final InfusionRecipe original;
        final InfusionRecipe updated;
        final int position;
        final InfusionProjections.Rows originalRows;
        final InfusionProjections.Rows updatedRows;

        Change(InfusionRecipe original, InfusionRecipe updated, int position, InfusionProjections.Rows originalRows,
            InfusionProjections.Rows updatedRows) {
            this.original = original;
            this.updated = updated;
            this.position = position;
            this.originalRows = originalRows;
            this.updatedRows = updatedRows;
        }

        void show() {
            List<Object> recipes = ThaumcraftApi.getCraftingRecipes();
            if (original == null) recipes.add(Math.min(position, recipes.size()), updated);
            else recipes.set(recipes.indexOf(original), updated);
            swapPages(original, updated);
        }

        void undo() {
            updatedRows.remove();
            originalRows.restore();
            List<Object> recipes = ThaumcraftApi.getCraftingRecipes();
            if (original == null) recipes.remove(updated);
            else {
                recipes.set(recipes.indexOf(updated), original);
                swapPages(updated, original);
            }
        }

    }
}
