package com.erul.fixcore.editor;

import gregtech.api.util.GTRecipe.RecipeAssemblyLine;
import gregtech.api.util.GTUtility;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import tectech.recipe.TecTechRecipeMaps;
import tectech.recipe.TecTechRecipeMaps.TTResearchStationALRecipe;

/** Research fields saved in the same record as the assembly inputs and output. */
final class AssemblyResearch {
    final List<ItemStack> samples = new ArrayList<>(1);
    boolean station;
    int voltage = 32768;
    int ticks = 200;
    long computation = 10000;
    long computationRate = 64;
    int amperage = 1;

    static TTResearchStationALRecipe stationFor(RecipeAssemblyLine recipe) {
        for (TTResearchStationALRecipe station : TecTechRecipeMaps.researchableALRecipeList) {
            if (station.mInputs == recipe.mInputs && station.mOutput == recipe.mOutput) return station;
        }
        return null;
    }

    static AssemblyResearch from(RecipeAssemblyLine recipe, TTResearchStationALRecipe station) {
        AssemblyResearch fields = new AssemblyResearch();
        fields.station = station != null;
        ItemStack sample = station != null ? station.mResearchItem : recipe.mResearchItem;
        if (sample != null) fields.samples.add(sample.func_77946_l());
        if (station != null) {
            fields.voltage = station.mEUt;
            fields.computation = station.mComputation;
            fields.computationRate = station.mComputationRequiredPerSec;
            fields.amperage = Math.toIntExact(station.mAmperage);
        } else {
            fields.voltage = recipe.mResearchVoltage;
            fields.ticks = recipe.mResearchTime;
        }
        return fields;
    }

    ItemStack sample() { return samples.isEmpty() ? null : samples.get(0); }

    void validate() {
        ItemStack sample = sample();
        if (sample == null || sample.field_77994_a < 1 || sample.field_77994_a > sample.func_77976_d()) {
            throw new IllegalArgumentException("请放入研究物品，数量须在该物品的堆叠范围内");
        }
        if (voltage < 1 || (!station && ticks < 1)) {
            throw new IllegalArgumentException("研究电压和扫描耗时必须为正整数");
        }
        if (station && (computation < 1 || computation > Long.MAX_VALUE / 20 || computationRate < 1
            || computationRate > 0xffffffffffffL || amperage < 1 || amperage > 65535)) {
            throw new IllegalArgumentException("研究站总算力、算力/秒或电流超出范围");
        }
    }

    boolean sameSample(ItemStack other) {
        return other != null && GTUtility.areStacksEqual(sample(), other, true);
    }

    long stationMetadata() { return (computationRate << 16) | amperage; }

    NBTTagCompound toTag() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.func_74757_a("station", station);
        tag.func_74768_a("voltage", voltage);
        tag.func_74768_a("ticks", ticks);
        tag.func_74772_a("computation", computation);
        tag.func_74772_a("rate", computationRate);
        tag.func_74768_a("amperage", amperage);
        tag.func_74782_a("samples", RecipeDraft.writeItems(samples));
        return tag;
    }

    static AssemblyResearch fromTag(NBTTagCompound tag) {
        AssemblyResearch fields = new AssemblyResearch();
        fields.station = tag.func_74767_n("station");
        fields.voltage = tag.func_74762_e("voltage");
        fields.ticks = tag.func_74762_e("ticks");
        fields.computation = tag.func_74763_f("computation");
        fields.computationRate = tag.func_74763_f("rate");
        fields.amperage = tag.func_74762_e("amperage");
        RecipeDraft.readItems(tag.func_150295_c("samples", 10), fields.samples);
        return fields;
    }
}
