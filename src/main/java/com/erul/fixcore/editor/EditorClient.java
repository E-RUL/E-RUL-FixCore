package com.erul.fixcore.editor;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLEventChannel;
import cpw.mods.fml.common.network.FMLNetworkEvent.ClientCustomPacketEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent.ClientDisconnectionFromServerEvent;
import betterquesting.api2.client.gui.controls.PanelButton;
import betterquesting.api2.client.gui.misc.GuiRectangle;
import betterquesting.api2.client.gui.panels.content.PanelTextBox;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import gregtech.api.recipe.RecipeCategory;
import gregtech.api.util.GTRecipe;
import java.util.Collection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ExecutionException;
import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.network.NetworkManager;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.ChatComponentText;
import net.minecraftforge.client.ClientCommandHandler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Client-only bootstrap for the workstation and the existing quest command. */
public final class EditorClient {
    private static final Logger LOG = LogManager.getLogger("erulfixcore");
    private static final Minecraft MC = Minecraft.func_71410_x();
    private static RecipeOverrides recipes;
    private static InfusionOverrides infusions;
    private static CraftingOverrides crafting;
    private static final Queue<FutureTask<?>> infusionEdits = new ConcurrentLinkedQueue<>();
    private boolean queued;
    private boolean questsOnly;
    private FutureTask<List<String>> recipeReload;
    private final Path config;
    private volatile RemoteRecipes pendingRemoteRecipes;
    private volatile NetworkManager disconnected;
    private NetworkManager activeRemote;

    private EditorClient(Path config) {
        this.config = config;
    }

    public static void register(File configDirectory, FMLEventChannel recipeChannel) {
        if (Loader.isModLoaded("NotEnoughItems")) {
            QuestNeiScreen.register();
            crafting = new CraftingOverrides(configDirectory.toPath());
        }
        if (Loader.isModLoaded("gregtech") && Loader.isModLoaded("NotEnoughItems")) {
            recipes = new RecipeOverrides(configDirectory.toPath());
            RecipeWorkbench.registerNei();
            if (Loader.isModLoaded("Thaumcraft") && Loader.isModLoaded("aspectrecipeindex")) {
                infusions = new InfusionOverrides(configDirectory.toPath());
            }
        }
        EditorClient client = new EditorClient(configDirectory.toPath());
        recipeChannel.register(client);
        FMLCommonHandler.instance().bus().register(client);
        client.registerCommand("erul", false);
        client.registerCommand("erulbq", true);
        if (recipes != null || crafting != null) {
            client.registerReloadCommand("erulreloadrecipes", false);
            client.registerReloadCommand("erulapplyrecipes", true);
        }
    }

    public static void loadRecipes() {
        if (FMLCommonHandler.instance().getMinecraftServerInstance() instanceof IntegratedServer) {
            applyRecipes();
        }
    }

    private static void applyRecipes() {
        if (recipes != null) recipes.load();
        if (infusions != null) infusions.load();
        if (crafting != null) crafting.load();
    }

    public static void unloadRecipes() {
        FutureTask<?> edit;
        while ((edit = infusionEdits.poll()) != null) edit.cancel(false);
        if (infusions != null) infusions.unload();
        if (recipes != null) recipes.unload();
        if (crafting != null) crafting.unload();
    }

    @SubscribeEvent
    public void enteredWorld(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(FMLCommonHandler.instance().getMinecraftServerInstance() instanceof IntegratedServer)) return;
        String warning = ServerRecipes.warning(recipes, infusions, crafting);
        if (!warning.isEmpty()) event.player.func_145747_a(recipeWarning("本地世界", warning));
    }

    private static ChatComponentText recipeWarning(String source, String warning) {
        return new ChatComponentText("§c[FixCore] §e" + source + "已跳过未能载入的" + warning + "。详情见对应日志。");
    }

    @SubscribeEvent
    public void receiveRecipeFingerprint(ClientCustomPacketEvent event) {
        ByteBuf buffer = event.packet.payload();
        byte[] fingerprint = new byte[RecipeConfiguration.FINGERPRINT_BYTES];
        if (buffer.readableBytes() < fingerprint.length) return;
        buffer.getBytes(buffer.readerIndex(), fingerprint);
        String warning = buffer.toString(buffer.readerIndex() + fingerprint.length,
            buffer.readableBytes() - fingerprint.length, StandardCharsets.UTF_8);
        pendingRemoteRecipes = new RemoteRecipes(event.manager, fingerprint, warning);
    }

    @SubscribeEvent
    public void disconnected(ClientDisconnectionFromServerEvent event) {
        disconnected = event.manager;
    }

    private void updateRemoteRecipes() {
        NetworkManager closed = disconnected;
        if (closed != null && activeRemote == closed) {
            activeRemote = null;
            resetRemoteRecipes();
        }
        RemoteRecipes incoming = pendingRemoteRecipes;
        if (incoming == null || activeRemote == incoming.network) return;
        if (incoming.network == closed) {
            pendingRemoteRecipes = null;
            return;
        }
        if (MC.func_147114_u() == null || MC.func_147114_u().func_147298_b() != incoming.network
            || MC.field_71439_g == null || MC.func_71356_B()) return;
        pendingRemoteRecipes = null;
        try {
            if (!Arrays.equals(incoming.fingerprint, RecipeConfiguration.fingerprint(config))) {
                incoming.network.func_150718_a(new ChatComponentText(
                    "流程毁灭配方配置与服务器不一致，请安装服务器提供的配套配置。"));
                return;
            }
            resetRemoteRecipes();
            applyRecipes();
            ServerRecipes.checkFiles(recipes, infusions, crafting);
            activeRemote = incoming.network;
            String local = ServerRecipes.warning(recipes, infusions, crafting);
            if (!incoming.warning.isEmpty())
                MC.field_71439_g.func_145747_a(recipeWarning("服务器", incoming.warning));
            if (!local.isEmpty() && !local.equals(incoming.warning))
                MC.field_71439_g.func_145747_a(recipeWarning("客户端", local));
            LOG.info("Loaded the matched multiplayer recipe configuration");
        } catch (IOException | RuntimeException | LinkageError failure) {
            LOG.error("Could not load the matched multiplayer recipe configuration", failure);
            resetRemoteRecipes();
            incoming.network.func_150718_a(new ChatComponentText("无法加载服务器配套配方，请检查客户端和修复核心版本。"));
        }
    }

    private static void resetRemoteRecipes() {
        if (infusions != null) infusions.reset();
        if (recipes != null) recipes.reset();
        if (crafting != null) crafting.unload();
    }

    private static final class RemoteRecipes {
        final NetworkManager network;
        final byte[] fingerprint;
        final String warning;

        RemoteRecipes(NetworkManager network, byte[] fingerprint, String warning) {
            this.network = network;
            this.fingerprint = fingerprint;
            this.warning = warning;
        }
    }

    public static Collection<GTRecipe> neiRecipes(RecipeCategory category, Collection<GTRecipe> rows) {
        Collection<GTRecipe> preview = recipes == null ? rows : recipes.neiRecipes(category, rows);
        if (infusions != null && Loader.isModLoaded("sciencenotleisure")) {
            preview = infusions.gtnlNeiRecipes(category, preview);
        }
        return preview;
    }

    public static List<Object> neiInfusions(List<Object> rows) {
        return infusions == null ? rows : infusions.neiRecipes(rows);
    }

    public static List<IRecipe> neiCrafting(List<IRecipe> rows) {
        return crafting == null ? rows : crafting.preview(rows);
    }

    static EyeOfHarmonyConditions.Settings neiEyeConditions(tectech.recipe.EyeOfHarmonyRecipe recipe) {
        return recipes == null ? null : recipes.neiEyeConditions(recipe);
    }

    static boolean hasInfusions() { return infusions != null; }

    static void openInfusions(GuiScreen parent) {
        if (hasInfusions() && canEditRecipes()) {
            MC.func_147108_a(new InfusionWorkbench(parent, infusions).withNei());
        }
    }

    static <T> FutureTask<T> submitInfusionEdit(Callable<T> edit) {
        FutureTask<T> task = new FutureTask<>(edit);
        infusionEdits.add(task);
        return task;
    }

    @SubscribeEvent
    public void infusionTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        FutureTask<?> edit;
        while ((edit = infusionEdits.poll()) != null) edit.run();
    }

    static boolean canEditRecipes() {
        IntegratedServer server = MC.func_71401_C();
        return MC.field_71439_g != null && MC.func_71356_B() && server != null && !server.func_71344_c();
    }

    private void registerCommand(String name, boolean quests) {
        ClientCommandHandler.instance.func_71560_a(new CommandBase() {
            public int compareTo(Object other) { return 0; }
            public String func_71517_b() { return name; }
            public String func_71518_a(ICommandSender sender) { return "/" + name + " - E-RUL 综合工作站"; }
            public int func_82362_a() { return 0; }
            public boolean func_71519_b(ICommandSender sender) { return true; }
            public void func_71515_b(ICommandSender sender, String[] args) {
                questsOnly = quests;
                queued = true;
            }
        });
    }

    private void registerReloadCommand(String command, boolean apply) {
        ClientCommandHandler.instance.func_71560_a(new CommandBase() {
            public int compareTo(Object other) { return 0; }
            public String func_71517_b() { return command; }
            public String func_71518_a(ICommandSender sender) { return "/" + command; }
            public int func_82362_a() { return 0; }
            public boolean func_71519_b(ICommandSender sender) { return true; }
            public void func_71515_b(ICommandSender sender, String[] args) {
                if (!canEditRecipes() || args.length != 0) {
                    sender.func_145747_a(new ChatComponentText("请在本地单人世界输入 /" + command));
                    return;
                }
                if (recipeReload != null) {
                    sender.func_145747_a(new ChatComponentText("配方重载正在进行"));
                    return;
                }
                recipeReload = submitInfusionEdit(() -> {
                    List<String> result = new ArrayList<>();
                    if (recipes != null) result.addAll(recipes.reload(apply));
                    if (infusions != null) result.addAll(infusions.reload(apply));
                    if (crafting != null) result.add(crafting.reload(apply));
                    return result;
                });
                sender.func_145747_a(new ChatComponentText(apply ? "正在重载 E-RUL 配方…" : "正在检测待重载的配方…"));
            }
        });
    }

    private void showRecipeReload() {
        if (recipeReload == null || !recipeReload.isDone()) return;
        try {
            if (MC.field_71439_g != null && !recipeReload.isCancelled()) {
                for (String line : recipeReload.get()) MC.field_71439_g.func_145747_a(new ChatComponentText(line));
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException failure) {
            org.apache.logging.log4j.LogManager.getLogger("erulfixcore").error("Recipe reload interrupted", failure.getCause());
            if (MC.field_71439_g != null) MC.field_71439_g.func_145747_a(new ChatComponentText("§c配方重载中断，详情见日志"));
        } finally {
            recipeReload = null;
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        updateRemoteRecipes();
        showRecipeReload();
        if (!queued) return;
        queued = false;
        if (MC.field_71439_g == null) return;
        Workstation home = new Workstation(MC.field_71462_r);
        MC.func_147108_a(questsOnly ? new NativeChapterDesigner(home, null).withNei() : home);
    }

    private static final class Workstation extends WorkbenchScreen {
        Workstation(GuiScreen parent) { super(parent); }

        @Override public void initPanel() {
            super.initPanel();
            int width = getTransform().getWidth();
            int x = (width - 160) / 2;
            addPanel(new PanelTextBox(new GuiRectangle(x, 16, 160, 18), "§bE-RUL 综合工作站"));
            addPanel(new PanelButton(new GuiRectangle(x, 42, 160, 22), 0, "BQ 任务工作台")
                .setClickAction(button -> MC.func_147108_a(new NativeChapterDesigner(this, null).withNei())));
            boolean enabled = recipes != null && canEditRecipes();
            PanelButton recipeButton = new PanelButton(new GuiRectangle(x, 70, 160, 22), 1,
                enabled ? "GT 机器配方" : "GT 机器配方（仅限单人）");
            recipeButton.setEnabled(enabled);
            recipeButton.setClickAction(button -> {
                if (canEditRecipes()) MC.func_147108_a(new RecipeWorkbench(this, recipes));
            });
            addPanel(recipeButton);
            if (hasInfusions()) {
                PanelButton infusion = new PanelButton(new GuiRectangle(x, 98, 160, 22), 2, "奥术注魔配方");
                infusion.setEnabled(enabled);
                infusion.setClickAction(button -> openInfusions(this));
                addPanel(infusion);
            }
            if (crafting != null) {
                int y = hasInfusions() ? 126 : 98;
                PanelButton workbench = new PanelButton(new GuiRectangle(x, y, 160, 22), 3, "工作台合成配方");
                workbench.setEnabled(canEditRecipes());
                workbench.setClickAction(button -> {
                    if (canEditRecipes()) MC.func_147108_a(new CraftingWorkbench(this, crafting).withNei());
                });
                addPanel(workbench);
            }
        }
    }
}
