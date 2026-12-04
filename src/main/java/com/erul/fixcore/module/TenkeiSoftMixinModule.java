package com.erul.fixcore.module;

import com.erul.fixcore.FixKind;
import com.erul.fixcore.FixModule;
import com.erul.fixcore.Probe;

/**
 * TenkeiTech redirects the same call site in tectech's {@code MTEEyeOfHarmony.processRecipe} as
 * Apeiron ({@code MTEHatchInputBus -> ItemStack[]}), both at priority 1000. Mixin resolves that by
 * skipping the later redirect with a warning — but tenkeitech declares {@code defaultRequire: 1}, so
 * the skip is reported as a critical injection failure and takes tectech (and everything depending on
 * it) down with it.
 *
 * <p>The core transformer makes this one redirect optional in memory before Mixin reads it.
 */
public class TenkeiSoftMixinModule implements FixModule {

    @Override
    public String id() {
        return "tenkei-soft-mixin";
    }

    @Override
    public String title() {
        return "TenkeiTech 注入失败降级";
    }

    @Override
    public FixKind kind() {
        return FixKind.JAR;
    }

    @Override
    public String[] requiredMods() {
        return new String[] { "tenkeitech", "apeiron" };
    }

    @Override
    public String[] branches() {
        return new String[] { "B" };
    }

    @Override
    public boolean applicable() {
        return Probe.modLoaded("tenkeitech") && Probe.modLoaded("apeiron");
    }

    @Override
    public String note() {
        return "启动时在内存中将和谐之眼的冲突 @Redirect 设为可选，保留 Apeiron 的输入处理";
    }
}
