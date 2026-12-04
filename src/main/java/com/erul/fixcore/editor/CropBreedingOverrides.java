package com.erul.fixcore.editor;

import com.gtnewhorizon.cropsnh.api.IBreedingRequirement;
import com.gtnewhorizon.cropsnh.api.ICropCard;
import com.gtnewhorizon.cropsnh.api.ICropMutation;
import com.gtnewhorizon.cropsnh.api.IMachineBreedingRequirement;
import com.gtnewhorizon.cropsnh.farming.SeedStats;
import com.gtnewhorizon.cropsnh.farming.mutation.CropMutation;
import com.gtnewhorizon.cropsnh.farming.registries.CropRegistry;
import com.gtnewhorizon.cropsnh.farming.registries.MutationRegistry;
import com.gtnewhorizon.cropsnh.farming.requirements.breeding.MachineBreedingCatalystRequirement;
import com.gtnewhorizon.cropsnh.farming.requirements.breeding.MachineOnlyBreedingRequirement;
import com.gtnewhorizon.cropsnh.loaders.gtrecipes.CropBreederFakeRecipeLoader;
import com.gtnewhorizon.cropsnh.recipes.CropsNHGTRecipeMaps;
import com.gtnewhorizon.cropsnh.recipes.backends.CropBreederBackend;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.util.GTRecipe;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/** Edits deterministic, machine-only CropsNH mutations while leaving the world mutation registry intact. */
public final class CropBreedingOverrides {
    static final String MAP = "cropsnh.recipes.cropBreeder";
    private static volatile Map<ICropMutation, ICropMutation> active = Collections.emptyMap();
    private static List<GTRecipe> originalNei;

    private CropBreedingOverrides() {}

    static ICropMutation mutation(GTRecipe preview) {
        return preview.getMetadata(CropsNHGTRecipeMaps.CROPSNH_CROP_MUTATION_METADATAKEY);
    }

    static Map<ICropMutation, GTRecipe> previews(Collection<GTRecipe> recipes) {
        Map<ICropMutation, GTRecipe> result = new LinkedHashMap<>();
        for (GTRecipe preview : recipes) {
            ICropMutation mutation = mutation(preview);
            if (mutation != null) result.putIfAbsent(original(mutation), preview);
        }
        return result;
    }

    static boolean editable(ICropMutation mutation) {
        return mutation != null && mutation.getClass() == CropMutation.class && mutation.getParentCount() <= 4
            && mutation.getParentCount() >= 2 && mutation.getRequirements().stream()
                .anyMatch(MachineOnlyBreedingRequirement.class::isInstance);
    }

    private static ICropMutation original(ICropMutation mutation) {
        for (Map.Entry<ICropMutation, ICropMutation> entry : active.entrySet()) {
            if (entry.getValue() == mutation) return entry.getKey();
        }
        return mutation;
    }

    static RecipeDraft draft(GTRecipe preview, ICropMutation original) {
        RecipeDraft draft = RecipeDraft.fromRecipe(preview);
        ICropMutation mutation = original;
        draft.eut = mutation.getBreedingMachineRecipeEUt();
        draft.ticks = mutation.getBreedingMachineRecipeDuration();
        draft.itemInputs.clear();
        for (ICropCard parent : mutation.getParents()) draft.itemInputs.add(parent.getSeedItem(SeedStats.DEFAULT_ANALYZED));
        List<List<ItemStack>> catalysts = mutation.getBreedingMachineCatalystsForNEI(true);
        for (List<ItemStack> variants : catalysts) draft.itemInputs.add(variants.get(0).func_77946_l());
        draft.breeding = new Breeding(original.getParentCount(), catalysts);
        return draft;
    }

    static ItemStack parentSeed(ItemStack stack) {
        ICropCard crop = CropRegistry.instance.get(stack, true);
        return crop == null ? null : crop.getSeedItem(SeedStats.DEFAULT_ANALYZED);
    }

    static int inputSlots(RecipeDraft draft) { return Math.max(6, draft.itemInputs.size()); }

    static void addCatalystTooltip(RecipeDraft draft, int index, List<String> tip) {
        int slot = index - draft.breeding.parents;
        List<List<ItemStack>> catalysts = draft.breeding.catalysts;
        if (slot >= 0 && slot < catalysts.size() && catalysts.get(slot).size() > 1
            && ItemStack.func_77989_b(draft.itemInputs.get(index), catalysts.get(slot).get(0))) {
            tip.add("原规则接受 " + catalysts.get(slot).size() + " 种替代物");
        }
    }

    static NBTTagCompound key(ICropMutation mutation) {
        NBTTagCompound key = new NBTTagCompound();
        key.func_74778_a("output", mutation.getOutput().getId());
        key.func_74778_a("parents", mutation.getParents().stream().map(ICropCard::getId).sorted()
            .collect(Collectors.joining("\n")));
        key.func_74778_a("requirements", mutation.getRequirements().stream()
            .map(CropBreedingOverrides::requirementKey).sorted()
            .collect(Collectors.joining("\n")));
        return key;
    }

    private static String requirementKey(IBreedingRequirement requirement) {
        String description = Objects.toString(requirement.getDescriptionForMutationDump(), "");
        if (requirement instanceof MachineBreedingCatalystRequirement && description.startsWith("MachineCatalyst(")
            && description.endsWith(")")) {
            description = Arrays.stream(description.substring(16, description.length() - 1).split(" \\| "))
                .sorted().collect(Collectors.joining(" | "));
        }
        return requirement.getClass().getName() + "=" + description;
    }

    static ICropMutation locate(NBTTagCompound key) {
        ICropMutation found = null;
        ICropCard output = CropRegistry.instance.get(key.func_74779_i("output"));
        if (output != null) {
            Collection<ICropMutation> rules = MutationRegistry.instance.getDeterministicMutationsForCrop(output);
            if (rules != null) for (ICropMutation mutation : rules) {
                if (!editable(mutation) || !key(mutation).equals(key)) continue;
                if (found != null) throw new IllegalArgumentException("找到多条相同的机械杂交规则");
                found = mutation;
            }
        }
        if (found == null) throw new IllegalArgumentException("找不到原机械杂交规则");
        return found;
    }

    static NBTTagCompound changes(ICropMutation original, RecipeDraft draft) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.func_74768_a("ticks", draft.ticks);
        tag.func_74768_a("eut", draft.eut);
        NBTTagList parents = new NBTTagList();
        for (int i = 0; i < draft.breeding.parents; i++) {
            ItemStack seed = draft.itemInputs.get(i);
            ICropCard crop = seed == null ? null : CropRegistry.instance.get(seed, true);
            if (crop == null) throw new IllegalArgumentException("亲本槽需要 CropsNH 种子");
            NBTTagCompound row = new NBTTagCompound();
            row.func_74778_a("crop", crop.getId());
            parents.func_74742_a(row);
        }
        tag.func_74782_a("parents", parents);
        NBTTagList edits = new NBTTagList();
        List<List<ItemStack>> originalCatalysts = original.getBreedingMachineCatalystsForNEI(true);
        for (int slot = 0; slot < Math.max(originalCatalysts.size(), draft.itemInputs.size() - draft.breeding.parents);
            slot++) {
            int index = slot + draft.breeding.parents;
            ItemStack item = index < draft.itemInputs.size() ? draft.itemInputs.get(index) : null;
            ItemStack base = slot < originalCatalysts.size() ? originalCatalysts.get(slot).get(0) : null;
            if (ItemStack.func_77989_b(item, base)) continue;
            NBTTagCompound edit = new NBTTagCompound();
            edit.func_74768_a("slot", slot);
            if (item != null) edit.func_74782_a("item", RecipeDraft.writeItems(Collections.singletonList(item)));
            edits.func_74742_a(edit);
        }
        tag.func_74782_a("catalysts", edits);
        return tag;
    }

    static void readChanges(RecipeDraft draft, NBTTagCompound tag) {
        draft.eut = tag.func_74762_e("eut");
        draft.ticks = tag.func_74762_e("ticks");
        NBTTagList parents = tag.func_150295_c("parents", 10);
        for (int i = 0; i < parents.func_74745_c(); i++) {
            ICropCard crop = CropRegistry.instance.get(parents.func_150305_b(i).func_74779_i("crop"));
            if (crop == null) throw new IllegalArgumentException("找不到保存的亲本种子");
            draft.itemInputs.set(i, crop.getSeedItem(SeedStats.DEFAULT_ANALYZED));
        }
        NBTTagList catalysts = tag.func_150295_c("catalysts", 10);
        for (int i = 0; i < catalysts.func_74745_c(); i++) {
            NBTTagCompound row = catalysts.func_150305_b(i);
            int slot = draft.breeding.parents + row.func_74762_e("slot");
            List<ItemStack> items = new ArrayList<>();
            RecipeDraft.readItems(row.func_150295_c("item", 10), items);
            while (draft.itemInputs.size() <= slot) draft.itemInputs.add(null);
            draft.itemInputs.set(slot, items.isEmpty() ? null : items.get(0));
        }
    }

    static ICropMutation replacement(ICropMutation original, NBTTagCompound tag) {
        int ticks = tag.func_74762_e("ticks");
        int eut = tag.func_74762_e("eut");
        NBTTagList seeds = tag.func_150295_c("parents", 10);
        if (ticks < 1 || eut < 1 || seeds.func_74745_c() != original.getParentCount()) {
            throw new IllegalArgumentException("亲本数量、耗时或功率无效");
        }
        List<ICropCard> parents = new ArrayList<>();
        for (int i = 0; i < seeds.func_74745_c(); i++) {
            ICropCard crop = CropRegistry.instance.get(seeds.func_150305_b(i).func_74779_i("crop"));
            if (crop == null || parents.contains(crop)) throw new IllegalArgumentException("需要不同种类的有效亲本种子");
            parents.add(crop);
        }
        CropMutation result = new EditedMutation(original.getOutput(), parents);
        result.setBreedingMachineRecipeDuration(ticks).setBreedingMachineRecipeEUt(eut);
        Map<Integer, ItemStack> edits = new LinkedHashMap<>();
        NBTTagList catalysts = tag.func_150295_c("catalysts", 10);
        int maxSlots = Math.max(6 - parents.size(), original.getBreedingMachineCatalystsForNEI(true).size());
        for (int i = 0; i < catalysts.func_74745_c(); i++) {
            NBTTagCompound row = catalysts.func_150305_b(i);
            int slot = row.func_74762_e("slot");
            List<ItemStack> item = new ArrayList<>();
            RecipeDraft.readItems(row.func_150295_c("item", 10), item);
            if (slot < 0 || slot >= maxSlots || edits.containsKey(slot) || item.size() > 1
                || !item.isEmpty() && item.get(0).field_77994_a < 0) throw new IllegalArgumentException("催化剂无效");
            edits.put(slot, item.isEmpty() ? null : item.get(0));
        }
        int slot = 0;
        for (IBreedingRequirement requirement : original.getRequirements()) {
            List<ItemStack> variants = requirement instanceof IMachineBreedingRequirement
                ? ((IMachineBreedingRequirement) requirement).getMachineOnlyCatalystsForNEI() : null;
            if (variants == null || variants.isEmpty()) {
                result.addRequirement(requirement);
                continue;
            }
            if (edits.containsKey(slot)) addCatalyst(result, edits.remove(slot));
            else result.addRequirement(requirement);
            slot++;
        }
        for (ItemStack item : edits.values()) addCatalyst(result, item);
        return result;
    }

    private static void addCatalyst(CropMutation result, ItemStack item) {
        if (item != null) result.addRequirement(new MachineBreedingCatalystRequirement().addItem(item));
    }

    public static List<ICropMutation> machineMutations(Collection<ICropCard> crops, List<ICropMutation> original) {
        Map<ICropMutation, ICropMutation> overrides = active;
        if (overrides.isEmpty()) return original;
        List<ICropMutation> result = new ArrayList<>();
        if (original != null) for (ICropMutation mutation : original) {
            if (!overrides.containsKey(mutation)) result.add(mutation);
        }
        for (ICropMutation mutation : overrides.values()) {
            if (crops.containsAll(mutation.getParents())) result.add(mutation);
        }
        return result;
    }

    public static Collection<ICropMutation> neiMutations(Collection<ICropMutation> originals) {
        Map<ICropMutation, ICropMutation> overrides = active;
        if (overrides.isEmpty()) return originals;
        return originals.stream().map(mutation -> overrides.getOrDefault(mutation, mutation)).collect(Collectors.toList());
    }

    static void apply(Map<ICropMutation, ICropMutation> changes) {
        CropBreederBackend backend = CropsNHGTRecipeMaps.fakeCropBreederRecipeMap.getBackend();
        if (changes.isEmpty() && originalNei == null) return;
        if (originalNei == null) originalNei = new ArrayList<>(backend.getAllRecipes());
        active = Collections.unmodifiableMap(new LinkedHashMap<>(changes));
        try {
            clearNei(backend);
            if (!changes.isEmpty()) CropBreederFakeRecipeLoader.postInit();
            for (GTRecipe recipe : originalNei) {
                if (changes.isEmpty() || mutation(recipe) == null) {
                    int duration = recipe.mDuration;
                    backend.compileRecipe(recipe);
                    recipe.setDuration(duration);
                }
            }
            if (changes.isEmpty()) originalNei = null;
        } catch (RuntimeException failure) {
            if (!changes.isEmpty()) {
                try {
                    apply(Collections.emptyMap());
                } catch (RuntimeException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
            }
            throw failure;
        }
    }

    static boolean loaded() { return !active.isEmpty(); }

    private static void clearNei(CropBreederBackend backend) {
        backend.clearRecipes();
        backend.cropIndex.clear();
        backend.usageRecipeCache.clear();
        backend.craftingRecipeCache.clear();
        backend.cached = false;
    }

    static final class Breeding {
        final int parents;
        final List<List<ItemStack>> catalysts;

        Breeding(int parents, List<List<ItemStack>> catalysts) {
            this.parents = parents;
            this.catalysts = catalysts;
        }
    }

    private static final class EditedMutation extends CropMutation {
        EditedMutation(ICropCard output, List<ICropCard> parents) {
            super(output, parents.get(0), parents.get(1), parents.size() > 2 ? parents.get(2) : null,
                parents.size() > 3 ? parents.get(3) : null);
            // The constructor inherits the result crop's growth requirements. Copy the original mutation's
            // finalized requirements instead so removed or replaced sub-soil catalysts do not come back.
            getRequirements().clear();
        }

        @Override public int[] canBreed(ArrayList<ICropCard> crops, IGregTechTileEntity machine, ItemStack[] inputs) {
            int[] amounts = super.canBreed(crops, machine, inputs);
            if (amounts != null) for (int slot = 0; slot < amounts.length; slot++) {
                if (amounts[slot] < 0 || amounts[slot] > 0
                    && (inputs[slot] == null || amounts[slot] > inputs[slot].field_77994_a)) return null;
            }
            return amounts;
        }
    }

}
