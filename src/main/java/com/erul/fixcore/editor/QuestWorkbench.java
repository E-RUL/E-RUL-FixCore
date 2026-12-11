package com.erul.fixcore.editor;
import java.util.*;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.Display;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import betterquesting.api2.client.gui.controls.*;
import betterquesting.api2.client.gui.misc.GuiRectangle;
import betterquesting.api2.client.gui.panels.content.PanelTextBox;
import betterquesting.api.properties.NativeProps;
import betterquesting.api.questing.*;
import betterquesting.api.utils.BigItemStack;
import betterquesting.api2.utils.QuestTranslation;
import betterquesting.questing.*;
import betterquesting.network.handlers.NetQuestEdit;
import betterquesting.api2.client.gui.themes.presets.PresetTexture;
import bq_standard.rewards.RewardItem;
import bq_standard.tasks.*;


/** A definition-only editor with explicit save, localized actions and a persistent search sidebar. */
public final class QuestWorkbench extends WorkbenchScreen {
 public void openQuest(UUID id){IQuest q=QuestDatabase.INSTANCE.get(id);if(q!=null)draft=new EditorDraft(id,q);}
 private EditorDraft draft; private String status=""; private int tab,entryPage; private NBTTagCompound pendingSave; private long saveAt;
 private boolean translationPreview=true; private String loadedName,loadedDesc;
 private PanelTextField<String> name,desc; private final List<PanelTextField<?>> inputs=new ArrayList<>();private PanelTextField<?> active;
 private static final long BACKSPACE_DELAY_NANOS = 400_000_000L;
 private static final long BACKSPACE_INTERVAL_NANOS = 50_000_000L;
 private PanelTextField<?> backspaceField;
 private long nextBackspace;
 public QuestWorkbench(GuiScreen parent){super(parent);useMargins(false);}
 private void label(int x,int y,int w,String s){addPanel(new PanelTextBox(new GuiRectangle(x,y,w,14),s));}
 private void button(int x,int y,int w,String text,Runnable action){addPanel(new PanelButton(new GuiRectangle(x,y,w,18),0,text).setClickAction(b->guard(action)));}
 private void guard(Runnable r){try{stash();if(pendingSave!=null)throw new IllegalStateException("等待服务端保存确认中，请稍候");r.run();}catch(Exception e){status="错误："+e.getMessage();rebuild();}}
 private PanelTextField<String> field(int x,int y,int w,int h,String text){PanelTextField<String> f=new WorkbenchField(new GuiRectangle(x,y,w,h),text).setMaxLength(131072).enableClearingOnRightClick(false);if(h>24)f.enableWrapping(true);inputs.add(f);addPanel(f);return f;}
 private void stash(){if(pendingSave==null&&draft!=null&&name!=null){if(!Objects.equals(loadedName,name.getRawText()))QuestTextOverrides.set(draft.quest,true,name.getRawText());if(!Objects.equals(loadedDesc,desc.getRawText()))QuestTextOverrides.set(draft.quest,false,desc.getRawText());}}
 private void rebuild(){stash();initPanel();}

 @Override public void initPanel() {
     super.initPanel();
     inputs.clear();
     active = null;
     backspaceField = null;
     name = null;
     desc = null;
     int w = getTransform().getWidth(), h = getTransform().getHeight();
     background(3, 3, w - 6, h - 6, PresetTexture.PANEL_MAIN);
     label(76, 10, w - 82, draft == null ? "任务编辑" : QuestTranslation.translateQuestName(draft.id, draft.quest));
     button(8, 7, 62, "返回网格", this::closeDraft);
     if (draft == null) return;

     String[] tabs = {"基本信息", "奖励", "完成条件", "前置"};
     int step = (w - 16) / tabs.length;
     for (int i = 0; i < tabs.length; i++) {
         int selected = i;
         button(8 + i * step, 30, step - 2, (i == tab ? "§a" : "") + tabs[i], () -> switchTab(selected));
     }
     if (tab == 0) basic(8, 54, w - 16, h);
     else if (tab == 1) rewards(8, 54, w - 16, h);
     else if (tab == 2) tasks(8, 54, w - 16, h);
     else relations(8, 54, w - 16, h);

     button(8, h - 26, 66, "保存草稿", this::save);
     button(78, h - 26, 66, "放弃重载", this::reloadDraft);
     label(150, h - 24, Math.max(1, w - 158), status);
 }

 private void reloadDraft() {
     IQuest live = QuestDatabase.INSTANCE.get(draft.id);
     draft = live == null ? null : new EditorDraft(draft.id, live);
     name = null;
     desc = null;
     status = "";
     rebuild();
 }

 private void closeDraft() {
     stash();
     if (pendingSave != null || draft != null && draft.dirty()) {
         status = pendingSave != null ? "等待服务端确认保存" : "先保存或放弃草稿";
         rebuild();
     } else displayParent();
 }
 private void switchTab(int t){tab=t;entryPage=0;rebuild();}
 private void entryPages(int y, int count, int perPage) {
     button(8, y, 52, "上一页", () -> { entryPage = Math.max(0, entryPage - 1); rebuild(); });
     button(64, y, 52, "下一页", () -> { entryPage = Math.min((count - 1) / perPage, entryPage + 1); rebuild(); });
     label(122, y + 2, getTransform().getWidth() - 129, "第 " + (entryPage + 1) + " 页");
 }
 private String displayText(boolean title){String raw=draft.quest.getProperty(title?NativeProps.NAME:NativeProps.DESC);IQuest live=QuestDatabase.INSTANCE.get(draft.id);if(translationPreview&&live!=null&&Objects.equals(raw,live.getProperty(title?NativeProps.NAME:NativeProps.DESC)))return title?QuestTranslation.translateQuestName(draft.id,draft.quest):QuestTranslation.translateQuestDescription(draft.id,draft.quest);return raw;}
 private void basic(int x, int y, int w, int h) {
     loadedName = displayText(true);
     loadedDesc = displayText(false);
     label(x, y + 3, 52, "图标");
     BigItemStack icon = draft.quest.getProperty(NativeProps.ICON);
     GuiRectangle iconSlot = new GuiRectangle(x + 29, y, 21, 21);
     addPanel(new QuestDropSlot(iconSlot, icon == null ? null : icon.getBaseStack(), "拖入任务图标"));
     dropTarget(iconSlot, stack -> {
         if (pendingSave != null) return;
         BigItemStack changed = new BigItemStack(stack);
         changed.stackSize = 1;
         draft.quest.setProperty(NativeProps.ICON, changed);
         rebuild();
     });
     int controlWidth = (w - 56) / 3;
     button(x + 56, y + 1, controlWidth - 2, "复制ID", () -> GuiScreen.func_146275_d(QuestIds.encoded(draft.id)));
     button(x + 56 + controlWidth, y + 1, controlWidth - 2, translationPreview ? "原文" : "译文", () -> {
         translationPreview = !translationPreview;
         rebuild();
     });
     button(x + 56 + controlWidth * 2, y + 1, controlWidth - 2, "采用原文", () -> {
         QuestTextOverrides.set(draft.quest, true, draft.quest.getProperty(NativeProps.NAME));
         QuestTextOverrides.set(draft.quest, false, draft.quest.getProperty(NativeProps.DESC));
         name = null;
         desc = null;
         translationPreview = false;
         rebuild();
     });
     name = field(x, y + 25, w, 20, loadedName).setWatermark("任务名称");
     int bottom = h - 51;
     desc = field(x, y + 49, w, Math.max(26, bottom - y - 53), loadedDesc).setWatermark("任务简介");
     name.setActive(pendingSave == null);
     desc.setActive(pendingSave == null);
     int half = (w - 4) / 2;
     button(x, bottom, half, "全局任务：" + draft.quest.getProperty(NativeProps.GLOBAL), () -> {
         draft.quest.setProperty(NativeProps.GLOBAL, !draft.quest.getProperty(NativeProps.GLOBAL));
         rebuild();
     });
     button(x + half + 4, bottom, half, "自动领奖：" + draft.quest.getProperty(NativeProps.AUTO_CLAIM), () -> {
         draft.quest.setProperty(NativeProps.AUTO_CLAIM, !draft.quest.getProperty(NativeProps.AUTO_CLAIM));
         rebuild();
     });
 }
 private void save(){if(draft==null)return;pendingSave=draft.quest.writeToNBT(new NBTTagCompound());try{draft.submit();}catch(RuntimeException e){pendingSave=null;throw e;}saveAt=System.currentTimeMillis();status="保存中，等待服务端确认…";rebuild();}
 @Override public void func_73876_c() {
     super.func_73876_c();
     repeatBackspace();
     if (pendingSave == null || draft == null) return;

     IQuest live = QuestDatabase.INSTANCE.get(draft.id);
     if (live != null && pendingSave.equals(live.writeToNBT(new NBTTagCompound()))) {
         draft = new EditorDraft(draft.id, pendingSave);
         pendingSave = null;
         name = null;
         desc = null;
         status = "§a服务端已确认保存";
         rebuild();
     } else if (System.currentTimeMillis() - saveAt > 15000) {
         pendingSave = null;
         status = "未收到保存确认：请检查OP权限/网络，草稿仍保留";
         rebuild();
     }
 }

 private void repeatBackspace() {
     if (backspaceField == null) return;
     if (backspaceField != active || !backspaceField.isActive() || !backspaceField.isFocused()
             || !Display.isActive() || !Keyboard.isKeyDown(Keyboard.KEY_BACK)) {
         backspaceField = null;
         return;
     }
     long now = System.nanoTime();
     if (now - nextBackspace >= 0) {
         nextBackspace = now + BACKSPACE_INTERVAL_NANOS;
         backspaceField.onKeyTyped('\b', Keyboard.KEY_BACK);
     }
 }
 private void rewards(int x, int y, int w, int h) {
     button(x, y, 88, "新增物品奖励", () -> {
         RewardItem reward = new RewardItem();
         draft.quest.getRewards().add(draft.quest.getRewards().nextID(), reward);
         editItems(reward.items);
     });
     dropTarget(new GuiRectangle(x, y, 88, 18), stack -> {
         if (pendingSave != null) return;
         RewardItem reward = new RewardItem();
         reward.items.add(new BigItemStack(stack));
         draft.quest.getRewards().add(draft.quest.getRewards().nextID(), reward);
         entryPage = Integer.MAX_VALUE;
         rebuild();
     });
     button(x + 94, y, 58, "更多类型", () -> show(new TypePicker(presentedScreen(), false,
         value -> draft.quest.getRewards().add(draft.quest.getRewards().nextID(),
             (betterquesting.api.questing.rewards.IReward) value))));
     int perPage = entryRows(y, h);
     int row = 0;
     for (betterquesting.api2.storage.DBEntry<betterquesting.api.questing.rewards.IReward> entry
         : draft.quest.getRewards().getEntries()) {
         if (row < entryPage * perPage) { row++; continue; }
         if (row >= (entryPage + 1) * perPage) break;
         int line = y + 24 + (row++ % perPage) * 22;
         betterquesting.api.questing.rewards.IReward reward = entry.getValue();
         if (reward instanceof RewardItem) {
             List<BigItemStack> items = ((RewardItem) reward).items;
             itemRow(x, line, w, "物品奖励", items, () -> editItems(items));
         } else {
             label(x, line + 3, w - 75, local(reward.getUnlocalisedName()));
             button(x + w - 70, line, 32, "编辑", () -> show(new DefinitionEditor(presentedScreen(), reward)));
         }
         button(x + w - 34, line, 34, "删除", () -> {
             draft.quest.getRewards().removeID(entry.getID());
             rebuild();
         });
     }
 }

 private void tasks(int x, int y, int w, int h) {
     int step = w / 4;
     button(x, y, step - 3, "勾选", () -> addTask(new TaskCheckbox()));
     button(x + step, y, step - 3, "物品提交", () -> {
         TaskRetrieval task = new TaskRetrieval();
         draft.quest.getTasks().add(draft.quest.getTasks().nextID(), task);
         editItems(task.requiredItems);
     });
     dropTarget(new GuiRectangle(x + step, y, step - 3, 18), stack -> {
         if (pendingSave != null) return;
         TaskRetrieval task = new TaskRetrieval();
         task.requiredItems.add(new BigItemStack(stack));
         addTask(task);
     });
     button(x + 2 * step, y, step - 3, "流体提交", () -> addTask(new TaskFluid()));
     button(x + 3 * step, y, step - 3, "更多条件", () -> show(new TypePicker(presentedScreen(), true,
         value -> {
             draft.quest.getTasks().add(draft.quest.getTasks().nextID(),
                 (betterquesting.api.questing.tasks.ITask) value);
             entryPage = Integer.MAX_VALUE;
         })));
     int perPage = entryRows(y, h);
     int row = 0;
     for (betterquesting.api2.storage.DBEntry<betterquesting.api.questing.tasks.ITask> entry
         : draft.quest.getTasks().getEntries()) {
         if (row < entryPage * perPage) { row++; continue; }
         if (row >= (entryPage + 1) * perPage) break;
         int line = y + 24 + (row++ % perPage) * 22;
         betterquesting.api.questing.tasks.ITask task = entry.getValue();
         if (TaskConversion.supported(task)) {
             TaskRetrieval items = (TaskRetrieval) task;
             itemRow(x, line, w - 78, local(task.getUnlocalisedName()), items.requiredItems,
                 () -> editItems(items.requiredItems));
             button(x + w - 112, line, 42, task instanceof TaskOptionalRetrieval ? "转检测" : "转可选", () -> {
                 betterquesting.api.questing.tasks.ITask converted = TaskConversion.toggleOptional(task);
                 draft.quest.getTasks().removeID(entry.getID());
                 draft.quest.getTasks().add(entry.getID(), converted);
                 status = "保存转换可能重置该条件进度";
                 rebuild();
             });
         } else {
             label(x, line + 3, w - 72, local(task.getUnlocalisedName()));
         }
         button(x + w - 70, line, 32, "设置", () -> show(new DefinitionEditor(presentedScreen(), task)));
         button(x + w - 34, line, 34, "删除", () -> {
             draft.quest.getTasks().removeID(entry.getID());
             rebuild();
         });
     }
 }

 private int entryRows(int y, int h) {
     int count = tab == 1 ? draft.quest.getRewards().size() : draft.quest.getTasks().size();
     int rows = Math.max(1, (h - y - 78) / 22);
     entryPage = Math.min(entryPage, Math.max(0, (count - 1) / rows));
     if (count > rows) entryPages(h - 48, count, rows);
     return rows;
 }

 private void itemRow(int x, int y, int w, String title, List<BigItemStack> items, Runnable edit) {
     String amount = items.isEmpty() ? "拖入物品" : items.size() + " 种";
     button(x, y, Math.max(30, w - 36), title + " · " + amount, edit);
     dropTarget(new GuiRectangle(x, y, Math.max(30, w - 36), 18), stack -> {
         if (pendingSave == null) {
             items.add(new BigItemStack(stack));
             rebuild();
         }
     });
 }

 private void addTask(betterquesting.api.questing.tasks.ITask task) {
     draft.quest.getTasks().add(draft.quest.getTasks().nextID(), task);
     entryPage = Integer.MAX_VALUE;
     rebuild();
 }

 private void editItems(List<BigItemStack> items) {
     show(new ItemListEditor(presentedScreen(), items).withNei());
 }

 private static void show(GuiScreen screen) { Minecraft.func_71410_x().func_147108_a(screen); }
 private static String local(String key){return net.minecraft.util.StatCollector.func_74838_a(key);}
 public UUID currentQuestId(){return draft==null?null:draft.id;}
 public IQuest currentDraft(){return draft==null?null:draft.quest;}
 public void addPrerequisite(UUID req){if(draft==null)return;if(EditorDraft.wouldCycle(draft.id,req))throw new IllegalArgumentException("连线会形成循环");draft.quest.getRequirements().add(req);}
 private void relations(int x, int y, int w, int h) {
     label(x, y, w, "输入前置任务的 BQ ID、UUID 或旧数字 ID");
     PanelTextField<String> id = field(x, y + 18, w - 64, 20, "");
     button(x + w - 60, y + 18, 60, "添加前置", () -> {
         UUID requirement = QuestIds.parse(id.getRawText());
         if (!QuestDatabase.INSTANCE.containsKey(requirement)) throw new IllegalArgumentException("找不到前置任务");
         addPrerequisite(requirement);
         rebuild();
     });
     int yy = y + 43;
     for (UUID requirement : new ArrayList<>(draft.quest.getRequirements())) {
         if (yy + 18 > h - 31) break;
         IQuest quest = QuestDatabase.INSTANCE.get(requirement);
         label(x, yy + 2, w - 44, quest == null ? requirement.toString() : QuestTranslation.translateQuestName(requirement, quest));
         button(x + w - 38, yy, 38, "移除", () -> {
             draft.quest.getRequirements().remove(requirement);
             rebuild();
         });
         yy += 20;
     }
 }
 @Override public boolean onMouseClick(int x,int y,int b){backspaceField=null;for(PanelTextField<?> f:inputs)if(f instanceof WorkbenchField&&!f.getTransform().contains(x,y))((WorkbenchField)f).clearFocus();boolean used=super.onMouseClick(x,y,b);active=null;for(PanelTextField<?> f:inputs)if(f.getTransform().contains(x,y)){active=f;break;}return used;}
 @Override public boolean onKeyTyped(char c, int key) {
     if (active == null || key == Keyboard.KEY_ESCAPE) return super.onKeyTyped(c, key);
     if (key == Keyboard.KEY_BACK && (active == name || active == desc)) {
         // The screen owns held-key repeats for these fields. A fresh press still deletes immediately.
         if (!Keyboard.isRepeatEvent() && active.isActive() && active.onKeyTyped(c, key)) {
             backspaceField = active;
             nextBackspace = System.nanoTime() + BACKSPACE_DELAY_NANOS;
         }
     } else {
         active.onKeyTyped(c, key);
     }
     return true;
 }

 @Override public void func_146281_b() {
     backspaceField = null;
     super.func_146281_b();
 }
 @Override public void func_73869_a(char c,int key){if(key==1){closeDraft();return;}super.func_73869_a(c,key);}
}
