package com.erul.fixcore.editor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.StatCollector;

final class RecipeReloadReport {
    private final List<String> lines = new ArrayList<>();
    private final List<String> failures = new ArrayList<>();

    boolean failed() { return !failures.isEmpty(); }

    void failure(String label, Throwable error) {
        String reason = error.getMessage();
        failures.add("§c失败 §r" + label + " · " + (reason == null ? error.getClass().getSimpleName() : reason));
    }

    void finish(String pool, NBTTagList before, NBTTagList after, boolean infusion, boolean apply) {
        Map<Object, NBTTagCompound> old = index(before, infusion);
        Map<Object, NBTTagCompound> next = index(after, infusion);
        int start = lines.size();
        next.forEach((id, row) -> {
            if (row.equals(old.get(id))) return;
            boolean custom = custom(row, infusion);
            String action = custom ? (old.containsKey(id) ? "更新自定义配方" : "新增自定义配方")
                : "修改原版配方";
            lines.add(status(apply) + action + " · " + label(row, infusion));
        });
        old.forEach((id, row) -> {
            if (next.containsKey(id)) return;
            String action = custom(row, infusion) ? "删除自定义配方" : "恢复原版配方";
            lines.add(status(apply) + action + " · " + label(row, infusion));
        });
        int count = lines.size() - start;
        String summary = count == 0 ? "没有待生效的改动" : count + (apply ? " 项已生效" : " 项待生效");
        if (failed()) summary = apply ? "重载失败，已回退" : summary + "，检测到问题";
        lines.add(0, pool + " · " + summary);
        lines.addAll(failures);
    }

    private String status(boolean apply) {
        if (!apply) return "§e待重载 §r";
        return failed() ? "§e已保留原运行状态 §r" : "§a成功 §r";
    }

    List<String> lines() { return lines; }

    static Map<Object, NBTTagCompound> index(NBTTagList list, boolean infusion) {
        Map<Object, NBTTagCompound> rows = new LinkedHashMap<>();
        for (int i = 0; i < list.func_74745_c(); i++) {
            NBTTagCompound row = list.func_150305_b(i);
            Object key = infusion ? row.func_74779_i("id")
                : java.util.Arrays.asList(row.func_74779_i("map"), row.func_74779_i("custom"), row.func_74775_l("base"));
            rows.put(key, row);
        }
        return rows;
    }

    private static boolean custom(NBTTagCompound row, boolean infusion) {
        return infusion ? !row.func_150297_b("original", 10) : row.func_150297_b("custom", 8);
    }

    static String label(NBTTagCompound row, boolean infusion) {
        String pool = infusion ? "奥术注魔" : StatCollector.func_74838_a(row.func_74779_i("map"));
        NBTTagCompound draft = row.func_74775_l("draft");
        String id = row.func_74779_i(infusion ? "id" : "custom");
        try {
            if (infusion) {
                InfusionDraft data = InfusionDraft.fromTag(draft);
                if (data.output != null) pool += " · " + data.output.func_77946_l().func_82833_r();
            } else if (draft.func_150297_b("itemOutputs", 9)) {
                RecipeDraft data = RecipeDraft.fromTag(draft);
                if (!data.itemOutputs.isEmpty() && data.itemOutputs.get(0) != null) {
                    pool += " · " + data.itemOutputs.get(0).func_77946_l().func_82833_r();
                } else if (!data.fluidOutputs.isEmpty() && data.fluidOutputs.get(0) != null) {
                    pool += " · " + data.fluidOutputs.get(0).getLocalizedName();
                }
            }
        } catch (RuntimeException ignored) {
            // The row may itself be malformed. Keep its pool and ID in the report.
        }
        return id.isEmpty() ? pool : pool + " [" + id.substring(0, Math.min(8, id.length())) + "]";
    }
}
