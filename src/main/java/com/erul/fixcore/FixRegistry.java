package com.erul.fixcore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.apache.logging.log4j.Logger;

import com.erul.fixcore.module.FissionTooltipModule;
import com.erul.fixcore.module.GtnlModListModule;
import com.erul.fixcore.module.GtnrDuplicateMixinModule;
import com.erul.fixcore.module.InfinityCellModule;
import com.erul.fixcore.module.Log4jThrowableModule;
import com.erul.fixcore.module.MessTechMetadataModule;
import com.erul.fixcore.module.TenkeiSoftMixinModule;
import com.erul.fixcore.module.TenkeiAe2RedirectModule;

/** Lists the compatibility fixes for the B pack. */
public final class FixRegistry {

    private static final List<FixModule> ALL = Collections.unmodifiableList(build());

    private FixRegistry() {}

    private static List<FixModule> build() {
        List<FixModule> list = new ArrayList<>();
        // Order matters only for the startup table: JAR fixes first, then ENV ones.
        list.add(new GtnlModListModule());
        list.add(new FissionTooltipModule());
        list.add(new com.erul.fixcore.module.PumpQueueParallelModule());
        list.add(new com.erul.fixcore.module.BqWorkbenchModule());
        list.add(new InfinityCellModule());
        list.add(new Log4jThrowableModule());
        list.add(new MessTechMetadataModule());
        list.add(new GtnrDuplicateMixinModule());
        list.add(new TenkeiSoftMixinModule());
        list.add(new TenkeiAe2RedirectModule());
        return list;
    }

    public static List<FixModule> modules() {
        return ALL;
    }

    public static void report(Logger log) {
        List<FixModule> modules = modules();
        log.info(
            "===== {} {} (modid {}, {} 个补丁) =====",
            FixCoreMod.NAME,
            Version.VERSION,
            FixCoreMod.MODID,
            modules.size());
        int active = 0;
        int manual = 0;
        for (FixModule m : modules) {
            boolean on = m.applicable();
            String state;
            if (m.kind() == FixKind.JAR) {
                state = on ? "ACTIVE" : "SKIP  ";
                if (on) {
                    active++;
                }
            } else {
                state = on ? "MANUAL" : "SKIP  ";
                if (on) {
                    manual++;
                }
            }
            log.info("  [{}] {:<18} {}  {}", m.kind().label(), m.id(), state, m.title());
            if (on && m.note() != null && !m.note().isEmpty()) {
                log.info("        {}", m.note());
            }
        }
        log.info("  -> {} jar fix(es) active, {} env fix(es) pending", active, manual);
        if (manual > 0) {
            log.info("  -> env fixes are applied by the tools/ scripts (they must live outside mods/)");
        }
        log.info("===== {} ready =====", FixCoreMod.NAME);
    }
}
