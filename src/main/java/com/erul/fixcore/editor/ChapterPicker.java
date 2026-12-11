package com.erul.fixcore.editor;
import java.util.*;import java.util.function.Consumer;import net.minecraft.client.gui.GuiScreen;import betterquesting.questing.QuestLineDatabase;import betterquesting.api.questing.IQuestLine;import betterquesting.api2.utils.QuestTranslation;import betterquesting.api2.client.gui.controls.PanelButton;import betterquesting.api2.client.gui.misc.GuiRectangle;import betterquesting.api2.client.gui.panels.content.PanelTextBox;
public final class ChapterPicker extends WorkbenchScreen {
 private final Consumer<UUID> choose;private int page;private String query="";private WorkbenchField search;
 public ChapterPicker(GuiScreen parent,Consumer<UUID> choose){super(parent);this.choose=choose;useMargins(false);}
 private void btn(int x,int y,int w,String s,Runnable r){addPanel(new PanelButton(new GuiRectangle(x,y,w,18),0,s).setClickAction(b->r.run()));}
 @Override public void initPanel() {
     super.initPanel();
     int w = getTransform().getWidth();
     addPanel(new PanelTextBox(new GuiRectangle(12, 8, w - 24, 16), "§b按章节分类 · 选择对应任务网格"));
     search = new WorkbenchField(new GuiRectangle(12, 30, w - 24, 22), query);
     addPanel(search.setWatermark("搜索章节"));
     refreshResults();
 }

 @Override public void func_73876_c() {
     super.func_73876_c();
     if (search == null || query.equals(search.getRawText())) return;
     query = search.getRawText();
     page = 0;
     refreshResults();
 }

 private void refreshResults() { replaceSearchResults(this::addResults); }

 private void addResults() {
     int w = getTransform().getWidth(), h = getTransform().getHeight();
     WorkbenchSearch searchQuery = new WorkbenchSearch(query);
     List<Map.Entry<UUID, String>> entries = new ArrayList<>();
     for (Map.Entry<UUID, IQuestLine> chapter : QuestLineDatabase.INSTANCE.entrySet()) {
         String title = QuestTranslation.translateQuestLineName(chapter.getKey(), chapter.getValue());
         if (searchQuery.matches(title, null)) {
             entries.add(new AbstractMap.SimpleImmutableEntry<>(chapter.getKey(), title));
         }
     }
     int rows = Math.max(1, (h-140)/24);
     page = Math.max(0, Math.min(page, Math.max(0, (entries.size()-1)/rows)));
     for (int row = 0; row < rows && page * rows + row < entries.size(); row++) {
         Map.Entry<UUID, String> entry = entries.get(page * rows + row);
         UUID id = entry.getKey();
         String text = entry.getValue() + " · " + QuestLineDatabase.INSTANCE.get(id).size() + " 个任务";
         btn(12, 60 + row * 24, w-24, text, () -> { choose.accept(id); displayParent(); });
     }
     btn(12, h - 62, 120, "新建章节", () -> net.minecraft.client.Minecraft.func_71410_x().func_147108_a(
         new ChapterCreateScreen(this, id -> { choose.accept(id); query = ""; page = 0; })));
     btn(12, h - 35, 78, "全部任务", () -> { choose.accept(null); displayParent(); });
     btn(94, h - 35, 78, "上一页", () -> { page--; refreshResults(); });
     btn(176, h - 35, 78, "下一页", () -> { page++; refreshResults(); });
     btn(258, h - 35, 78, "返回", this::displayParent);
 }
}
