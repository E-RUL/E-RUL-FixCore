package com.erul.fixcore.editor;

import gregtech.api.enums.GTValues;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.util.AssemblyLineUtils;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTRecipe.GTRecipe_WithAlt;
import gregtech.api.util.GTRecipe.RecipeAssemblyLine;
import gregtech.api.util.GTRecipeConstants;
import gregtech.api.util.GTUtility;
import gregtech.api.util.GTUtility.ItemId;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidStack;
import tectech.recipe.TecTechRecipeMaps;
import tectech.recipe.TecTechRecipeMaps.TTResearchStationALRecipe;
import tectech.recipe.TTRecipeAdder;

/** Edits the real assembly-line definitions used by GT and machines that share the same pool. */
final class AssemblyLineOverrides {
    static final String MATRIX_MAP = "mt.recipe.assfactory.assemblyline";
    private final Map<RecipeAssemblyLine, Change> applied = new IdentityHashMap<>();
    private final Map<UUID, Change> custom = new LinkedHashMap<>();
    private Map<Object, GTRecipe> matrixBaseline;

    static boolean supported(RecipeAssemblyLine recipe) {
        return recipe != null && recipe.mInputs != null && recipe.mInputs.length > 0
            && recipe.mOutput != null && RecipeDraft.validItems(recipe.mInputs)
            && RecipeDraft.validItems(new ItemStack[] { recipe.mOutput })
            && RecipeDraft.noGaps(recipe.mInputs) && RecipeDraft.noGaps(recipe.mFluidInputs);
    }

    NBTTagCompound key(RecipeAssemblyLine recipe) {
        Change change = applied.get(recipe);
        return change == null ? snapshot(recipe) : change.key;
    }

    RecipeAssemblyLine find(NBTTagCompound key) {
        RecipeMatch<RecipeAssemblyLine> match = new RecipeMatch<>(key);
        int eut = key.func_74775_l("recipe").func_74762_e("eut");
        for (RecipeAssemblyLine recipe : RecipeAssemblyLine.sAssemblylineRecipes) {
            Change state = applied.get(recipe);
            if ((state == null ? recipe.mEUt : state.eut) != eut || !supported(recipe) || isCustom(recipe)) continue;
            match.consider(recipe, key(recipe));
        }
        RecipeAssemblyLine result = match.result();
        if (applied.containsKey(result)) throw new IllegalStateException("原装配线配方已被另一条记录修改");
        return result;
    }

    RecipeDraft savedDraft(NBTTagCompound entry, RecipeAssemblyLine recipe) {
        RecipeDraft draft = RecipeDraft.fromTag(entry.func_74775_l("draft"));
        if (recipe != null && entry.func_150297_b("base", 10)) {
            Change change = applied.get(recipe);
            draft.inheritDuration(entry.func_74775_l("base"), change == null ? recipe.mDuration : change.ticks);
        }
        return draft;
    }

    RecipeAssemblyLine liveRecipe(NBTTagCompound key) {
        for (Change change : applied.values()) {
            if (change.key.equals(key)) return change.recipe;
        }
        return find(key);
    }

    private static NBTTagCompound snapshot(RecipeAssemblyLine recipe) {
        NBTTagCompound key = new NBTTagCompound();
        key.func_74768_a("hash", recipe.getPersistentHash());
        key.func_74782_a("recipe", RecipeDraft.fromAssemblyLine(recipe).toTag());
        return key;
    }

    void validate(RecipeAssemblyLine recipe, NBTTagCompound key, RecipeDraft draft) {
        if (!applied.containsKey(recipe) && find(key) != recipe) {
            throw new IllegalStateException("原装配线配方已更新，请重新选择");
        }
        GTRecipe fields = prepare(draft);
        validateResearch(recipe, fields.mOutputs[0], draft.research);
    }

    AssemblyResearch research(RecipeAssemblyLine recipe) {
        return AssemblyResearch.from(recipe, AssemblyResearch.stationFor(recipe));
    }

    private static void validateResearch(RecipeAssemblyLine recipe, ItemStack output, AssemblyResearch research) {
        if (research == null) return; // Stored overrides from before research editing use the original research.
        research.validate();
        TTResearchStationALRecipe station = recipe == null ? null : AssemblyResearch.stationFor(recipe);
        if (recipe != null) {
            if (research.station != (station != null)) {
                throw new IllegalArgumentException("已有配方需沿用原研究方式");
            }
            ItemStack previous = station != null ? station.mResearchItem : recipe.mResearchItem;
            if (research.sameSample(previous) && ItemId.create(output).equals(ItemId.create(recipe.mOutput))) return;
        }
        Iterable<? extends RecipeAssemblyLine> pool = research.station ? TecTechRecipeMaps.researchableALRecipeList
            : RecipeAssemblyLine.sAssemblylineRecipes;
        for (RecipeAssemblyLine other : pool) {
            if (other != recipe && other != station && other.mOutput != null && research.sameSample(other.mResearchItem)
                && !ItemId.create(output).equals(ItemId.create(other.mOutput))) {
                throw new IllegalArgumentException("该研究物品已用于另一种产物，请更换研究物品");
            }
        }
    }

    void validateCustom(UUID id, RecipeDraft draft) {
        if (draft.research == null) throw new IllegalArgumentException("新建装配线配方需要填写研究条件");
        GTRecipe fields = prepare(draft);
        Change previous = custom.get(id);
        if (previous != null && (previous.station != null) != draft.research.station) {
            throw new IllegalArgumentException("已注册的配方需沿用原研究方式");
        }
        validateResearch(previous == null ? null : previous.recipe, fields.mOutputs[0], draft.research);
    }

    boolean isCustom(RecipeAssemblyLine recipe) {
        return custom.values().stream().anyMatch(change -> change.recipe == recipe);
    }

    RecipeAssemblyLine customRecipe(UUID id) {
        Change change = custom.get(id);
        return change == null ? null : change.recipe;
    }

    RecipeAssemblyLine preview(RecipeAssemblyLine original, RecipeDraft value) {
        GTRecipe fields = prepare(value);
        ItemStack[][] alternatives = original == null ? new ItemStack[fields.mInputs.length][]
            : updateAlternatives(original, fields.mInputs);
        return new RecipeAssemblyLine(null, 0, 0, fields.mInputs, fields.mFluidInputs, fields.mOutputs[0],
            fields.mDuration, fields.mEUt, alternatives);
    }

    GTRecipe neiPreview(RecipeAssemblyLine source, RecipeDraft draft) {
        RecipeAssemblyLine visual = draft == null ? source : preview(source, draft);
        if (draft != null && draft.research != null) {
            AssemblyResearch research = draft.research;
            visual.mResearchItem = research.sample();
            visual.mResearchTime = research.station
                ? Math.max(1, GTUtility.safeInt(research.computation / research.computationRate)) : research.ticks;
            visual.mResearchVoltage = research.voltage;
        }
        ItemStack[] outputs = { visual.mOutput };
        ItemStack[] stick = { visual.newDataStickForNEI("Reads Research result", 0) };
        GTRecipe result = new GTRecipe_WithAlt(false, visual.mInputs, outputs, stick, null, null, null, null,
            visual.mFluidInputs, null, visual.mDuration, visual.mEUt, 0, visual.mOreDictAlt, null);
        result.mFakeRecipe = true;
        result.setRecipeCategory(RecipeMaps.assemblylineVisualRecipes.getDefaultRecipeCategory());
        return result;
    }

    boolean ownsNeiRow(List<ItemStack> sticks, GTRecipe row) {
        Object special = row.mSpecialItems;
        if (special instanceof ItemStack) return sticks.stream().anyMatch(stack -> stack == special);
        return special instanceof ItemStack[] && Arrays.stream((ItemStack[]) special)
            .anyMatch(stack -> sticks.stream().anyMatch(owned -> owned == stack));
    }

    List<ItemStack> neiSticks(RecipeAssemblyLine source) { return displaySticks(source); }

    RecipeAssemblyLine originalNeiSource(RecipeAssemblyLine source) {
        Change change = applied.get(source);
        if (change == null) return source;
        return new RecipeAssemblyLine(change.researchItem, change.researchTime, change.researchVoltage,
            change.inputs, change.fluids, change.output, change.ticks, change.eut, change.alternatives);
    }

    void applyCustom(UUID id, RecipeDraft draft) {
        if (custom.containsKey(id)) throw new IllegalArgumentException("自定义装配线配方 ID 重复");
        validateCustom(id, draft);
        GTRecipe fields = prepare(draft);
        AssemblyResearch research = draft.research;
        ItemStack output = fields.mOutputs[0];
        // Initialize the native lookup before adding a definition to its source list.
        AssemblyLineUtils.findALRecipeByOutput(output);
        int before = RecipeAssemblyLine.sAssemblylineRecipes.size();
        Change added = null;
        try {
            if (research.station) {
                TTRecipeAdder.addResearchableAssemblylineRecipeLong(research.sample(), research.computation,
                    research.computationRate, research.voltage, research.amperage, fields.mInputs,
                    fields.mFluidInputs, output, fields.mDuration, fields.mEUt);
            } else {
                registerScannerRecipe(fields, research);
            }
            if (RecipeAssemblyLine.sAssemblylineRecipes.size() != before + 1) {
                throw new IllegalStateException("机器拒绝注册自定义装配线配方");
            }
            RecipeAssemblyLine recipe = RecipeAssemblyLine.sAssemblylineRecipes.get(before);
            added = new Change(recipe, null);
            if (research.station != (added.station != null)) throw new IllegalStateException("研究条件未注册");
            AssemblyLineUtils.findALRecipeByOutput(recipe.mOutput).add(recipe);
            recipe.mDuration = fields.mDuration;
            recipe.mEUt = fields.mEUt;
            added.applyResearch(research);
            added.refreshVisuals(research);
            custom.put(id, added);
        } catch (RuntimeException failure) {
            if (added != null) added.remove();
            while (RecipeAssemblyLine.sAssemblylineRecipes.size() > before) {
                new Change(RecipeAssemblyLine.sAssemblylineRecipes.get(before), null).remove();
            }
            throw failure;
        }
    }

    private static void registerScannerRecipe(GTRecipe fields, AssemblyResearch research) {
        // The stock content builder requires four input items and a fluid. The machine
        // can run recipes with fewer inputs, so register the same runtime and NEI definitions directly.
        RecipeAssemblyLine recipe = new RecipeAssemblyLine(research.sample(), research.ticks, research.voltage,
            fields.mInputs, fields.mFluidInputs, fields.mOutputs[0], fields.mDuration, fields.mEUt);
        RecipeAssemblyLine.sAssemblylineRecipes.add(recipe);
        GTValues.RA.stdBuilder().itemInputs(research.sample()).itemOutputs(fields.mOutputs)
            .special(recipe.newDataStickForNEI("Writes Research result", 1))
            .duration(research.ticks).eut(research.voltage).specialValue(-201).ignoreCollision().fake()
            .addTo(RecipeMaps.scannerFakeRecipes);
        RecipeMaps.assemblylineVisualRecipes.addFakeRecipe(false, fields.mInputs, fields.mOutputs,
            new ItemStack[] { recipe.newDataStickForNEI("Reads Research result", 0) }, fields.mFluidInputs,
            null, fields.mDuration, fields.mEUt, 0, recipe.mOreDictAlt, null, false);
    }

    private static GTRecipe prepare(RecipeDraft draft) {
        if (!draft.inputChances.isEmpty() || !draft.outputChances.isEmpty() || !draft.fluidOutputChances.isEmpty()) {
            throw new IllegalArgumentException("普通装配线没有物品概率消耗或产出字段");
        }
        if (!RecipeDraft.noGaps(draft.itemInputs.toArray()) || !RecipeDraft.noGaps(draft.fluidInputs.toArray())) {
            throw new IllegalArgumentException("装配线输入槽之间不能留空");
        }
        return draft.replacement(RecipeMaps.assemblylineVisualRecipes, null);
    }

    void apply(NBTTagCompound key, RecipeDraft draft) {
        RecipeAssemblyLine recipe = find(key);
        draft.inheritDuration(key, recipe.mDuration);
        GTRecipe fields = prepare(draft);
        validateResearch(recipe, fields.mOutputs[0], draft.research);
        Change change = new Change(recipe, key);
        ItemStack[][] alternatives = updateAlternatives(recipe, fields.mInputs);
        try {
            replace(recipe, fields.mInputs, fields.mFluidInputs, fields.mOutputs[0], fields.mDuration, fields.mEUt,
                alternatives);
            change.applyResearch(draft.research);
            change.refreshVisuals(draft.research);
        } catch (RuntimeException failure) {
            change.restore();
            throw failure;
        }
        applied.put(recipe, change);
    }

    boolean hasChanges() { return !applied.isEmpty() || !custom.isEmpty(); }

    int restore() {
        int count = applied.size() + custom.size();
        AssemblyLineProjection.MEGA.restore();
        AssemblyLineProjection.DEEP_SEIKO.restore();
        for (Change change : custom.values()) change.remove();
        custom.clear();
        for (Change change : applied.values()) change.restore();
        applied.clear();
        if (matrixBaseline != null) {
            refreshMatrix(new LinkedHashMap<>());
            matrixBaseline = null;
        }
        return count;
    }

    void refreshProjections() {
        Map<RecipeAssemblyLine, Integer> definitions = new LinkedHashMap<>();
        Map<GTRecipe, Integer> visuals = new LinkedHashMap<>();
        for (Change change : applied.values()) collectSources(change, definitions, visuals);
        for (Change change : custom.values()) collectSources(change, definitions, visuals);
        refreshMatrix(definitions);
        AssemblyLineProjection.MEGA.refresh(definitions);
        AssemblyLineProjection.DEEP_SEIKO.refresh(visuals);
    }

    private static void collectSources(Change change, Map<RecipeAssemblyLine, Integer> definitions,
        Map<GTRecipe, Integer> visuals) {
        definitions.put(change.recipe, change.recipe.mDuration);
        for (Visual visual : change.visuals) {
            if (visual.map == RecipeMaps.assemblylineVisualRecipes) {
                visuals.put(visual.recipe, change.recipe.mDuration);
            }
        }
    }

    private void refreshMatrix(Map<RecipeAssemblyLine, Integer> definitions) {
        RecipeMap<?> matrix = RecipeMap.ALL_RECIPE_MAPS.get(MATRIX_MAP);
        if (matrix == null) return;
        if (matrixBaseline == null) {
            matrixBaseline = new IdentityHashMap<>();
            for (GTRecipe page : matrix.getAllRecipes()) matrixBaseline.put(page.mSpecialItems, page);
        }
        try {
            Class.forName("com.MessTech.common.recipe.MTRecipeMaps")
                .getMethod("populateAssFactoryAssemblyLineRecipes").invoke(null);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("无法重建全能原初装配矩阵的配方展示和电路选择", failure);
        }
        // The matrix builder goes through GT Never Reset's duration scaling again.
        Map<ItemStack, Integer> ticksByStick = new IdentityHashMap<>();
        definitions.forEach((recipe, ticks) -> {
            for (ItemStack stick : displaySticks(recipe)) ticksByStick.put(stick, ticks);
        });
        for (GTRecipe display : matrix.getAllRecipes()) {
            GTRecipe previous = matrixBaseline.get(display.mSpecialItems);
            Integer ticks = ticksByStick.get(display.mSpecialItems);
            if (previous != null) {
                AssemblyLineProjection.copyAttribution(previous, display);
                if (ticks == null) ticks = previous.mDuration;
            }
            if (ticks != null) display.setDuration(ticks);
        }
    }

    private static ItemStack[][] updateAlternatives(RecipeAssemblyLine recipe, ItemStack[] inputs) {
        ItemStack[][] result = new ItemStack[inputs.length][];
        if (recipe.mOreDictAlt == null) return result;
        for (int i = 0; i < Math.min(inputs.length, recipe.mOreDictAlt.length); i++) {
            ItemStack[] options = recipe.mOreDictAlt[i];
            if (options == null || i >= recipe.mInputs.length || recipe.mInputs[i] == null
                || !ItemId.create(inputs[i]).equals(ItemId.create(recipe.mInputs[i]))) continue;
            int amount = inputs[i].field_77994_a;
            if (amount == recipe.mInputs[i].field_77994_a) {
                result[i] = options;
            } else {
                result[i] = Arrays.stream(options).filter(stack -> stack != null).map(stack -> {
                    ItemStack copy = stack.func_77946_l();
                    copy.field_77994_a = amount;
                    return copy;
                }).toArray(ItemStack[]::new);
            }
        }
        return result;
    }

    private static void replace(RecipeAssemblyLine recipe, ItemStack[] inputs, FluidStack[] fluids, ItemStack output,
        int ticks, int eut, ItemStack[][] alternatives) {
        ItemStack previous = recipe.mOutput;
        boolean reindex = !ItemId.create(previous).equals(ItemId.create(output));
        // The native lookup returns a live collection backed by its output multimap.
        if (reindex) AssemblyLineUtils.findALRecipeByOutput(previous).remove(recipe);
        recipe.mInputs = inputs;
        recipe.mFluidInputs = fluids;
        recipe.mOutput = output;
        recipe.mDuration = ticks;
        recipe.mEUt = eut;
        recipe.mOreDictAlt = alternatives;
        if (reindex) AssemblyLineUtils.findALRecipeByOutput(output).add(recipe);
    }

    @SuppressWarnings("unchecked")
    private static List<ItemStack> displaySticks(RecipeAssemblyLine recipe) {
        try {
            Field field = RecipeAssemblyLine.class.getDeclaredField("dataSticksForNEI");
            field.setAccessible(true);
            return (List<ItemStack>) field.get(recipe);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("无法关联装配线的 NEI 展示配方", failure);
        }
    }

    private static final class Change {
        final RecipeAssemblyLine recipe;
        final NBTTagCompound key;
        final ItemStack[] inputs;
        final FluidStack[] fluids;
        final ItemStack output;
        final int ticks;
        final int eut;
        final ItemStack[][] alternatives;
        final List<ItemStack> sticks;
        final TTResearchStationALRecipe station;
        final AssemblyResearch research;
        final ItemStack researchItem;
        final int researchTime;
        final int researchVoltage;
        final int stationResearchTime;
        final List<Visual> visuals = new ArrayList<>();

        Change(RecipeAssemblyLine recipe, NBTTagCompound key) {
            this.recipe = recipe;
            this.key = key;
            inputs = recipe.mInputs;
            fluids = recipe.mFluidInputs;
            output = recipe.mOutput;
            ticks = recipe.mDuration;
            eut = recipe.mEUt;
            alternatives = recipe.mOreDictAlt;
            station = AssemblyResearch.stationFor(recipe);
            research = AssemblyResearch.from(recipe, station);
            researchItem = recipe.mResearchItem;
            researchTime = recipe.mResearchTime;
            researchVoltage = recipe.mResearchVoltage;
            stationResearchTime = station == null ? 0 : station.mResearchTime;
            sticks = displaySticks(recipe);
            collectVisuals(RecipeMaps.assemblylineVisualRecipes);
            collectVisuals(RecipeMaps.scannerFakeRecipes);
            collectVisuals(RecipeMaps.quantumComputerFakeRecipes);
            collectVisuals(TecTechRecipeMaps.researchStationFakeRecipes);
        }

        private void collectVisuals(RecipeMap<?> map) {
            for (GTRecipe visual : map.getAllRecipes()) {
                Object special = visual.mSpecialItems;
                if (special instanceof ItemStack && sticks.stream().anyMatch(stack -> stack == special)
                    || special instanceof ItemStack[] && Arrays.stream((ItemStack[]) special)
                        .anyMatch(value -> sticks.stream().anyMatch(stack -> stack == value))) {
                    visuals.add(new Visual(map, visual));
                }
            }
        }

        void applyResearch(AssemblyResearch updated) {
            if (station == null) {
                if (updated == null) return;
                recipe.mResearchItem = updated.sample().func_77946_l();
                recipe.mResearchTime = updated.ticks;
                recipe.mResearchVoltage = updated.voltage;
                return;
            }
            station.mOutput = recipe.mOutput;
            station.mInputs = recipe.mInputs;
            station.mFluidInputs = recipe.mFluidInputs;
            station.mOreDictAlt = recipe.mOreDictAlt;
            if (updated == null) return;
            station.mResearchItem = updated.sample().func_77946_l();
            station.mComputation = updated.computation;
            station.mComputationRequiredPerSec = updated.computationRate;
            station.mAmperage = updated.amperage;
            station.mEUt = updated.voltage;
            station.mResearchTime = Math.max(1, GTUtility.safeInt(updated.computation / updated.computationRate));
            recipe.mResearchTime = station.mResearchTime;
        }

        void refreshVisuals(AssemblyResearch updated) {
            refreshSticks();
            boolean fluidChanged = !Arrays.equals(fluids, recipe.mFluidInputs);
            for (int i = 0; !fluidChanged && fluids != null && i < fluids.length; i++) {
                fluidChanged = fluids[i] != null && fluids[i].amount != recipe.mFluidInputs[i].amount;
            }
            for (Visual visual : visuals) visual.apply(recipe, fluidChanged, updated);
        }

        private void refreshSticks() {
            for (ItemStack stack : sticks) AssemblyLineUtils.setAssemblyLineRecipeOnDataStick(stack, recipe, false);
        }

        void restore() {
            replace(recipe, inputs, fluids, output, ticks, eut, alternatives);
            if (station != null) {
                applyResearch(research);
                station.mResearchTime = stationResearchTime;
            }
            recipe.mResearchItem = researchItem;
            recipe.mResearchTime = researchTime;
            recipe.mResearchVoltage = researchVoltage;
            refreshSticks();
            for (Visual visual : visuals) visual.restore();
        }

        void remove() {
            RecipeAssemblyLine.sAssemblylineRecipes.remove(recipe);
            AssemblyLineUtils.findALRecipeByOutput(recipe.mOutput).remove(recipe);
            if (station != null) TecTechRecipeMaps.researchableALRecipeList.remove(station);
            for (Visual visual : visuals) {
                visual.recipe.mEnabled = false;
                visual.map.getBackend().removeRecipe(visual.recipe);
            }
        }
    }

    private static final class Visual {
        final RecipeMap<?> map;
        final GTRecipe recipe;
        final GTRecipe original;
        final ItemStack[][] itemAlternatives;
        final Long stationMetadata;

        Visual(RecipeMap<?> map, GTRecipe recipe) {
            this.map = map;
            this.recipe = recipe;
            original = recipe.copyShallow();
            itemAlternatives = recipe instanceof GTRecipe_WithAlt ? ((GTRecipe_WithAlt) recipe).mOreDictAlt : null;
            stationMetadata = map == TecTechRecipeMaps.researchStationFakeRecipes
                ? recipe.getMetadata(GTRecipeConstants.RESEARCH_STATION_DATA) : null;
        }

        void apply(RecipeAssemblyLine source, boolean fluidChanged, AssemblyResearch research) {
            ItemStack[] outputs = { source.mOutput };
            if (map == RecipeMaps.assemblylineVisualRecipes) {
                rewrite(source.mInputs, outputs, source.mFluidInputs, source.mDuration, source.mEUt,
                    source.mOreDictAlt, fluidChanged ? null : original.mAltFluidInputs);
            } else if (research != null && map == RecipeMaps.scannerFakeRecipes && !research.station) {
                rewrite(new ItemStack[] { research.sample() }, outputs, original.mFluidInputs, research.ticks,
                    research.voltage, itemAlternatives, original.mAltFluidInputs);
            } else if (research != null && stationMetadata != null && research.station) {
                recipe.getMetadataStorage().store(GTRecipeConstants.RESEARCH_STATION_DATA, research.stationMetadata());
                rewrite(new ItemStack[] { research.sample() }, outputs, original.mFluidInputs,
                    GTUtility.safeInt(research.computation), research.voltage, itemAlternatives, original.mAltFluidInputs);
            } else {
                rewrite(original.mInputs, outputs, original.mFluidInputs, original.mDuration, original.mEUt,
                    itemAlternatives, original.mAltFluidInputs);
            }
        }

        void restore() {
            if (stationMetadata != null) {
                recipe.getMetadataStorage().store(GTRecipeConstants.RESEARCH_STATION_DATA, stationMetadata);
            }
            rewrite(original.mInputs, original.mOutputs, original.mFluidInputs, original.mDuration, original.mEUt,
                itemAlternatives, original.mAltFluidInputs);
        }

        private void rewrite(ItemStack[] inputs, ItemStack[] outputs, FluidStack[] fluids, int ticks, int eut,
            ItemStack[][] alternatives, FluidStack[][] fluidAlternatives) {
            map.getBackend().removeRecipe(recipe);
            ((RecipeInputUpdate) recipe).erul$replaceInputs(inputs);
            recipe.setOutputs(outputs).setFluidInputs(fluids).setDuration(ticks).setEUt(eut);
            recipe.mAltFluidInputs = fluidAlternatives;
            if (recipe instanceof GTRecipe_WithAlt) ((GTRecipe_WithAlt) recipe).mOreDictAlt = alternatives;
            try {
                map.getBackend().compileRecipe(recipe);
            } finally {
                recipe.setDuration(ticks);
            }
        }
    }
}
