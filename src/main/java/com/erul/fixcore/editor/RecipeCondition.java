package com.erul.fixcore.editor;

import gregtech.api.enums.HeatingCoilLevel;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMetadataKey;
import gregtech.api.recipe.metadata.RecipeMetadataStorage;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTRecipeConstants;
import gregtech.nei.formatter.HeatingCoilSpecialValueFormatter;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.nbt.NBTTagCompound;

/** Recipe requirements that the installed machines read when they validate a recipe. */
enum RecipeCondition {
    HEAT("炉温", true),
    CASING("机器外壳等级", false),
    FURNACE_HEAT("炉温", true, GTRecipeConstants.COIL_HEAT, 0, Integer.MAX_VALUE),
    REFINERY_COIL("精炼线圈等级", false, GTRecipeConstants.NFR_COIL_TIER, 0, Integer.MAX_VALUE),
    FIELD_COIL("约束线圈等级", false),
    RINGS("反应环数量", false, null, 1, 4),
    FUSION_CASING("聚变外壳等级", false, GTRecipeConstants.DEFC_CASING_TIER, 0, Integer.MAX_VALUE),
    COMPRESSION_FIELD("时空压缩场", false, null, 0, 9),
    DILATION_FIELD("时间膨胀场", false, null, 0, 9),
    STABILISATION_FIELD("稳定场", false, null, 0, 9);

    final String label;
    final boolean heat;
    final int minimum;
    final int maximum;
    private final RecipeMetadataKey<Integer> key;

    RecipeCondition(String label, boolean heat) {
        this(label, heat, null, 0, Integer.MAX_VALUE);
    }

    RecipeCondition(String label, boolean heat, RecipeMetadataKey<Integer> key, int minimum, int maximum) {
        this.label = label;
        this.heat = heat;
        this.key = key;
        this.minimum = minimum;
        this.maximum = maximum;
    }

    private boolean specialValue() { return this == HEAT || this == CASING || this == FIELD_COIL; }

    private boolean appliesTo(RecipeMap<?> map) {
        String name = map.unlocalizedName;
        switch (this) {
            case HEAT:
                return map.getFrontend().getNEIProperties().neiSpecialInfoFormatter
                    instanceof HeatingCoilSpecialValueFormatter || "gtnhlanth.recipe.digester".equals(name);
            case CASING:
                return "gg.recipe.componentassemblyline".equals(name) || "gg.recipe.precise_assembler".equals(name);
            case FIELD_COIL:
                return "gg.recipe.naquadah_fuel_refine_factory".equals(name);
            case FURNACE_HEAT:
            case REFINERY_COIL:
            case RINGS:
                return "gtnr.recipe.platinum_processing".equals(name);
            case FUSION_CASING:
                return true; // This GT key is specific to the Draconic Evolution Fusion Crafter.
            default:
                return false;
        }
    }

    @SuppressWarnings("unchecked")
    private RecipeMetadataKey<Integer> metadataKey(GTRecipe recipe) {
        if (!(recipe.getMetadataStorage() instanceof RecipeMetadataStorage)) return null;
        for (Map.Entry<RecipeMetadataKey<?>, Object> entry : recipe.getMetadataStorage().getEntries()) {
            if (!(entry.getValue() instanceof Integer)) continue;
            if (this == RINGS) {
                // Match the installed GTNR key without making GTNR a hard dependency of the editor.
                if (entry.getKey().toString().endsWith("identifier=gtnr_platinum_processing_ring_requirement'}")) {
                    return (RecipeMetadataKey<Integer>) entry.getKey();
                }
            } else if (entry.getKey().equals(key)) return key;
        }
        return null;
    }

    static Map<RecipeCondition, Integer> detect(RecipeMap<?> map, GTRecipe recipe) {
        Map<RecipeCondition, Integer> values = new EnumMap<>(RecipeCondition.class);
        for (RecipeCondition condition : values()) {
            if (!condition.appliesTo(map)) continue;
            if (condition.specialValue() || recipe != null && condition.metadataKey(recipe) != null) {
                values.put(condition, recipe == null ? condition.minimum : condition.read(recipe));
            }
        }
        return values;
    }

    static Map<RecipeCondition, Integer> resolve(RecipeMap<?> map, GTRecipe recipe, Map<RecipeCondition, Integer> edits) {
        Map<RecipeCondition, Integer> values = new EnumMap<>(RecipeCondition.class);
        if (edits.isEmpty()) return values;
        Map<RecipeCondition, Integer> nativeValues = detect(map, recipe);
        edits.forEach((condition, value) -> {
            if (!nativeValues.containsKey(condition)) {
                throw new IllegalArgumentException("此配方不支持条件：" + condition.label);
            }
            condition.validate(value);
            values.put(condition, value < 0 ? condition.minimum : value);
        });
        return values;
    }

    void validate(int value) {
        long level = Math.abs((long) value);
        if (level <= minimum || level > maximum) {
            throw new IllegalArgumentException(label + "须在 " + (minimum + 1) + " 至 " + maximum + " 之间");
        }
    }

    int read(GTRecipe recipe) {
        if (specialValue()) return recipe.mSpecialValue;
        return recipe.getMetadata(metadataKey(recipe));
    }

    void apply(GTRecipe recipe, int value) {
        if (specialValue()) recipe.mSpecialValue = value;
        else recipe.getMetadataStorage().store(metadataKey(recipe), value);
    }

    String description(int value) {
        if (value <= minimum) return "未启用";
        return heat ? value + " K · " + HeatingCoilLevel.getDisplayNameFromHeat(value, false) : Integer.toString(value);
    }

    static NBTTagCompound toTag(Map<RecipeCondition, Integer> values) {
        NBTTagCompound tag = new NBTTagCompound();
        values.forEach((condition, value) -> tag.func_74768_a(condition.name(), value));
        return tag;
    }

    static void readTag(NBTTagCompound tag, Map<RecipeCondition, Integer> values) {
        for (RecipeCondition condition : values()) {
            if (!tag.func_150297_b(condition.name(), 3)) continue;
            int value = tag.func_74762_e(condition.name());
            condition.validate(value);
            values.put(condition, value);
        }
    }
}
