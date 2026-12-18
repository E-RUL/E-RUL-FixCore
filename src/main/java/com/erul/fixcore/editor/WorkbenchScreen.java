package com.erul.fixcore.editor;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;
import betterquesting.api2.client.gui.GuiScreenCanvas;
import betterquesting.api2.client.gui.panels.CanvasEmpty;
import betterquesting.api2.client.gui.panels.IGuiPanel;
import betterquesting.api2.client.gui.misc.GuiRectangle;
import betterquesting.api2.client.gui.themes.presets.PresetTexture;
import betterquesting.api2.client.gui.panels.content.PanelGeneric;
import java.util.function.Consumer;
import net.minecraft.item.ItemStack;
import java.util.ArrayList;
import java.util.List;
/** Balance the SDL text-input lifetime for every workbench screen, including rebuilds. */
public class WorkbenchScreen extends GuiScreenCanvas {
 private boolean textInput;
 private final List<IGuiPanel> searchResults = new ArrayList<>();
 private final List<DropTarget> dropTargets = new ArrayList<>();
 private GuiScreen host;
 public WorkbenchScreen(GuiScreen parent){super(parent);}
 @Override public void initPanel() {
     super.initPanel();
     searchResults.clear();
     dropTargets.clear();
     // Let popup and tool controls handle right-clicks before suppressing BQ's background back action.
     addPanel(new CanvasEmpty(new GuiRectangle(0, 0, 0, 0, 1)) {
         @Override public boolean onMouseClick(int x, int y, int button) { return button == 1; }
     });
     Keyboard.enableRepeatEvents(true);
     if (!textInput) {
         textInput = true;
         invoke("beginTextInput", false);
     }
 }
 final GuiScreen withNei() {
     if (host == null && cpw.mods.fml.common.Loader.isModLoaded("NotEnoughItems")) host = new QuestNeiScreen(this);
     return presentedScreen();
 }
 final GuiScreen presentedScreen() { return host == null ? this : host; }

 GuiRectangle neiFrame(int width, int height) { return null; }
 ItemStack stackAt(int x, int y) { return null; }
 boolean clearSlot(int x, int y) { return false; }

 final void dropTarget(GuiRectangle rect, Consumer<ItemStack> accept) {
     dropTargets.add(new DropTarget(rect, accept));
 }

 boolean acceptDrop(int x, int y, ItemStack stack, int button) {
     if (stack == null || stack.func_77973_b() == null) return false;
     for (DropTarget drop : dropTargets) {
         if (drop.rect.contains(x, y)) {
             drop.accept.accept(stack.func_77946_l());
             return true;
         }
     }
     return false;
 }

 final void background(int x, int y, int w, int h, PresetTexture texture) {
     addPanel(new PanelGeneric(new GuiRectangle(x, y, w, h), texture.getTexture()));
 }

 private static final class DropTarget {
     final GuiRectangle rect;
     final Consumer<ItemStack> accept;
     DropTarget(GuiRectangle rect, Consumer<ItemStack> accept) { this.rect = rect; this.accept = accept; }
 }
 protected void replaceSearchResults(Runnable addResults) {
     searchResults.forEach(this::removePanel);
     searchResults.clear();
     int first = getChildren().size();
     addResults.run();
     searchResults.addAll(getChildren().subList(first, getChildren().size()));
 }
 @Override public void func_146281_b(){try{super.func_146281_b();}finally{if(textInput){textInput=false;invoke("endTextInput",true);}}}
 private static void invoke(String method,boolean arg){try{Class<?> handler=Class.forName("me.eigenraven.lwjgl3ify.client.TextFieldHandler");if(arg)handler.getMethod(method,Class.forName("net.minecraft.client.gui.GuiTextField")).invoke(null,new Object[]{null});else handler.getMethod(method).invoke(null);}catch(ClassNotFoundException absent){}catch(ReflectiveOperationException failure){throw new IllegalStateException("Text input lifecycle failed",failure);}}
}
