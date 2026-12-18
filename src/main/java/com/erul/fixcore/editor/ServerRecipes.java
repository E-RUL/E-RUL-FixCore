package com.erul.fixcore.editor;

import cpw.mods.fml.common.Loader;
import java.nio.file.Path;
import java.util.StringJoiner;

/** The dedicated server uses the same recipe stores as the single-player workstation. */
public final class ServerRecipes {
    private final RecipeOverrides machines;
    private final InfusionOverrides infusions;
    private final CraftingOverrides crafting;

    public ServerRecipes(Path config) {
        machines = Loader.isModLoaded("gregtech") ? new RecipeOverrides(config) : null;
        infusions = Loader.isModLoaded("Thaumcraft") && Loader.isModLoaded("aspectrecipeindex")
            ? new InfusionOverrides(config) : null;
        crafting = new CraftingOverrides(config);
    }

    public void load() {
        if (machines != null) machines.load();
        if (infusions != null) infusions.load();
        crafting.load();
        checkFiles(machines, infusions, crafting);
    }

    static void checkFiles(RecipeOverrides machines, InfusionOverrides infusions, CraftingOverrides crafting) {
        if (machines != null && !machines.readable()) {
            throw new IllegalStateException("FixCore machine recipes: " + machines.notice());
        }
        if (infusions != null && !infusions.readable()) {
            throw new IllegalStateException("FixCore infusion recipes: " + infusions.notice());
        }
        if (crafting != null && !crafting.notice().isEmpty()) {
            throw new IllegalStateException("FixCore crafting recipes: " + crafting.notice());
        }
    }

    public String warning() { return warning(machines, infusions, crafting); }

    static String warning(RecipeOverrides machines, InfusionOverrides infusions, CraftingOverrides crafting) {
        StringJoiner skipped = new StringJoiner("、");
        if (machines != null && !machines.skippedSummary().isEmpty()) skipped.add(machines.skippedSummary());
        if (infusions != null && infusions.skipped() > 0) skipped.add("注魔配方 " + infusions.skipped() + " 条");
        if (crafting != null && crafting.skipped() > 0) skipped.add("工作台配方 " + crafting.skipped() + " 条");
        return skipped.toString();
    }

    public void unload() {
        if (infusions != null) infusions.unload();
        if (machines != null) machines.unload();
        crafting.unload();
    }
}
