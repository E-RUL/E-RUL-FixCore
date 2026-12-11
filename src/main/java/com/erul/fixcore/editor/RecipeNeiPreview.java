package com.erul.fixcore.editor;

import gregtech.api.recipe.RecipeMetadataKey;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTRecipeBuilder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

final class RecipeNeiPreview {
    private RecipeNeiPreview() {}

    static GTRecipe copy(GTRecipe source, GTRecipe fields) {
        GTRecipeBuilder builder = GTRecipeBuilder.builder().itemInputsUnsafe(fields.mInputs)
            .itemOutputs(fields.mOutputs).fluidInputs(fields.mFluidInputs).fluidOutputs(fields.mFluidOutputs)
            .inputChances(fields.mInputChances).outputChances(fields.mOutputChances)
            .fluidInputChances(fields.mFluidInputChances).fluidOutputChances(fields.mFluidOutputChances)
            .special(fields.mSpecialItems).specialValue(fields.mSpecialValue).duration(fields.mDuration).eut(fields.mEUt)
            .recipeCategory(source.getRecipeCategory()).setNEIDesc(source.getNeiDesc());
        source.getMetadataStorage().getEntries().forEach(entry -> metadata(builder, entry.getKey(), entry.getValue()));
        GTRecipe preview = builder.build().orElseThrow(() -> new IllegalArgumentException("无法显示配方预览"));
        preview.mFakeRecipe = source.mFakeRecipe;
        preview.mHidden = source.mHidden;
        preview.mEnabled = source.mEnabled;
        preview.isNBTSensitive = source.isNBTSensitive;
        preview.owners = source.owners;
        return preview;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void metadata(GTRecipeBuilder builder, RecipeMetadataKey key, Object value) {
        builder.metadata(key, value);
    }

    static Collection<GTRecipe> overlay(Collection<GTRecipe> rows, Map<GTRecipe, GTRecipe> changes,
        Collection<GTRecipe> additions) {
        if (changes.isEmpty() && additions.isEmpty()) return rows;
        List<GTRecipe> result = new ArrayList<>(rows.size() + additions.size());
        for (GTRecipe row : rows) {
            GTRecipe current = changes.getOrDefault(row, row);
            if (current != null) result.add(current);
        }
        result.addAll(additions);
        return result;
    }
}
