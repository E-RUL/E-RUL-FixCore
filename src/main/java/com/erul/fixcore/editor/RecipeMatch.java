package com.erul.fixcore.editor;

import net.minecraft.nbt.NBTTagCompound;

/** Prefer the original snapshot. A changed clock is safe only for a unique recipe. */
final class RecipeMatch<T> {
    private final NBTTagCompound saved;
    private final NBTTagCompound adjusted;
    private T exact;
    private T rescaled;
    private boolean ambiguous;

    RecipeMatch(NBTTagCompound saved) {
        this.saved = saved;
        adjusted = (NBTTagCompound) saved.func_74737_b();
    }

    void consider(T recipe, NBTTagCompound candidate) {
        if (saved.equals(candidate)) {
            if (exact != null) throw new IllegalStateException("多条原配方完全相同，无法唯一定位");
            exact = recipe;
            return;
        }
        if (exact != null || ambiguous) return;
        NBTTagCompound fields = saved.func_74775_l("recipe");
        int ticks = candidate.func_74775_l("recipe").func_74762_e("ticks");
        if (!fields.func_150297_b("ticks", 3) || ticks == fields.func_74762_e("ticks")) return;
        adjusted.func_74775_l("recipe").func_74768_a("ticks", ticks);
        // The assembly-line persistent hash can include the duration.
        if (saved.func_150297_b("hash", 3)) adjusted.func_74768_a("hash", candidate.func_74762_e("hash"));
        if (!adjusted.equals(candidate)) return;
        ambiguous = rescaled != null;
        rescaled = recipe;
    }

    T result() {
        if (exact != null) return exact;
        if (ambiguous) throw new IllegalStateException("忽略耗时后匹配到多条原配方，无法唯一定位");
        if (rescaled == null) throw new IllegalStateException("找不到原配方，可能已被其他版本修改");
        return rescaled;
    }
}
