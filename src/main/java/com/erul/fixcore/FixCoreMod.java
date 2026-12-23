package com.erul.fixcore;

import com.erul.fixcore.ae.CreativeCraftingModule;
import com.erul.fixcore.editor.RecipeConfiguration;
import com.erul.fixcore.editor.ServerRecipes;
import com.erul.fixcore.halo.Halo;
import com.erul.fixcore.item.TestItem;
import io.netty.buffer.Unpooled;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.network.FMLEventChannel;
import cpw.mods.fml.common.network.NetworkCheckHandler;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.internal.FMLProxyPacket;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.entity.player.EntityPlayerMP;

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
    public static final String RECIPE_CHANNEL = "erul:recipes";

    private static final Logger LOG = LogManager.getLogger(MODID);
    private File configDirectory;
    private FMLEventChannel recipeChannel;
    private ServerRecipes dedicatedRecipes;
    private byte[] recipeFingerprint;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (event.getSide().isClient()) com.erul.fixcore.item.CoreTooltips.register();
        if (Loader.isModLoaded("gregtech") && event.getSide().isClient()) com.erul.fixcore.nac.DispatchNei.init();
        Halo.register(configDirectory);
        recipeChannel = NetworkRegistry.INSTANCE.newEventDrivenChannel(RECIPE_CHANNEL);
        if (hasWorkbench()) {
            callEditor("register", new Class<?>[] { File.class, FMLEventChannel.class }, configDirectory, recipeChannel);
        } else if (FMLCommonHandler.instance().getSide().isServer()) {
            FMLCommonHandler.instance().bus().register(this);
        }
    }

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        if (hasWorkbench()) callEditor("loadRecipes", new Class<?>[0]);
        if (!FMLCommonHandler.instance().getSide().isServer()) return;
        dedicatedRecipes = new ServerRecipes(configDirectory.toPath());
        try {
            byte[] before = RecipeConfiguration.fingerprint(configDirectory.toPath());
            dedicatedRecipes.load();
            byte[] after = RecipeConfiguration.fingerprint(configDirectory.toPath());
            if (!Arrays.equals(before, after)) {
                throw new IllegalStateException("FixCore recipe configuration changed during server startup");
            }
            recipeFingerprint = after;
            LOG.info("Loaded dedicated server recipe configuration");
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read the dedicated server recipe configuration", failure);
        }
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        if (Loader.isModLoaded("Botania")) com.erul.fixcore.mana.ManaNetwork.reset();
        Halo.stop();
        if (hasWorkbench()) callEditor("unloadRecipes", new Class<?>[0]);
        recipeFingerprint = null;
        if (dedicatedRecipes != null) {
            dedicatedRecipes.unload();
            dedicatedRecipes = null;
        }
    }

    @Mod.EventHandler
    public void loadNac(cpw.mods.fml.common.event.FMLLoadCompleteEvent event) {
        if (!Loader.isModLoaded("gregtech")) return;
        com.erul.fixcore.nac.DispatchTile.loadPlans();
        if (event.getSide().isClient()) com.erul.fixcore.nac.DispatchNei.publish();
    }

    @NetworkCheckHandler
    public boolean checkRemoteVersion(Map<String, String> mods, Side remoteSide) {
        return remoteSide != Side.CLIENT || !FMLCommonHandler.instance().getSide().isServer()
            || Version.VERSION.equals(mods.get(MODID));
    }

    @SubscribeEvent
    public void playerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (recipeFingerprint == null || !(event.player instanceof EntityPlayerMP)) return;
        byte[] warning = dedicatedRecipes.warning().getBytes(StandardCharsets.UTF_8);
        recipeChannel.sendTo(new FMLProxyPacket(Unpooled.copiedBuffer(recipeFingerprint, warning), RECIPE_CHANNEL),
            (EntityPlayerMP) event.player);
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
        TestItem.register();
        if (Loader.isModLoaded("gregtech")) com.erul.fixcore.nac.NacModule.register();
        if (Loader.isModLoaded("Botania")) com.erul.fixcore.mana.ManaNetwork.register();
        if (Loader.isModLoaded("appliedenergistics2")) {
            CreativeCraftingModule.register();
        }
    }
}
