package com.erul.fixcore.editor;

import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.util.GTRecipe;
import java.util.Collections;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import tectech.TecTech;
import tectech.recipe.EyeOfHarmonyRecipe;
import tectech.util.CommonValues;

/** The Eye uses TecTech's own recipe registry. Its GT recipes are NEI projections. */
public final class EyeOfHarmonyConditions {
    static final String MAP = "gt.recipe.eyeofharmony";
    private static volatile Map<EyeOfHarmonyRecipe, Settings> active = Collections.emptyMap();

    private EyeOfHarmonyConditions() {}

    static boolean supports(RecipeMap<?> map, GTRecipe preview) {
        return preview != null && MAP.equals(map.unlocalizedName) && preview.mSpecialItems instanceof EyeOfHarmonyRecipe;
    }

    static NBTTagCompound key(GTRecipe preview) {
        return key(recipe(preview));
    }

    static NBTTagCompound key(EyeOfHarmonyRecipe recipe) {
        ItemStack trigger = recipe.getRecipeTriggerItem();
        NBTTagCompound tag = new NBTTagCompound();
        tag.func_74778_a("trigger", RecipeDraft.itemId(trigger));
        tag.func_74768_a("damage", trigger.func_77960_j());
        return tag;
    }

    static GTRecipe find(RecipeMap<?> map, NBTTagCompound key) {
        return map.getAllRecipes().stream().filter(r -> supports(map, r) && key(r).equals(key)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("找不到鸿蒙之眼原配方"));
    }

    static Map<RecipeCondition, Integer> defaults(GTRecipe preview) {
        Map<RecipeCondition, Integer> values = new EnumMap<>(RecipeCondition.class);
        // StructureLib indexes channel choices from 1; TecTech stores field block metadata from 0.
        values.put(RecipeCondition.COMPRESSION_FIELD, Math.toIntExact(recipe(preview).getSpacetimeCasingTierRequired()) + 1);
        values.put(RecipeCondition.DILATION_FIELD, 0);
        values.put(RecipeCondition.STABILISATION_FIELD, 0);
        return values;
    }

    static Settings settings(GTRecipe preview, Map<RecipeCondition, Integer> values) {
        Map<RecipeCondition, Integer> defaults = defaults(preview);
        values.forEach((condition, value) -> {
            if (!defaults.containsKey(condition)) throw new IllegalArgumentException("鸿蒙之眼不支持条件：" + condition.label);
            condition.validate(value);
        });
        return new Settings(get(values, RecipeCondition.COMPRESSION_FIELD), get(values, RecipeCondition.DILATION_FIELD),
            get(values, RecipeCondition.STABILISATION_FIELD));
    }

    private static Integer get(Map<RecipeCondition, Integer> values, RecipeCondition condition) {
        Integer value = values.get(condition);
        if (value == null || value < 0 && condition != RecipeCondition.COMPRESSION_FIELD) return null;
        return Math.max(0, value - 1);
    }

    static void register(Map<EyeOfHarmonyRecipe, Settings> changes, GTRecipe preview, Settings settings) {
        EyeOfHarmonyRecipe projection = recipe(preview);
        EyeOfHarmonyRecipe nativeRecipe = TecTech.eyeOfHarmonyRecipeStorage.recipeLookUp(projection.getRecipeTriggerItem());
        if (nativeRecipe == null) throw new IllegalArgumentException("找不到鸿蒙之眼机器配方");
        changes.put(nativeRecipe, settings);
        changes.put(projection, settings);
    }

    static void apply(Map<EyeOfHarmonyRecipe, Settings> changes) {
        active = Collections.unmodifiableMap(new IdentityHashMap<>(changes));
    }

    static boolean loaded() { return !active.isEmpty(); }

    private static EyeOfHarmonyRecipe recipe(GTRecipe preview) { return (EyeOfHarmonyRecipe) preview.mSpecialItems; }

    public static long compression(EyeOfHarmonyRecipe recipe, long original) {
        Settings values = active.get(recipe);
        return values == null || values.compression == null ? original : values.compression;
    }

    public static CheckRecipeResult additionalCheck(EyeOfHarmonyRecipe recipe, int dilation, int stabilisation) {
        Settings values = active.get(recipe);
        if (values == null) return null;
        if (values.dilation != null && dilation < values.dilation) {
            return CheckRecipeResultRegistry.insufficientMachineTier(values.dilation);
        }
        if (values.stabilisation != null && stabilisation < values.stabilisation) {
            return CheckRecipeResultRegistry.insufficientMachineTier(values.stabilisation);
        }
        return null;
    }

    public static void addNeiLines(EyeOfHarmonyRecipe recipe, List<String> lines) {
        Settings values = EditorClient.neiEyeConditions(recipe);
        if (values == null) return;
        if (values.dilation != null) lines.add("时间膨胀场 " + CommonValues.getLocalizedEohTierFancyNames(values.dilation));
        if (values.stabilisation != null) lines.add("稳定场 " + CommonValues.getLocalizedEohTierFancyNames(values.stabilisation));
    }

    public static long neiCompression(EyeOfHarmonyRecipe recipe, long original) {
        Settings values = EditorClient.neiEyeConditions(recipe);
        return values == null || values.compression == null ? original : values.compression;
    }

    static final class Settings {
        final Integer compression;
        final Integer dilation;
        final Integer stabilisation;

        Settings(Integer compression, Integer dilation, Integer stabilisation) {
            this.compression = compression;
            this.dilation = dilation;
            this.stabilisation = stabilisation;
        }
    }
}
