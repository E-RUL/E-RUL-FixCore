package com.erul.fixcore.editor;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import betterquesting.api2.client.gui.controls.PanelButton;
import betterquesting.api2.client.gui.misc.GuiRectangle;
import betterquesting.api2.client.gui.panels.content.PanelTextBox;
import java.io.File;
import gregtech.api.recipe.RecipeCategory;
import gregtech.api.util.GTRecipe;
import java.util.Collection;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ExecutionException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.ChatComponentText;
import net.minecraftforge.client.ClientCommandHandler;

/** Client-only bootstrap for the workstation and the existing quest command. */
public final class EditorClient {
    private static final Minecraft MC = Minecraft.func_71410_x();
    private static RecipeOverrides recipes;
    private static InfusionOverrides infusions;
    private static final Queue<FutureTask<?>> infusionEdits = new ConcurrentLinkedQueue<>();
    private boolean queued;
    private boolean questsOnly;
    private FutureTask<List<String>> recipeReload;

    public static void register(File configDirectory) {
        if (Loader.isModLoaded("NotEnoughItems")) QuestNeiScreen.register();
        if (Loader.isModLoaded("gregtech") && Loader.isModLoaded("NotEnoughItems")) {
            recipes = new RecipeOverrides(configDirectory.toPath());
            RecipeWorkbench.registerNei();
            if (Loader.isModLoaded("Thaumcraft") && Loader.isModLoaded("aspectrecipeindex")) {
                infusions = new InfusionOverrides(configDirectory.toPath());
            }
        }
        EditorClient client = new EditorClient();
        FMLCommonHandler.instance().bus().register(client);
        client.registerCommand("erul", false);
        client.registerCommand("erulbq", true);
        if (recipes != null) {
            client.registerReloadCommand("erulreloadrecipes", false);
            client.registerReloadCommand("erulapplyrecipes", true);
        }
    }

    public static void loadRecipes() {
        if (recipes != null && FMLCommonHandler.instance().getMinecraftServerInstance() instanceof IntegratedServer) {
            recipes.load();
            if (infusions != null) infusions.load();
        }
    }

    public static void unloadRecipes() {
        FutureTask<?> edit;
        while ((edit = infusionEdits.poll()) != null) edit.cancel(false);
        if (infusions != null) infusions.unload();
        if (recipes != null) recipes.unload();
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
                    List<String> result = new ArrayList<>(recipes.reload(apply));
                    if (infusions != null) result.addAll(infusions.reload(apply));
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
        }
    }
}
