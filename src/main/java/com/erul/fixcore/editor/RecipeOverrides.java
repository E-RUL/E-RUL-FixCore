package com.erul.fixcore.editor;

import com.gtnewhorizon.cropsnh.api.ICropMutation;
import cpw.mods.fml.common.Loader;
import gregtech.GTMod;
import gregtech.api.recipe.RecipeCategory;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTRecipe.RecipeAssemblyLine;
import gregtech.api.util.GTUtility.ItemId;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.IdentityHashMap;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Collections;
import java.util.Collection;
import java.util.UUID;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import tectech.recipe.EyeOfHarmonyRecipe;

/** Stores instance overrides and applies them after the base recipes have registered. */
public final class RecipeOverrides {
    private static final Logger LOG = LogManager.getLogger("erulfixcore");
    private static final long MAX_NBT = 16L * 1024 * 1024;
    private final Map<GTRecipe, AppliedRecipe> applied = new IdentityHashMap<>();
    private final Map<UUID, GTRecipe> custom = new LinkedHashMap<>();
    private final AssemblyLineOverrides assemblyLine = new AssemblyLineOverrides();
    private final Map<GTRecipe, BioLabOutput> bioLabOutputs = new IdentityHashMap<>();
    private final Path file;
    private final Path guaranteedBioLabOutputs;
    private NBTTagList entries = new NBTTagList();
    private NBTTagList startupEntries;
    private boolean worldLoaded;
    private RecipeReloadReport reloadReport;
    private String fileError;
    private int skipped;
    private String firstSkipped;

    public RecipeOverrides(Path configDirectory) {
        this.file = configDirectory.resolve("erul-recipe-overrides.dat");
        this.guaranteedBioLabOutputs = configDirectory.resolve("erul-biolab-guaranteed-outputs.flag");
    }

    synchronized boolean readable() { return fileError == null; }

    synchronized String skippedSummary() {
        if (skipped == 0) return "";
        return "机器配方 " + skipped + " 条" + (firstSkipped == null ? "" : "（" + firstSkipped + "）");
    }

    synchronized void reset() {
        unload();
        startupEntries = null;
    }

    public synchronized void load() {
        if (startupEntries == null) {
            read();
            startupEntries = entries;
        }
        skipped = 0;
        firstSkipped = null;
        worldLoaded = true;
        loadEntries(true);
        boolean assemblyChanged = assemblyLine.hasChanges();
        if (assemblyChanged) {
            try {
                assemblyLine.refreshProjections();
            } catch (RuntimeException failure) {
                try {
                    skipped += assemblyLine.restore();
                } catch (RuntimeException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                LOG.error("Reverted E-RUL assembly-line overrides after recipe pool refresh failed", failure);
                if (reloadReport != null) reloadReport.failure("装配线衍生配方池", failure);
            }
        }
        loadEntries(false);
        boolean breedingChanged = loadBreeding();
        boolean eyeChanged = loadEyeConditions();
        applyBioLabOutputChances();
        if (!applied.isEmpty() || !custom.isEmpty() || assemblyChanged || breedingChanged || eyeChanged
            || !bioLabOutputs.isEmpty()
            || entries != startupEntries) {
            GTMod.proxy.reloadNEICache();
        }
    }

    synchronized List<String> reload(boolean apply) {
        RecipeReloadReport report = new RecipeReloadReport();
        NBTTagList previous = startupEntries;
        if (fileError != null) {
            report.lines().add("§cGT 配方池 · " + fileError);
            return report.lines();
        }
        if (!apply || RecipeReloadReport.index(entries, false).equals(RecipeReloadReport.index(previous, false))) {
            report.finish("GT 配方池", previous, entries, false, apply);
            return report.lines();
        }
        unload();
        startupEntries = entries;
        reloadReport = report;
        try {
            load();
        } catch (RuntimeException | LinkageError failure) {
            report.failure("GT 配方池", failure);
            LOG.error("Could not reload GT recipe pools", failure);
        } finally {
            reloadReport = null;
        }
        if (report.failed()) {
            unload();
            startupEntries = previous;
            load();
        }
        report.finish("GT 配方池", previous, entries, false, true);
        return report.lines();
    }

    private void read() {
        entries = new NBTTagList();
        fileError = null;
        if (Files.notExists(file)) return;
        try {
            if (Files.size(file) > MAX_NBT) throw new IOException("配方文件超过大小上限");
            NBTTagCompound data = CompressedStreamTools.func_152457_a(
                Files.readAllBytes(file), new NBTSizeTracker(MAX_NBT));
            if (data.func_74762_e("version") != 1 || !data.func_150297_b("entries", 9)) {
                throw new IOException("未知的配方文件格式");
            }
            entries = data.func_150295_c("entries", 10);
        } catch (IOException | RuntimeException failure) {
            fileError = "配方文件无法读取，原文件已保留";
            LOG.error("Cannot read {}", file, failure);
        }
    }

    private void loadEntries(boolean assemblyEntries) {
        for (int i = 0; i < startupEntries.func_74745_c(); i++) {
            NBTTagCompound entry = startupEntries.func_150305_b(i);
            String name = entry.func_74779_i("map");
            if (CropBreedingOverrides.MAP.equals(name) || EyeOfHarmonyConditions.MAP.equals(name)) continue;
            if (RecipeMaps.assemblylineVisualRecipes.unlocalizedName.equals(name) != assemblyEntries) continue;
            try {
                RecipeMap<?> map = RecipeMap.ALL_RECIPE_MAPS.get(name);
                if (map == null) throw new IllegalStateException("Recipe map missing");
                RecipeDraft draft = RecipeDraft.fromTag(entry.func_74775_l("draft"));
                if (map == RecipeMaps.assemblylineVisualRecipes) {
                    if (entry.func_150297_b("custom", 8)) {
                        assemblyLine.applyCustom(UUID.fromString(entry.func_74779_i("custom")), draft);
                    } else {
                        assemblyLine.apply(entry.func_74775_l("base"), draft);
                    }
                    LOG.info("Loaded E-RUL assembly-line recipe and its research");
                    continue;
                }
                if (entry.func_150297_b("custom", 8)) {
                    UUID id = UUID.fromString(entry.func_74779_i("custom"));
                    if (custom.containsKey(id)) throw new IllegalStateException("Duplicate custom recipe ID");
                    GTRecipe recipe = prepareCustom(map, null, draft, id, false);
                    try {
                        register(map, recipe);
                    } catch (RuntimeException failure) {
                        if (map.getAllRecipes().contains(recipe)) map.getBackend().removeRecipe(recipe);
                        throw failure;
                    }
                    custom.put(id, recipe);
                    LOG.info("Loaded E-RUL custom recipe {} in {}", id, name);
                    continue;
                }
                NBTTagCompound key = entry.func_74775_l("base");
                GTRecipe original = findOriginal(map, key);
                draft.inheritDuration(key, original.mDuration);
                GTRecipe replacement = prepare(map, original, draft);
                Map<RecipeCondition, Integer> conditions = RecipeCondition.resolve(map, original, draft.conditions);
                applied.put(original, update(map, original, replacement, conditions, key));
                LOG.info("Applied E-RUL recipe override in {}", name);
            } catch (RuntimeException | LinkageError failure) {
                skipped++;
                if (firstSkipped == null) firstSkipped = "#" + i + " " + name.substring(0, Math.min(80, name.length()));
                LOG.warn("Skipped E-RUL recipe override {} in {}: {}", i, name, failure.toString());
                if (reloadReport != null) reloadReport.failure(RecipeReloadReport.label(entry, false), failure);
            }
        }
    }

    public synchronized void unload() {
        boolean previewsWereVisible = worldLoaded && entries != startupEntries;
        worldLoaded = false;
        boolean breedingChanged = Loader.isModLoaded("cropsnh") && CropBreedingOverrides.loaded();
        boolean eyeChanged = EyeOfHarmonyConditions.loaded();
        boolean bioLabChanged = !bioLabOutputs.isEmpty();
        bioLabOutputs.forEach((recipe, original) -> {
            recipe.mOutputChances = original.items;
            recipe.mFluidOutputChances = original.fluids;
        });
        bioLabOutputs.clear();
        if (!previewsWereVisible && applied.isEmpty() && custom.isEmpty() && !assemblyLine.hasChanges()
            && !breedingChanged && !eyeChanged && !bioLabChanged) return;
        for (GTRecipe recipe : custom.values()) {
            recipe.mEnabled = false;
            recipe.getRecipeCategory().recipeMap.getBackend().removeRecipe(recipe);
        }
        custom.clear();
        for (Map.Entry<GTRecipe, AppliedRecipe> entry : applied.entrySet()) {
            AppliedRecipe state = entry.getValue();
            if (state.map.getAllRecipes().contains(entry.getKey())) {
                update(state.map, entry.getKey(), state.original, state.conditions, state.key);
            }
        }
        applied.clear();
        if (assemblyLine.hasChanges()) assemblyLine.restore();
        if (breedingChanged) CropBreedingOverrides.apply(Collections.emptyMap());
        if (eyeChanged) EyeOfHarmonyConditions.apply(Collections.emptyMap());
        GTMod.proxy.reloadNEICache();
    }

    private void applyBioLabOutputChances() {
        if (!Files.isRegularFile(guaranteedBioLabOutputs)) return;
        for (String name : new String[] { "bw.recipe.biolab", "gtnl.recipe.large_bio_lab" }) {
            RecipeMap<?> map = RecipeMap.ALL_RECIPE_MAPS.get(name);
            if (map == null) continue;
            int changed = 0;
            for (GTRecipe recipe : map.getAllRecipes()) {
                if (!recipe.mEnabled || recipe.mFakeRecipe || bioLabOutputs.containsKey(recipe)
                    || (recipe.mOutputChances == null && recipe.mFluidOutputChances == null)) continue;
                NBTTagCompound key = RecipeDraft.supported(map, recipe) ? snapshot(recipe) : null;
                bioLabOutputs.put(recipe, new BioLabOutput(key, recipe.mOutputChances,
                    recipe.mFluidOutputChances));
                recipe.mOutputChances = null;
                recipe.mFluidOutputChances = null;
                changed++;
            }
            LOG.info("Applied guaranteed BioLab outputs to {} of {} recipes in {}", changed,
                map.getAllRecipes().size(), name);
        }
    }

    private static final class BioLabOutput {
        final NBTTagCompound key;
        final int[] items;
        final int[] fluids;

        BioLabOutput(NBTTagCompound key, int[] items, int[] fluids) {
            this.key = key;
            this.items = items;
            this.fluids = fluids;
        }
    }

    private boolean loadEyeConditions() {
        Map<EyeOfHarmonyRecipe, EyeOfHarmonyConditions.Settings> changes = new IdentityHashMap<>();
        for (int i = 0; i < startupEntries.func_74745_c(); i++) {
            NBTTagCompound entry = startupEntries.func_150305_b(i);
            if (!EyeOfHarmonyConditions.MAP.equals(entry.func_74779_i("map"))) continue;
            try {
                RecipeMap<?> map = RecipeMap.ALL_RECIPE_MAPS.get(EyeOfHarmonyConditions.MAP);
                if (map == null) throw new IllegalArgumentException("找不到鸿蒙之眼配方池");
                GTRecipe original = EyeOfHarmonyConditions.find(map, entry.func_74775_l("base"));
                Map<RecipeCondition, Integer> values = new EnumMap<>(RecipeCondition.class);
                RecipeCondition.readTag(entry.func_74775_l("draft"), values);
                EyeOfHarmonyConditions.register(changes, original, EyeOfHarmonyConditions.settings(original, values));
            } catch (RuntimeException failure) {
                skipped++;
                LOG.warn("Skipped E-RUL Eye of Harmony conditions {}: {}", i, failure.toString());
                if (reloadReport != null) reloadReport.failure(RecipeReloadReport.label(entry, false), failure);
            }
        }
        if (changes.isEmpty()) return false;
        EyeOfHarmonyConditions.apply(changes);
        return true;
    }

    synchronized RecipeDraft eyeDraft(RecipeMap<?> map, GTRecipe preview) {
        RecipeDraft draft = RecipeDraft.preview(map, preview);
        NBTTagCompound saved = entry(map, EyeOfHarmonyConditions.key(preview));
        if (saved != null) RecipeCondition.readTag(saved.func_74775_l("draft"), draft.conditions);
        return draft;
    }

    synchronized boolean savedEyeConditions(RecipeMap<?> map, GTRecipe preview) {
        return entry(map, EyeOfHarmonyConditions.key(preview)) != null;
    }

    synchronized void saveEyeConditions(RecipeMap<?> map, GTRecipe preview, Map<RecipeCondition, Integer> changes)
        throws IOException {
        if (!EyeOfHarmonyConditions.supports(map, preview)) throw new IllegalArgumentException("找不到可编辑的鸿蒙之眼配方");
        if (!changes.isEmpty()) EyeOfHarmonyConditions.settings(preview, changes);
        writeOverrideTag(map, EyeOfHarmonyConditions.key(preview),
            changes.isEmpty() ? null : RecipeCondition.toTag(changes));
    }

    private boolean loadBreeding() {
        if (!Loader.isModLoaded("cropsnh")) return false;
        Map<ICropMutation, ICropMutation> changes = new LinkedHashMap<>();
        for (int i = 0; i < startupEntries.func_74745_c(); i++) {
            NBTTagCompound entry = startupEntries.func_150305_b(i);
            if (!CropBreedingOverrides.MAP.equals(entry.func_74779_i("map"))) continue;
            try {
                ICropMutation original = CropBreedingOverrides.locate(entry.func_74775_l("base"));
                changes.put(original, CropBreedingOverrides.replacement(original, entry.func_74775_l("draft")));
            } catch (RuntimeException failure) {
                skipped++;
                LOG.warn("Skipped E-RUL mechanical crop mutation {}: {}", i, failure.toString());
                if (reloadReport != null) reloadReport.failure(RecipeReloadReport.label(entry, false), failure);
            }
        }
        if (changes.isEmpty()) return false;
        try {
            CropBreedingOverrides.apply(changes);
            return true;
        } catch (RuntimeException failure) {
            skipped += changes.size();
            LOG.error("Could not apply E-RUL mechanical crop mutations", failure);
            if (reloadReport != null) reloadReport.failure("机械杂交", failure);
            return false;
        }
    }

    synchronized String notice() {
        if (fileError != null) return fileError;
        if (skipped > 0) return "有 " + skipped + " 项修改未载入，详情见日志";
        return "选择配方类型。配方修改在重启游戏后生效";
    }

    synchronized RecipeDraft draft(RecipeMap<?> map, GTRecipe recipe) {
        NBTTagCompound entry = entry(map, key(recipe));
        return entry == null ? RecipeDraft.fromRecipe(recipe) : savedDraft(entry, recipe);
    }

    private RecipeDraft savedDraft(NBTTagCompound entry, GTRecipe recipe) {
        RecipeDraft draft = RecipeDraft.fromTag(entry.func_74775_l("draft"));
        if (recipe != null && entry.func_150297_b("base", 10)) {
            AppliedRecipe state = applied.get(recipe);
            draft.inheritDuration(entry.func_74775_l("base"), state == null ? recipe.mDuration : state.original.mDuration);
        }
        return draft;
    }

    synchronized Map<RecipeCondition, Integer> conditions(RecipeMap<?> map, GTRecipe recipe) {
        Map<RecipeCondition, Integer> values = RecipeCondition.detect(map, recipe);
        AppliedRecipe state = applied.get(recipe);
        if (state != null) values.putAll(state.conditions);
        return values;
    }

    synchronized ItemStack originalItemInput(GTRecipe recipe, int index) {
        AppliedRecipe state = applied.get(recipe);
        ItemStack[] inputs = (state == null ? recipe : state.original).mInputs;
        return index < inputs.length ? inputs[index] : null;
    }

    synchronized RecipeDraft breedingDraft(RecipeMap<?> map, GTRecipe preview, ICropMutation mutation) {
        RecipeDraft draft = CropBreedingOverrides.draft(preview, mutation);
        NBTTagCompound saved = entry(map, CropBreedingOverrides.key(mutation));
        if (saved != null) {
            NBTTagCompound changes = saved.func_74775_l("draft");
            CropBreedingOverrides.replacement(mutation, changes);
            CropBreedingOverrides.readChanges(draft, changes);
        }
        return draft;
    }

    synchronized boolean savedBreeding(RecipeMap<?> map, ICropMutation mutation) {
        return entry(map, CropBreedingOverrides.key(mutation)) != null;
    }

    synchronized void saveBreeding(RecipeMap<?> map, GTRecipe preview, ICropMutation mutation, RecipeDraft draft)
        throws IOException {
        NBTTagCompound key = CropBreedingOverrides.key(mutation);
        if (CropBreedingOverrides.locate(key) != mutation) throw new IllegalArgumentException("原机械杂交规则已经变化");
        NBTTagCompound changed = draft == null ? null : CropBreedingOverrides.changes(mutation, draft);
        if (changed != null) {
            CropBreedingOverrides.replacement(mutation, changed);
            if (changed.equals(CropBreedingOverrides.changes(mutation, CropBreedingOverrides.draft(preview, mutation)))) {
                changed = null;
            }
        }
        writeOverrideTag(map, key, changed);
    }

    synchronized RecipeDraft draft(RecipeAssemblyLine recipe) {
        NBTTagCompound entry = entry(RecipeMaps.assemblylineVisualRecipes, assemblyLine.key(recipe));
        RecipeDraft result = entry == null ? RecipeDraft.fromAssemblyLine(recipe)
            : assemblyLine.savedDraft(entry, recipe);
        if (result.research == null) result.research = assemblyLine.research(recipe);
        return result;
    }

    synchronized boolean saved(RecipeMap<?> map, GTRecipe recipe) {
        return entry(map, key(recipe)) != null;
    }

    synchronized boolean saved(RecipeAssemblyLine recipe) {
        return entry(RecipeMaps.assemblylineVisualRecipes, assemblyLine.key(recipe)) != null;
    }

    synchronized void save(RecipeAssemblyLine recipe, RecipeDraft draft) throws IOException {
        RecipeMap<?> map = RecipeMaps.assemblylineVisualRecipes;
        NBTTagCompound key = assemblyLine.key(recipe);
        if (draft != null) {
            if (draft.research == null) throw new IllegalArgumentException("装配线配方需同时保存研究条件");
            assemblyLine.validate(recipe, key, draft);
            checkPendingResearch(draft, entry(map, key));
        }
        writeOverride(map, key, draft);
    }

    synchronized void save(RecipeMap<?> map, GTRecipe recipe, RecipeDraft draft) throws IOException {
        NBTTagCompound key = key(recipe);
        if (draft != null) {
            if (!applied.containsKey(recipe) && findOriginal(map, key) != recipe) {
                throw new IllegalStateException("原配方已更新，请重新选择");
            }
            GTRecipe replacement = prepare(map, recipe, draft);
            if (inputsChanged(recipe, draft)) checkCustomConflict(map, replacement, null);
        }
        writeOverride(map, key, draft);
    }

    private void writeOverride(RecipeMap<?> map, NBTTagCompound key, RecipeDraft draft) throws IOException {
        NBTTagCompound tag = draft == null ? null : draft.toTag();
        writeOverrideTag(map, key, key.func_74775_l("recipe").equals(tag) ? null : tag);
    }

    private void writeOverrideTag(RecipeMap<?> map, NBTTagCompound key, NBTTagCompound draft) throws IOException {
        NBTTagList updated = new NBTTagList();
        for (int i = 0; i < entries.func_74745_c(); i++) {
            NBTTagCompound old = entries.func_150305_b(i);
            if (!matches(map, key, old)) updated.func_74742_a(old);
        }
        if (draft != null) {
            NBTTagCompound next = new NBTTagCompound();
            next.func_74778_a("map", map.unlocalizedName);
            next.func_74782_a("base", key);
            next.func_74782_a("draft", draft);
            updated.func_74742_a(next);
        }
        write(updated);
        entries = updated;
        GTMod.proxy.reloadNEICache();
    }

    synchronized List<UUID> customIds(RecipeMap<?> map) {
        List<UUID> result = new ArrayList<>();
        for (int i = 0; i < entries.func_74745_c(); i++) {
            NBTTagCompound entry = entries.func_150305_b(i);
            if (!map.unlocalizedName.equals(entry.func_74779_i("map"))
                || !entry.func_150297_b("custom", 8)) continue;
            try {
                result.add(UUID.fromString(entry.func_74779_i("custom")));
            } catch (IllegalArgumentException ignored) {
                // load() reports the invalid entry; preserve it on disk.
            }
        }
        return result;
    }

    synchronized boolean isCustom(GTRecipe recipe) {
        return custom.containsValue(recipe);
    }

    synchronized boolean isCustom(RecipeAssemblyLine recipe) { return assemblyLine.isCustom(recipe); }

    synchronized List<String> checkConflicts(RecipeMap<?> map, GTRecipe original, RecipeAssemblyLine assembly,
        UUID customId, RecipeDraft value) {
        RecipeConflictCheck check = new RecipeConflictCheck();
        if (map == RecipeMaps.assemblylineVisualRecipes) {
            return checkAssemblyConflicts(check, assembly, customId, value);
        }
        List<GTRecipe> planned = new ArrayList<>();
        Set<GTRecipe> replaced = Collections.newSetFromMap(new IdentityHashMap<>());
        if (value != null) {
            planned.add(value.replacement(map, original));
            replaced.add(original != null ? original : custom.get(customId));
        }
        for (int i = 0; i < entries.func_74745_c(); i++) {
            NBTTagCompound entry = entries.func_150305_b(i);
            if (!map.unlocalizedName.equals(entry.func_74779_i("map"))) continue;
            try {
                GTRecipe live = entry.func_150297_b("custom", 8)
                    ? custom.get(UUID.fromString(entry.func_74779_i("custom")))
                    : liveOriginal(map, entry.func_74775_l("base"));
                if ((live != null && replaced.contains(live)) || (customId != null && matchesCustom(map, customId, entry))) continue;
                planned.add(savedDraft(entry, live).replacement(map,
                    entry.func_150297_b("custom", 8) ? null : live));
                if (live != null) replaced.add(live);
            } catch (IllegalArgumentException | IllegalStateException stale) {
                // The load status reports stale saved entries. They cannot participate in a runtime conflict.
            }
        }
        check.regular(map, planned, replaced);
        return check.reports;
    }

    private List<String> checkAssemblyConflicts(RecipeConflictCheck check, RecipeAssemblyLine original,
        UUID customId, RecipeDraft value) {
        RecipeMap<?> map = RecipeMaps.assemblylineVisualRecipes;
        List<RecipeAssemblyLine> pool = new ArrayList<>(RecipeAssemblyLine.sAssemblylineRecipes);
        List<RecipeAssemblyLine> planned = new ArrayList<>();
        RecipeAssemblyLine editing = original != null ? original : assemblyLine.customRecipe(customId);
        if (value != null) {
            planned.add(assemblyLine.preview(editing, value));
            pool.remove(editing);
        }
        for (int i = 0; i < entries.func_74745_c(); i++) {
            NBTTagCompound entry = entries.func_150305_b(i);
            if (!map.unlocalizedName.equals(entry.func_74779_i("map"))) continue;
            try {
                RecipeAssemblyLine live = entry.func_150297_b("custom", 8)
                    ? assemblyLine.customRecipe(UUID.fromString(entry.func_74779_i("custom")))
                    : assemblyLine.liveRecipe(entry.func_74775_l("base"));
                if (value != null && ((live != null && live == editing)
                    || (customId != null && matchesCustom(map, customId, entry)))) continue;
                planned.add(assemblyLine.preview(live, assemblyLine.savedDraft(entry, live)));
                pool.remove(live);
            } catch (IllegalArgumentException | IllegalStateException stale) {
                // A stale entry is already reported during load.
            }
        }
        planned.addAll(pool);
        check.assembly(planned, planned);
        return check.reports;
    }

    private GTRecipe liveOriginal(RecipeMap<?> map, NBTTagCompound key) {
        for (Map.Entry<GTRecipe, AppliedRecipe> active : applied.entrySet()) {
            if (active.getValue().map == map && active.getValue().key.equals(key)) return active.getKey();
        }
        return findOriginal(map, key);
    }

    synchronized RecipeDraft customDraft(RecipeMap<?> map, UUID id) {
        for (int i = 0; i < entries.func_74745_c(); i++) {
            NBTTagCompound entry = entries.func_150305_b(i);
            if (matchesCustom(map, id, entry)) return RecipeDraft.fromTag(entry.func_74775_l("draft"));
        }
        return null;
    }

    synchronized UUID saveCustom(RecipeMap<?> map, UUID id, RecipeDraft draft) throws IOException {
        UUID key = id == null ? UUID.randomUUID() : id;
        boolean assembly = map == RecipeMaps.assemblylineVisualRecipes;
        if (draft != null && !assembly) prepareCustom(map, custom.get(key), draft, key, true);
        if (draft != null && assembly) assemblyLine.validateCustom(key, draft);
        NBTTagList updated = new NBTTagList();
        NBTTagCompound own = null;
        for (int i = 0; i < entries.func_74745_c(); i++) {
            NBTTagCompound old = entries.func_150305_b(i);
            if (matchesCustom(map, key, old)) own = old;
            else updated.func_74742_a(old);
        }
        if (draft != null) {
            if (assembly) checkPendingResearch(draft, own);
            NBTTagCompound entry = new NBTTagCompound();
            entry.func_74778_a("map", map.unlocalizedName);
            entry.func_74778_a("custom", key.toString());
            entry.func_74782_a("draft", draft.toTag());
            updated.func_74742_a(entry);
        }
        write(updated);
        entries = updated;
        GTMod.proxy.reloadNEICache();
        return key;
    }

    synchronized Collection<GTRecipe> neiRecipes(RecipeCategory category, Collection<GTRecipe> rows) {
        RecipeMap<?> map = category.recipeMap;
        if (!worldLoaded || entries == startupEntries
            || CropBreedingOverrides.MAP.equals(map.unlocalizedName)
            || EyeOfHarmonyConditions.MAP.equals(map.unlocalizedName)) return rows;
        if (map == RecipeMaps.assemblylineVisualRecipes) {
            return assemblyNeiRecipes(category, rows);
        }

        Map<GTRecipe, GTRecipe> previews = new IdentityHashMap<>();
        List<GTRecipe> additions = new ArrayList<>();
        applied.forEach((recipe, state) -> {
            if (state.map != map || entry(map, state.key) != null) return;
            GTRecipe restored = RecipeNeiPreview.copy(recipe, state.original);
            state.conditions.forEach((condition, value) -> condition.apply(restored, value));
            previews.put(recipe, restored);
        });
        custom.forEach((id, recipe) -> {
            if (recipe.getRecipeCategory().recipeMap == map && customDraft(map, id) == null) previews.put(recipe, null);
        });
        for (int i = 0; i < entries.func_74745_c(); i++) {
            NBTTagCompound stored = entries.func_150305_b(i);
            if (!map.unlocalizedName.equals(stored.func_74779_i("map"))) continue;
            try {
                if (stored.func_150297_b("custom", 8)) {
                    GTRecipe live = custom.get(UUID.fromString(stored.func_74779_i("custom")));
                    GTRecipe preview = savedDraft(stored, null).replacement(map, null);
                    if (live != null) previews.put(live, preview);
                    else if (category == preview.getRecipeCategory()) additions.add(preview);
                } else {
                    GTRecipe live = liveOriginal(map, stored.func_74775_l("base"));
                    RecipeDraft saved = savedDraft(stored, live);
                    GTRecipe preview = RecipeNeiPreview.copy(live, saved.replacement(map, live));
                    AppliedRecipe active = applied.get(live);
                    if (active != null) active.conditions.forEach((condition, value) -> condition.apply(preview, value));
                    RecipeCondition.resolve(map, live, saved.conditions)
                        .forEach((condition, value) -> condition.apply(preview, value));
                    previews.put(live, preview);
                }
            } catch (RuntimeException failure) {
                LOG.warn("Could not show saved E-RUL recipe preview in {}: {}", map.unlocalizedName, failure.toString());
            }
        }
        return RecipeNeiPreview.overlay(rows, previews, additions);
    }

    private Collection<GTRecipe> assemblyNeiRecipes(RecipeCategory category, Collection<GTRecipe> rows) {
        if (category != RecipeMaps.assemblylineVisualRecipes.getDefaultRecipeCategory()) return rows;
        Map<GTRecipe, GTRecipe> previews = new IdentityHashMap<>();
        List<GTRecipe> additions = new ArrayList<>();
        Map<Object, NBTTagCompound> before = RecipeReloadReport.index(startupEntries, false);
        Map<Object, NBTTagCompound> after = RecipeReloadReport.index(entries, false);
        Map<Object, NBTTagCompound> union = new LinkedHashMap<>(before);
        union.putAll(after);
        union.forEach((id, row) -> {
            if (!category.recipeMap.unlocalizedName.equals(row.func_74779_i("map"))) return;
            NBTTagCompound saved = after.get(id);
            if (row.equals(before.get(id)) && row.equals(saved)) return;
            try {
                boolean custom = row.func_150297_b("custom", 8);
                RecipeAssemblyLine live = custom ? assemblyLine.customRecipe(UUID.fromString(row.func_74779_i("custom")))
                    : assemblyLine.liveRecipe(row.func_74775_l("base"));
                GTRecipe preview = null;
                if (saved != null) {
                    preview = assemblyLine.neiPreview(live, assemblyLine.savedDraft(saved, live));
                } else if (!custom) {
                    preview = assemblyLine.neiPreview(assemblyLine.originalNeiSource(live), null);
                }
                boolean replaced = false;
                if (live != null) {
                    List<ItemStack> sticks = assemblyLine.neiSticks(live);
                    for (GTRecipe original : rows) {
                        if (!assemblyLine.ownsNeiRow(sticks, original)) continue;
                        previews.put(original, replaced ? null : preview);
                        replaced = true;
                    }
                }
                if (!replaced && preview != null) additions.add(preview);
            } catch (RuntimeException failure) {
                LOG.warn("Could not show saved assembly-line recipe: {}", failure.toString());
            }
        });
        return RecipeNeiPreview.overlay(rows, previews, additions);
    }

    synchronized EyeOfHarmonyConditions.Settings neiEyeConditions(EyeOfHarmonyRecipe recipe) {
        if (!worldLoaded) return null;
        for (int i = 0; i < entries.func_74745_c(); i++) {
            NBTTagCompound row = entries.func_150305_b(i);
            if (!EyeOfHarmonyConditions.MAP.equals(row.func_74779_i("map"))
                || !EyeOfHarmonyConditions.key(recipe).equals(row.func_74775_l("base"))) continue;
            RecipeMap<?> map = RecipeMap.ALL_RECIPE_MAPS.get(EyeOfHarmonyConditions.MAP);
            try {
                GTRecipe preview = EyeOfHarmonyConditions.find(map, row.func_74775_l("base"));
                Map<RecipeCondition, Integer> values = new EnumMap<>(RecipeCondition.class);
                RecipeCondition.readTag(row.func_74775_l("draft"), values);
                return EyeOfHarmonyConditions.settings(preview, values);
            } catch (RuntimeException failure) {
                return null;
            }
        }
        return null;
    }

    private void checkPendingResearch(RecipeDraft draft, NBTTagCompound own) {
        for (int i = 0; i < entries.func_74745_c(); i++) {
            NBTTagCompound old = entries.func_150305_b(i);
            if (old == own || !RecipeMaps.assemblylineVisualRecipes.unlocalizedName.equals(old.func_74779_i("map"))) continue;
            RecipeDraft pending;
            try {
                pending = RecipeDraft.fromTag(old.func_74775_l("draft"));
            } catch (IllegalArgumentException invalid) {
                continue;
            }
            if (pending.research != null && !pending.itemOutputs.isEmpty()
                && draft.research.station == pending.research.station
                && draft.research.sameSample(pending.research.sample())
                && !ItemId.create(draft.itemOutputs.get(0)).equals(ItemId.create(pending.itemOutputs.get(0)))) {
                throw new IllegalArgumentException("该研究物品已用于另一条待生效的装配线配方");
            }
        }
    }

    private static boolean matchesCustom(RecipeMap<?> map, UUID id, NBTTagCompound entry) {
        return map.unlocalizedName.equals(entry.func_74779_i("map")) && id.toString().equals(entry.func_74779_i("custom"));
    }

    private GTRecipe prepareCustom(RecipeMap<?> map, GTRecipe own, RecipeDraft draft, UUID id, boolean checkPending) {
        if (!RecipeDraft.supportsMap(map) || map.getBackend().getProperties().specialSlotSensitive) {
            throw new IllegalArgumentException("这类机器的配方由专用逻辑处理");
        }
        GTRecipe candidate = draft.replacement(map, null);
        for (GTRecipe other : map.getAllRecipes()) {
            if (other == own || !other.mEnabled || other.mFakeRecipe) continue;
            if (conflicts(candidate, other)) throw new IllegalArgumentException("输入与此机器的现有配方冲突");
        }
        if (checkPending) checkCustomConflict(map, candidate, id);
        return candidate;
    }

    private void checkCustomConflict(RecipeMap<?> map, GTRecipe candidate, UUID own) {
        for (UUID otherId : customIds(map)) {
            if (otherId.equals(own)) continue;
            GTRecipe stored;
            try {
                RecipeDraft draft = customDraft(map, otherId);
                if (draft == null) continue;
                stored = draft.replacement(map, null);
            } catch (IllegalArgumentException invalid) {
                continue; // Stale entry; load() reports it.
            }
            if (conflicts(candidate, stored)) {
                throw new IllegalArgumentException("输入与已保存的自定义配方冲突");
            }
        }
    }

    private static boolean conflicts(GTRecipe first, GTRecipe second) {
        return second.isRecipeInputEqual(false, true, first.mFluidInputs, first.mInputs)
            && first.isRecipeInputEqual(false, true, second.mFluidInputs, second.mInputs);
    }

    private void write(NBTTagList updated) throws IOException {
        if (fileError != null) throw new IOException(fileError);
        NBTTagCompound data = new NBTTagCompound();
        data.func_74768_a("version", 1);
        data.func_74782_a("entries", updated);
        byte[] bytes = CompressedStreamTools.func_74798_a(data);
        if (bytes.length > MAX_NBT) throw new IOException("配方文件超过大小上限");
        // Verify the next launch can decode the same payload, including its NBT size limit.
        CompressedStreamTools.func_152457_a(bytes, new NBTSizeTracker(MAX_NBT));
        Path temp = Files.createTempFile(file.getParent(), "erul-recipes-", ".tmp");
        try {
            Files.write(temp, bytes);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private NBTTagCompound key(GTRecipe recipe) {
        AppliedRecipe state = applied.get(recipe);
        return state == null ? originalSnapshot(recipe) : state.key;
    }

    private NBTTagCompound originalSnapshot(GTRecipe recipe) {
        BioLabOutput before = bioLabOutputs.get(recipe);
        return before == null || before.key == null ? snapshot(recipe) : before.key;
    }

    private static NBTTagCompound snapshot(GTRecipe recipe) {
        NBTTagCompound key = new NBTTagCompound();
        key.func_74782_a("recipe", RecipeDraft.fromRecipe(recipe).toTag());
        key.func_74778_a("category", recipe.getRecipeCategory().unlocalizedName);
        key.func_74768_a("special", recipe.mSpecialValue);
        key.func_74757_a("nbt", recipe.isNBTSensitive);
        return key;
    }

    private NBTTagCompound entry(RecipeMap<?> map, NBTTagCompound key) {
        for (int i = 0; i < entries.func_74745_c(); i++) {
            NBTTagCompound entry = entries.func_150305_b(i);
            if (matches(map, key, entry)) return entry;
        }
        return null;
    }

    private static boolean matches(RecipeMap<?> map, NBTTagCompound key, NBTTagCompound entry) {
        return map.unlocalizedName.equals(entry.func_74779_i("map")) && key.equals(entry.func_74775_l("base"));
    }

    private GTRecipe findOriginal(RecipeMap<?> map, NBTTagCompound key) {
        RecipeMatch<GTRecipe> match = new RecipeMatch<>(key);
        NBTTagCompound fields = key.func_74775_l("recipe");
        for (GTRecipe recipe : map.getAllRecipes()) {
            AppliedRecipe state = applied.get(recipe);
            GTRecipe original = state == null ? recipe : state.original;
            if (original.mEUt != fields.func_74762_e("eut") || original.mSpecialValue != key.func_74762_e("special")
                || !RecipeDraft.supported(map, recipe) || custom.containsValue(recipe)) continue;
            match.consider(recipe, key(recipe));
        }
        GTRecipe result = match.result();
        if (applied.containsKey(result)) throw new IllegalStateException("原配方已被另一条记录修改");
        return result;
    }

    private static GTRecipe prepare(RecipeMap<?> map, GTRecipe original, RecipeDraft draft) {
        RecipeCondition.resolve(map, original, draft.conditions);
        GTRecipe replacement = draft.replacement(map, original);
        if (inputsChanged(original, draft) && map.findRecipeQuery().items(replacement.mInputs).fluids(replacement.mFluidInputs)
            .caching(false).findAll().anyMatch(recipe -> recipe != original)) {
            throw new IllegalArgumentException("新输入与这台机器的其他配方冲突");
        }
        return replacement;
    }

    private static boolean inputsChanged(GTRecipe original, RecipeDraft draft) {
        NBTTagCompound before = RecipeDraft.fromRecipe(original).toTag();
        NBTTagCompound after = draft.toTag();
        return !before.func_74781_a("itemInputs").equals(after.func_74781_a("itemInputs"))
            || !before.func_74781_a("fluidInputs").equals(after.func_74781_a("fluidInputs"));
    }

    private static AppliedRecipe update(RecipeMap<?> map, GTRecipe recipe, GTRecipe fields,
        Map<RecipeCondition, Integer> conditions, NBTTagCompound key) {
        // GTRecipe copies drop metadata, category and NEI text. Keep the registered object.
        GTRecipe previous = recipe.copyShallow();
        Map<RecipeCondition, Integer> previousConditions = new EnumMap<>(RecipeCondition.class);
        conditions.keySet().forEach(condition -> previousConditions.put(condition, condition.read(recipe)));
        try {
            map.getBackend().removeRecipe(recipe);
            copyFields(fields, recipe);
            conditions.forEach((condition, value) -> condition.apply(recipe, value));
            register(map, recipe);
        } catch (RuntimeException failure) {
            if (map.getAllRecipes().contains(recipe)) map.getBackend().removeRecipe(recipe);
            copyFields(previous, recipe);
            previousConditions.forEach((condition, value) -> condition.apply(recipe, value));
            register(map, recipe);
            throw failure;
        }
        return new AppliedRecipe(map, previous, key, previousConditions);
    }

    private static void copyFields(GTRecipe source, GTRecipe target) {
        ((RecipeInputUpdate) target).erul$replaceInputs(source.mInputs);
        target.setOutputs(source.mOutputs);
        target.setFluidInputs(source.mFluidInputs).setFluidOutputs(source.mFluidOutputs);
        target.setInputChances(source.mInputChances).setOutputChances(source.mOutputChances);
        target.mFluidInputChances = source.mFluidInputChances;
        target.mFluidOutputChances = source.mFluidOutputChances;
        target.setDuration(source.mDuration).setEUt(source.mEUt);
    }

    private static void register(RecipeMap<?> map, GTRecipe recipe) {
        int ticks = recipe.mDuration;
        try {
            map.getBackend().compileRecipe(recipe);
        } finally {
            // GT Never Reset scales duration on registration. Overrides already contain the final ticks.
            recipe.setDuration(ticks);
        }
    }

    private static final class AppliedRecipe {
        final RecipeMap<?> map;
        final GTRecipe original;
        final NBTTagCompound key;
        final Map<RecipeCondition, Integer> conditions;

        AppliedRecipe(RecipeMap<?> map, GTRecipe original, NBTTagCompound key, Map<RecipeCondition, Integer> conditions) {
            this.map = map;
            this.original = original;
            this.key = key;
            this.conditions = conditions;
        }
    }
}
