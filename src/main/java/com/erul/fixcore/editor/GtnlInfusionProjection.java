package com.erul.fixcore.editor;

import com.science.gtnl.common.material.GTNLRecipeMaps;
import com.science.gtnl.common.recipe.gtnl.InfusionCraftingRecipes;
import com.science.gtnl.common.recipe.thaumcraft.TCRecipeTools.InfusionCraftingRecipe;
import com.science.gtnl.utils.recipes.RecipeBuilder;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMetadataKey;
import gregtech.api.recipe.metadata.SimpleRecipeMetadataKey;
import gregtech.api.util.GTRecipe;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.Collections;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import thaumcraft.api.crafting.InfusionRecipe;

/** Reuses GTNL's infusion converter while preserving its startup recipe list. */
public final class GtnlInfusionProjection {
    private static final RecipeMetadataKey<InfusionRecipe> SOURCE =
        SimpleRecipeMetadataKey.create(InfusionRecipe.class, "erul_gtnl_infusion_source");
    private static final ThreadLocal<Replay> REPLAY = new ThreadLocal<>();
    private static final ThreadLocal<Map<InfusionCraftingRecipe, InfusionRecipe>> SOURCES = new ThreadLocal<>();

    static RecipeMap<?> map() { return GTNLRecipeMaps.IndustrialInfusionCraftingRecipes; }

    static void originals(InfusionRecipe source, List<GTRecipe> rows) {
        if (source != null) collect(source, rows);
    }

    static void add(InfusionRecipe recipe, List<GTRecipe> rows) {
        REPLAY.set(new Replay(recipe));
        try {
            new InfusionCraftingRecipes().loadRecipes();
        } finally {
            REPLAY.remove();
            collect(recipe, rows);
        }
    }

    static List<GTRecipe> preview(InfusionRecipe recipe) {
        Replay replay = new Replay(recipe);
        replay.previews = new ArrayList<>();
        REPLAY.set(replay);
        try {
            new InfusionCraftingRecipes().loadRecipes();
            return replay.previews;
        } finally {
            REPLAY.remove();
        }
    }

    private static void collect(InfusionRecipe source, List<GTRecipe> rows) {
        for (GTRecipe row : map().getAllRecipes()) {
            if (row.getMetadata(SOURCE) == source) rows.add(row);
        }
    }

    public static List<Object> recipes(List<Object> nativeRecipes) {
        Replay replay = REPLAY.get();
        return replay == null ? nativeRecipes : Collections.<Object>singletonList(replay.recipe);
    }

    public static ObjectArrayList<InfusionCraftingRecipe> entries(ObjectArrayList<InfusionCraftingRecipe> nativeEntries) {
        Replay replay = REPLAY.get();
        return replay == null ? nativeEntries : replay.entries;
    }

    public static void convert(Runnable loader) {
        SOURCES.set(new IdentityHashMap<>());
        try {
            loader.run();
        } finally {
            SOURCES.remove();
        }
    }

    public static void remember(InfusionRecipe source, InfusionCraftingRecipe converted) {
        Map<InfusionCraftingRecipe, InfusionRecipe> sources = SOURCES.get();
        if (sources != null) sources.put(converted, source);
    }

    public static RecipeBuilder register(RecipeBuilder builder, RecipeMap<?> target, InfusionCraftingRecipe converted) {
        Map<InfusionCraftingRecipe, InfusionRecipe> sources = SOURCES.get();
        InfusionRecipe source = sources == null ? null : sources.get(converted);
        if (source != null) builder.metadata(SOURCE, source);
        Replay replay = REPLAY.get();
        if (replay != null && replay.previews != null) {
            builder.recipeCategory(target.getDefaultRecipeCategory()).build().ifPresent(replay.previews::add);
            return builder;
        }
        return builder.addTo(target);
    }

    private static final class Replay {
        final InfusionRecipe recipe;
        final ObjectArrayList<InfusionCraftingRecipe> entries = new ObjectArrayList<>();
        List<GTRecipe> previews;

        Replay(InfusionRecipe recipe) { this.recipe = recipe; }
    }
}
