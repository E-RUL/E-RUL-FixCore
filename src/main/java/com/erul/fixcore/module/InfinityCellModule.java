package com.erul.fixcore.module;

import com.erul.fixcore.FixKind;
import com.erul.fixcore.FixModule;
import com.erul.fixcore.Probe;

public final class InfinityCellModule implements FixModule {
    public String id() { return "apeiron-infinity-cell"; }
    public String title() { return "Apeiron 与 AE2 Infinity Cell 兼容"; }
    public FixKind kind() { return FixKind.JAR; }
    public String[] requiredMods() { return new String[] { "apeiron", "aeinfinitycell" }; }
    public boolean applicable() { return Probe.modLoaded("apeiron") && Probe.modLoaded("aeinfinitycell"); }
    public String note() { return "恢复 Apeiron 期待的注入入口，修复 NEI 物品筛选线程报错"; }
}
