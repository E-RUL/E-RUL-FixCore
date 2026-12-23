package com.erul.fixcore;

import java.util.ArrayList;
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
        List<String> names = new ArrayList<>();
        names.add("MixinBlockStacking");
        names.add("MixinDroppedBlockStacking");
        names.add("MixinHaloDrops");
        names.add("HaloLivingAccess");
        names.add("HaloPotionAccess");
        names.add("HaloDropAccess");
        names.add("HaloBlockDrops");
        names.add("MixinHaloNoAggro");
        names.add("MixinHaloLegacyNoAggro");
        names.add("MixinHaloServerReach");
        names.add("MixinHaloContainerReach");
        names.add("MixinHaloHandHarvest");
        names.add("MixinHaloVirtualHand");
        if (cpw.mods.fml.relauncher.FMLLaunchHandler.side().isClient()) {
            names.add("MixinNacCasingIcon");
            names.add("MixinHaloVertical");
            names.add("MixinHaloBlockReach");
        }
        if (loadedCoreMods.contains("club.heiqi.qz_miner.mixins.QzMinerEarlyMixinLoader")) {
            names.add("MixinQzMinerServerTick");
        }
        return names;
    }

    @Override
    public String[] getASMTransformerClass() {
        return new String[] { "com.erul.fixcore.TenkeiEyeOfHarmonyTransformer",
            "com.erul.fixcore.PatternEncodingTransformer", "com.erul.fixcore.HaloTransformer" };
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
