package com.erul.fixcore.editor;

import com.Nxer.TwistSpaceTechnology.common.recipeMap.GTCMRecipe;
import com.Nxer.TwistSpaceTechnology.common.recipeMap.metadata.IndustrialMagicMatrixRecipeIndexKey;
import com.Nxer.TwistSpaceTechnology.recipe.machineRecipe.expanded.IndustrialMagicMatrixRecipePool;
import com.Nxer.TwistSpaceTechnology.system.Thaumcraft.TCRecipeTools;
import com.newmaa.othtech.common.recipemap.Recipemaps;
import com.newmaa.othtech.recipe.AbstractSanctumRecipes;
import cpw.mods.fml.common.Loader;
import gregtech.api.interfaces.IRecipeMap;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTRecipeBuilder;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import thaumcraft.api.crafting.InfusionRecipe;

/** Keeps only the original rows owned by each edited infusion out of the machine maps. */
public final class InfusionProjections {
    private static final Map<InfusionRecipe, List<Integer>> MATRIX_SOURCES = new IdentityHashMap<>();
    private static final Map<InfusionRecipe, List<GTRecipe>> SANCTUM_SOURCES = new IdentityHashMap<>();
    private static final ThreadLocal<InfusionRecipe> SANCTUM_SOURCE = new ThreadLocal<>();
    private static final ThreadLocal<Replay> REPLAY = new ThreadLocal<>();

    public static List<Object> matrixSources(List<Object> recipes) {
        Replay replay = REPLAY.get();
        return replay == null ? recipes : Collections.<Object>singletonList(replay.recipe);
    }

    public static void matrixSource(InfusionRecipe source, int index) {
        if (REPLAY.get() == null) MATRIX_SOURCES.computeIfAbsent(source, ignored -> new ArrayList<>()).add(index);
    }

    public static int matrixStart(int fallback) {
        Replay replay = REPLAY.get();
        return replay == null ? fallback : replay.matrixStart;
    }

    public static boolean replaying() { return REPLAY.get() != null; }

    public static Collection<GTRecipe> matrixRegister(GTRecipeBuilder builder, IRecipeMap target) {
        Collection<GTRecipe> added = builder.addTo(target);
        Replay replay = REPLAY.get();
        if (replay != null) replay.rows.matrix.addAll(added);
        return added;
    }

    public static void sanctumSource(InfusionRecipe source) {
        if (source == null) SANCTUM_SOURCE.remove();
        else SANCTUM_SOURCE.set(source);
    }

    public static Collection<GTRecipe> sanctumRegister(GTRecipeBuilder builder, IRecipeMap target) {
        Collection<GTRecipe> added = builder.addTo(target);
        InfusionRecipe source = SANCTUM_SOURCE.get();
        Replay replay = REPLAY.get();
        if (source != null && !added.isEmpty()) {
            if (replay == null) SANCTUM_SOURCES.computeIfAbsent(source, ignored -> new ArrayList<>()).addAll(added);
            else replay.rows.sanctum.addAll(added);
        }
        return added;
    }

    static Rows originals(InfusionRecipe source) {
        Rows result = new Rows();
        List<Integer> indices = MATRIX_SOURCES.get(source);
        if (indices != null) {
            for (GTRecipe row : Matrix.map().getAllRecipes()) {
                if (indices.contains(row.getMetadataOrDefault(IndustrialMagicMatrixRecipeIndexKey.INSTANCE, -1))) {
                    result.matrix.add(row);
                }
            }
        }
        result.sanctum.addAll(SANCTUM_SOURCES.getOrDefault(source, Collections.emptyList()));
        if (Loader.isModLoaded("sciencenotleisure")) GtnlInfusionProjection.originals(source, result.gtnl);
        return result;
    }

    static Rows add(InfusionRecipe recipe) {
        Replay replay = new Replay(recipe);
        REPLAY.set(replay);
        try {
            if (Loader.isModLoaded("TwistSpaceTechnology") && !MATRIX_SOURCES.isEmpty()) {
                Matrix.add(replay);
            }
            if (!SANCTUM_SOURCES.isEmpty()) Sanctum.add(recipe);
            if (Loader.isModLoaded("sciencenotleisure")) GtnlInfusionProjection.add(recipe, replay.rows.gtnl);
            return replay.rows;
        } catch (RuntimeException | LinkageError failure) {
            replay.rows.remove();
            throw failure;
        } finally {
            REPLAY.remove();
        }
    }

    static void clearMatrixTail() {
        if (!MATRIX_SOURCES.isEmpty()) Matrix.clearTail();
    }

    static final class Rows {
        final List<GTRecipe> matrix = new ArrayList<>();
        final List<GTRecipe> sanctum = new ArrayList<>();
        final List<GTRecipe> gtnl = new ArrayList<>();
        final Map<GTRecipe, Boolean> enabled = new IdentityHashMap<>();

        void remove() {
            // ProcessingLogic can try its previous recipe before looking in the updated indexes.
            matrix.forEach(this::disable);
            sanctum.forEach(this::disable);
            gtnl.forEach(this::disable);
            if (!matrix.isEmpty()) Matrix.map().getBackend().removeRecipes(matrix);
            if (!sanctum.isEmpty()) Sanctum.remove(sanctum);
            if (!gtnl.isEmpty()) GtnlInfusionProjection.map().getBackend().removeRecipes(gtnl);
        }

        void restore() {
            if (!matrix.isEmpty()) restore(Matrix.map(), matrix);
            if (!sanctum.isEmpty()) Sanctum.restore(sanctum);
            if (!gtnl.isEmpty()) restore(GtnlInfusionProjection.map(), gtnl);
            enabled.forEach((recipe, state) -> recipe.mEnabled = state);
            enabled.clear();
        }

        private void disable(GTRecipe recipe) {
            enabled.putIfAbsent(recipe, recipe.mEnabled);
            recipe.mEnabled = false;
        }

        private static void restore(RecipeMap<?> map, List<GTRecipe> recipes) {
            for (GTRecipe recipe : recipes) {
                int duration = recipe.mDuration;
                map.getBackend().compileRecipe(recipe);
                recipe.setDuration(duration);
            }
        }
    }

    private static final class Replay {
        final InfusionRecipe recipe;
        final Rows rows = new Rows();
        int matrixStart;

        Replay(InfusionRecipe recipe) { this.recipe = recipe; }
    }

    private static final class Matrix {
        private static int baseline = -1;
        static RecipeMap<?> map() { return GTCMRecipe.IndustrialMagicMatrixRecipeMap; }

        static void add(Replay replay) {
            replay.matrixStart = TCRecipeTools.ICR.size();
            if (baseline < 0) baseline = replay.matrixStart;
            new IndustrialMagicMatrixRecipePool().loadRecipes();
        }

        static void clearTail() {
            if (baseline >= 0) {
                TCRecipeTools.ICR.subList(baseline, TCRecipeTools.ICR.size()).clear();
                baseline = -1;
            }
        }
    }

    private static final class Sanctum {
        private static final List<GTRecipe> dynamic = dynamicRows();

        @SuppressWarnings("unchecked")
        private static List<GTRecipe> dynamicRows() {
            try {
                java.lang.reflect.Field field = AbstractSanctumRecipes.class
                    .getDeclaredField("DYNAMIC_INFUSION_RUNTIME_RECIPES");
                field.setAccessible(true);
                return (List<GTRecipe>) field.get(null);
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("无法访问抽象圣所的动态注魔配方", failure);
            }
        }

        static void add(InfusionRecipe recipe) {
            try {
                Method method = AbstractSanctumRecipes.class.getDeclaredMethod("addInfusionRecipe", InfusionRecipe.class);
                method.setAccessible(true);
                method.invoke(new AbstractSanctumRecipes(), recipe);
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("无法同步抽象圣所的注魔配方", failure);
            }
        }

        static void remove(List<GTRecipe> rows) {
            Recipemaps.ABSTRACT_SANCTUM_CRAFT.getBackend().removeRecipes(rows);
            dynamic.removeAll(rows);
        }

        static void restore(List<GTRecipe> rows) {
            Rows.restore(Recipemaps.ABSTRACT_SANCTUM_CRAFT, rows);
            for (GTRecipe row : rows) {
                if (row.getMetadata(AbstractSanctumRecipes.DYNAMIC_INFUSION_OUTPUT) != null) dynamic.add(row);
            }
        }
    }
}
