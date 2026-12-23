package com.erul.fixcore.editor;

import gregtech.api.interfaces.IRecipeMap;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTRecipeBuilder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Replays each machine's own loader for the edited sources and retains its original recipe objects. */
public final class AssemblyLineProjection<T> {
    static final String MEGA_MAP = "tst.recipe.AssemblyLineWithoutResearchRecipeMap.name";
    static final String DEEP_SEIKO_MAP = "otht.recipe.DeepSeikoAL";
    public static final AssemblyLineProjection<GTRecipe.RecipeAssemblyLine> MEGA = new AssemblyLineProjection<>(
        MEGA_MAP, "com.Nxer.TwistSpaceTechnology.recipe.machineRecipe.expanded.AssemblyLineWithoutResearchRecipePool",
        "loadRecipes");
    public static final AssemblyLineProjection<GTRecipe> DEEP_SEIKO = new AssemblyLineProjection<>(
        DEEP_SEIKO_MAP, "com.newmaa.othtech.recipe.RecipesDeepSeiko", "loadAssemblyLineRecipes");

    private final String mapName;
    private final String loaderClass;
    private final String loaderMethod;
    private final Map<T, List<GTRecipe>> originals = new IdentityHashMap<>();
    private final List<GTRecipe> removed = new ArrayList<>();
    private final List<GTRecipe> added = new ArrayList<>();
    private final ThreadLocal<Map<T, Integer>> replay = new ThreadLocal<>();
    private final ThreadLocal<T> source = new ThreadLocal<>();
    private boolean captured;

    private AssemblyLineProjection(String mapName, String loaderClass, String loaderMethod) {
        this.mapName = mapName;
        this.loaderClass = loaderClass;
        this.loaderMethod = loaderMethod;
    }

    public boolean replaying() {
        return replay.get() != null;
    }

    public Iterator<T> track(Collection<T> recipes) {
        Map<T, Integer> selected = replay.get();
        Iterator<T> iterator = (selected == null ? recipes : selected.keySet()).iterator();
        if (selected == null) {
            originals.clear();
            captured = true;
        }
        return new Iterator<T>() {
            @Override public boolean hasNext() {
                if (iterator.hasNext()) return true;
                source.remove();
                return false;
            }

            @Override public T next() {
                T recipe = iterator.next();
                source.set(recipe);
                return recipe;
            }
        };
    }

    public Collection<GTRecipe> register(GTRecipeBuilder builder, IRecipeMap target) {
        Collection<GTRecipe> recipes = builder.addTo(target);
        T original = source.get();
        if (recipes.isEmpty()) return recipes;
        if (replaying()) {
            added.addAll(recipes);
            List<GTRecipe> previous = originals.getOrDefault(original, Collections.emptyList());
            int i = 0;
            for (GTRecipe recipe : recipes) {
                recipe.setDuration(replay.get().get(original));
                if (!previous.isEmpty()) {
                    copyAttribution(previous.get(Math.min(i++, previous.size() - 1)), recipe);
                }
            }
        } else {
            originals.computeIfAbsent(original, ignored -> new ArrayList<>()).addAll(recipes);
        }
        return recipes;
    }

    void refresh(Map<T, Integer> ticksBySource) {
        RecipeMap<?> map = RecipeMap.ALL_RECIPE_MAPS.get(mapName);
        if (map == null || !captured || ticksBySource.isEmpty()) return;
        for (T recipe : ticksBySource.keySet()) {
            for (GTRecipe original : originals.getOrDefault(recipe, Collections.emptyList())) {
                if (map.getAllRecipes().contains(original)) {
                    map.getBackend().removeRecipe(original);
                    removed.add(original);
                }
            }
        }
        replay.set(ticksBySource);
        try {
            Class.forName(loaderClass).getMethod(loaderMethod).invoke(null);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("无法同步装配线配方池 " + mapName, failure);
        } finally {
            replay.remove();
            source.remove();
        }
    }

    void restore() {
        if (added.isEmpty() && removed.isEmpty()) return;
        RecipeMap<?> map = RecipeMap.ALL_RECIPE_MAPS.get(mapName);
        map.getBackend().removeRecipes(added);
        for (GTRecipe recipe : removed) {
            int ticks = recipe.mDuration;
            map.getBackend().compileRecipe(recipe);
            recipe.setDuration(ticks);
        }
        added.clear();
        removed.clear();
    }

    static void copyAttribution(GTRecipe previous, GTRecipe recipe) {
        recipe.owners = previous.owners;
        recipe.stackTraces = previous.stackTraces;
    }
}
