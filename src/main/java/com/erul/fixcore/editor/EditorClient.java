package com.erul.fixcore.editor;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import betterquesting.api2.client.gui.controls.PanelButton;
import betterquesting.api2.client.gui.misc.GuiRectangle;
import betterquesting.api2.client.gui.panels.content.PanelTextBox;
import java.io.File;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraftforge.client.ClientCommandHandler;

/** Client-only bootstrap for the workstation and the existing quest command. */
public final class EditorClient {
    private static final Minecraft MC = Minecraft.func_71410_x();
    private static RecipeOverrides recipes;
    private boolean queued;
    private boolean questsOnly;

    public static void register(File configDirectory) {
        if (Loader.isModLoaded("gregtech") && Loader.isModLoaded("NotEnoughItems")) {
            recipes = new RecipeOverrides(configDirectory.toPath());
            RecipeWorkbench.registerNei();
        }
        EditorClient client = new EditorClient();
        FMLCommonHandler.instance().bus().register(client);
        client.registerCommand("erul", false);
        client.registerCommand("erulbq", true);
    }

    public static void loadRecipes() {
        if (recipes != null && FMLCommonHandler.instance().getMinecraftServerInstance() instanceof IntegratedServer) {
            recipes.load();
        }
    }

    public static void unloadRecipes() {
        if (recipes != null) recipes.unload();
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

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !queued) return;
        queued = false;
        if (MC.field_71439_g == null) return;
        Workstation home = new Workstation(MC.field_71462_r);
        MC.func_147108_a(questsOnly ? new QuestWorkbench(home) : home);
    }

    private static final class Workstation extends WorkbenchScreen {
        Workstation(GuiScreen parent) { super(parent); }

        @Override public void initPanel() {
            super.initPanel();
            int width = getTransform().getWidth();
            int x = (width - 160) / 2;
            addPanel(new PanelTextBox(new GuiRectangle(x, 16, 160, 18), "§bE-RUL 综合工作站"));
            addPanel(new PanelButton(new GuiRectangle(x, 42, 160, 22), 0, "BQ 任务工作台")
                .setClickAction(button -> MC.func_147108_a(new QuestWorkbench(this))));
            boolean enabled = recipes != null && canEditRecipes();
            PanelButton recipeButton = new PanelButton(new GuiRectangle(x, 70, 160, 22), 1,
                enabled ? "GT 机器配方" : "GT 机器配方（仅限单人）");
            recipeButton.setEnabled(enabled);
            recipeButton.setClickAction(button -> {
                if (canEditRecipes()) MC.func_147108_a(new RecipeWorkbench(this, recipes));
            });
            addPanel(recipeButton);
        }
    }
}
