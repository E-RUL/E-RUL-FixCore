package com.erul.fixcore;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.gtnewhorizon.gtnhmixins.IEarlyMixinLoader;
import cpw.mods.fml.relauncher.IFMLLoadingPlugin;

/** Registers the B compatibility patches before Forge initializes the mods. */
public class FixCorePlugin implements IFMLLoadingPlugin, IEarlyMixinLoader {

    @Override
    public String getMixinConfig() {
        return "mixins.erulfixcore.early.json";
    }

    @Override
    public List<String> getMixins(Set<String> loadedCoreMods) {
        return loadedCoreMods.contains("club.heiqi.qz_miner.mixins.QzMinerEarlyMixinLoader")
                ? Collections.singletonList("MixinQzMinerServerTick") : Collections.emptyList();
    }

    @Override
    public String[] getASMTransformerClass() {
        return new String[] { "com.erul.fixcore.TenkeiEyeOfHarmonyTransformer" };
    }

    @Override
    public String getModContainerClass() {
        return null;
    }

    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> data) {}

    @Override
    public String getAccessTransformerClass() {
        return null;
    }
}
