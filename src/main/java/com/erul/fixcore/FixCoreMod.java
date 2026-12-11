package com.erul.fixcore;

import com.erul.fixcore.ae.CreativeCraftingModule;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;

/**
 * Entry point of the E-RUL private pack fix core.
 *
 * <p>The core does not implement fixes itself. Every fix is a {@link FixModule} registered in
 * {@link FixRegistry}; the actual bytecode work lives in {@code com.erul.fixcore.mixin} and is listed in
 * {@code mixins.erulfixcore.json}. Adding a fix therefore never touches this class.
 */
@Mod(
    modid = FixCoreMod.MODID,
    name = FixCoreMod.NAME,
    version = Version.VERSION,
    dependencies = "after:gregtech;after:MessTech;after:appliedenergistics2",
    acceptableRemoteVersions = "*")
public class FixCoreMod {

    public static final String MODID = "erulfixcore";
    public static final String NAME = "E-RUL FixCore";

    private static final Logger LOG = LogManager.getLogger(MODID);
    private File configDirectory;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (hasWorkbench()) callEditor("register", new Class<?>[] { File.class }, configDirectory);
    }

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        if (hasWorkbench()) callEditor("loadRecipes", new Class<?>[0]);
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        if (hasWorkbench()) callEditor("unloadRecipes", new Class<?>[0]);
    }

    private static boolean hasWorkbench() {
        return FMLCommonHandler.instance().getSide().isClient()
            && Loader.isModLoaded("betterquesting");
    }

    private static void callEditor(String method, Class<?>[] types, Object... arguments) {
        try {
            Class.forName("com.erul.fixcore.editor.EditorClient").getMethod(method, types).invoke(null, arguments);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot initialize E-RUL workstation", failure);
        }
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        configDirectory = event.getModConfigurationDirectory();
        FixRegistry.report(LOG);
        if (Loader.isModLoaded("appliedenergistics2")) {
            CreativeCraftingModule.register();
        }
    }
}
