package com.erul.fixcore.editor;

import betterquesting.api.client.gui.misc.INeedsRefresh;
import betterquesting.api2.client.gui.misc.GuiRectangle;
import codechicken.nei.ItemPanels;
import codechicken.nei.KeyManager;
import codechicken.nei.NEIClientConfig;
import codechicken.nei.PanelWidget;
import codechicken.nei.VisiblityData;
import codechicken.nei.api.API;
import codechicken.nei.api.INEIGuiHandler;
import codechicken.nei.guihook.GuiContainerManager;
import codechicken.nei.guihook.IGuiClientSide;
import codechicken.nei.guihook.IGuiHandleMouseWheel;
import codechicken.nei.guihook.IContainerInputHandler;
import codechicken.nei.guihook.IContainerObjectHandler;
import codechicken.nei.recipe.GuiCraftingRecipe;
import codechicken.nei.recipe.GuiUsageRecipe;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/** Hosts BQ controls inside an empty client container for NEI's native item panel. */
final class QuestNeiScreen extends GuiContainer implements IGuiClientSide, IGuiHandleMouseWheel, INeedsRefresh {
    private final WorkbenchScreen content;
    private int contentWidth;
    private GuiRectangle frame;

    QuestNeiScreen(WorkbenchScreen content) {
        super(new Container() {
            @Override public boolean func_75145_c(EntityPlayer player) { return true; }
        });
        this.content = content;
    }

    static void register() {
        API.registerNEIGuiHandler(new INEIGuiHandler() {
            @Override public VisiblityData modifyVisiblity(GuiContainer gui, VisiblityData data) {
                if (gui instanceof QuestNeiScreen) {
                    data.enableDeleteMode = false;
                    data.showUtilityButtons = false;
                    if (((QuestNeiScreen) gui).frame == null) data.showBookmarkPanel = false;
                    // NEI gates the item panel and search on space to the left by default.
                    data.showWidgets = true;
                    data.showSearchSection = true;
                }
                return data;
            }

            @Override public boolean handleDragNDrop(GuiContainer gui, int x, int y, ItemStack stack, int button) {
                if (!(gui instanceof QuestNeiScreen)) return false;
                QuestNeiScreen host = (QuestNeiScreen) gui;
                if (host.frame == null) return host.content.acceptDrop(x, y, stack, button);
                // NEI passes the panel's dragged stack for ghost drops and a copy for carried items.
                if (button != 0 || stack != ItemPanels.itemPanel.draggedStack && stack != ItemPanels.bookmarkPanel.draggedStack
                    || !host.content.acceptDrop(x, y, stack, button)) return false;
                stack.field_77994_a = 0;
                return true;
            }
        });
        GuiContainerManager.addInputHandler(new DropOnRelease());
        GuiContainerManager.addObjectHandler(new IContainerObjectHandler() {
            @Override public ItemStack getStackUnderMouse(GuiContainer gui, int x, int y) {
                InfusionWorkbench infusion = infusion(gui);
                return infusion == null ? null : infusion.stackAt(x, y);
            }
            @Override public boolean shouldShowTooltip(GuiContainer gui) { return true; }
            @Override public boolean objectUnderMouse(GuiContainer gui, int x, int y) { return false; }
            @Override public void guiTick(GuiContainer gui) {}
            @Override public void refresh(GuiContainer gui) {}
            @Override public void load(GuiContainer gui) {}
        });
    }

    private static InfusionWorkbench infusion(GuiContainer gui) {
        if (!(gui instanceof QuestNeiScreen)) return null;
        WorkbenchScreen workbench = ((QuestNeiScreen) gui).content;
        return workbench instanceof InfusionWorkbench ? (InfusionWorkbench) workbench : null;
    }

    @Override public void func_73866_w_() {
        int contentHeight = field_146295_m - 22;
        frame = content.neiFrame(field_146294_l, contentHeight);
        if (frame != null) {
            contentWidth = field_146294_l;
            field_146999_f = frame.getWidth();
            field_147000_g = frame.getHeight();
        } else {
            int sidebar = Math.max(90, Math.min(180, field_146294_l / 5));
            contentWidth = field_146294_l - sidebar;
            // The task workspace fills the space reserved for the hidden bookmark panel.
            field_146999_f = Math.max(1, contentWidth - sidebar);
            field_147000_g = contentHeight;
        }
        EntityPlayer player = field_146297_k.field_71439_g;
        Container previous = player.field_71070_bA;
        try {
            super.func_73866_w_();
        } finally {
            player.field_71070_bA = previous;
        }
        field_147003_i = frame == null ? 0 : frame.getX();
        field_147009_r = frame == null ? 0 : frame.getY();
        content.func_146280_a(field_146297_k, contentWidth, contentHeight);
    }

    @Override protected void func_146976_a(float tick, int x, int y) {
        if (frame != null) GL11.glDisable(GL11.GL_LIGHTING);
        content.func_73863_a(x, y, tick);
    }

    @Override protected void func_73864_a(int x, int y, int button) {
        InfusionWorkbench infusion = infusion(this);
        if (button == 1 && infusion != null && infusion.clearSlot(x, y)) return;
        // NEI injects its input callbacks into GuiContainer's implementations.
        if (!GuiContainerManager.getManager(this).mouseClicked(x, y, button)) {
            content.onMouseClick(x, y, button);
        }
    }

    @Override protected void func_146286_b(int x, int y, int button) {
        if (!GuiContainerManager.getManager(this).overrideMouseUp(x, y, button)) {
            content.onMouseRelease(x, y, button);
        }
    }

    @Override protected void func_73869_a(char character, int key) {
        if (frame != null && NEIClientConfig.isEnabled()) {
            GuiContainerManager input = GuiContainerManager.getManager(this);
            if (input.firstKeyTyped(character, key)) return;
            if (input.lastKeyTyped(key, character)) return;
            if (!NEIClientConfig.isHidden() && openNeiLookup(key)) return;
        }
        content.func_73869_a(character, key);
    }

    private boolean openNeiLookup(int code) {
        boolean crafting = code > 0 && code == KeyManager.getKeyCode("recipe.recipe");
        if (!crafting && (code <= 0 || code != KeyManager.getKeyCode("recipe.usage"))) return false;
        ItemStack hovered = GuiContainerManager.getStackMouseOver(this);
        if (hovered == null) return false;
        return crafting ? GuiCraftingRecipe.openRecipeGui("item", hovered)
            : GuiUsageRecipe.openRecipeGui("item", hovered);
    }
    @Override protected void func_146984_a(Slot slot, int id, int button, int mode) {}
    @Override public boolean func_73868_f() { return false; }

    @Override public void mouseScrolled(int scroll) {
        int x = Mouse.getEventX() * field_146294_l / field_146297_k.field_71443_c;
        int y = field_146295_m - Mouse.getEventY() * field_146295_m / field_146297_k.field_71440_d - 1;
        // NEI forwards the hardware sign, while BQ expects positive for wheel-down.
        if (frame == null ? x < contentWidth : frame.contains(x, y)) content.onMouseScroll(x, y, -scroll);
    }

    @Override public void func_73876_c() {
        super.func_73876_c();
        content.func_73876_c();
    }

    @Override public void func_146281_b() { content.func_146281_b(); }

    @Override public void refreshGui() {
        if (content instanceof INeedsRefresh) ((INeedsRefresh) content).refreshGui();
    }

    private static final class DropOnRelease implements IContainerInputHandler {
        @Override public void onMouseUp(GuiContainer gui, int x, int y, int button) {
            if (!(gui instanceof QuestNeiScreen) || button != 0) return;
            QuestNeiScreen host = (QuestNeiScreen) gui;
            if (!drop(host, ItemPanels.itemPanel, x, y) && host.frame != null) {
                drop(host, ItemPanels.bookmarkPanel, x, y);
            }
        }

        private static boolean drop(QuestNeiScreen host, PanelWidget panel, int x, int y) {
            if (panel.draggedStack == null || !host.content.acceptDrop(x, y, panel.draggedStack, 0)) return false;
            panel.draggedStack = null;
            return true;
        }

        @Override public boolean keyTyped(GuiContainer gui, char character, int key) { return false; }
        @Override public void onKeyTyped(GuiContainer gui, char character, int key) {}
        @Override public boolean lastKeyTyped(GuiContainer gui, char character, int key) { return false; }
        @Override public boolean mouseClicked(GuiContainer gui, int x, int y, int button) { return false; }
        @Override public void onMouseClicked(GuiContainer gui, int x, int y, int button) {}
        @Override public boolean mouseScrolled(GuiContainer gui, int x, int y, int scroll) { return false; }
        @Override public void onMouseScrolled(GuiContainer gui, int x, int y, int scroll) {}
        @Override public void onMouseDragged(GuiContainer gui, int x, int y, int button, long elapsed) {}
    }
}
