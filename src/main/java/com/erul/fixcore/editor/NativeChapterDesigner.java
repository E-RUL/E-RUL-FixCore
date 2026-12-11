package com.erul.fixcore.editor;

import betterquesting.api.client.gui.misc.INeedsRefresh;
import betterquesting.api.client.toolbox.IToolboxTool;
import betterquesting.api.questing.IQuestLine;
import betterquesting.api2.client.gui.controls.PanelButton;
import betterquesting.api2.client.gui.controls.PanelButtonQuest;
import betterquesting.api2.client.gui.controls.PanelTextField;
import betterquesting.api2.client.gui.misc.GuiRectangle;
import betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import betterquesting.api2.client.gui.panels.content.PanelTextBox;
import betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import betterquesting.api2.client.gui.popups.PopChoiceExt;
import betterquesting.api2.client.gui.themes.presets.PresetIcon;
import betterquesting.api2.client.gui.themes.presets.PresetTexture;
import betterquesting.api2.utils.QuestTranslation;
import betterquesting.client.gui2.editors.designer.PanelToolController;
import betterquesting.client.toolbox.ToolboxTabMain;
import betterquesting.client.toolbox.tools.ToolboxToolLink;
import betterquesting.client.toolbox.tools.ToolboxToolNew;
import betterquesting.client.toolbox.tools.ToolboxToolOpen;
import betterquesting.client.toolbox.tools.ToolboxToolScale;
import betterquesting.network.handlers.NetChapterEdit;
import betterquesting.network.handlers.NetQuestEdit;
import betterquesting.questing.QuestDatabase;
import betterquesting.questing.QuestLine;
import betterquesting.questing.QuestLineDatabase;
import betterquesting.questing.QuestLineEntry;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.nbt.NBTTagCompound;

/** Chapter order, node placement, and layout editing use the BQ databases and canvas. */
public final class NativeChapterDesigner extends WorkbenchScreen implements INeedsRefresh {
    private UUID chapterId;
    private CanvasQuestLine canvas;
    private CanvasScrolling chapters;
    private PanelVScrollBar scrollbar;
    private PanelTextField<String> search;
    private PanelToolController controller;
    private PanelTextBox title;
    private final Map<UUID, View> views = new HashMap<>();
    private String query = "";
    private int chapterScroll;
    private int sidebar;

    public NativeChapterDesigner(GuiScreen parent, UUID chapter) {
        super(parent);
        chapterId = chapter;
        useMargins(false);
    }

    @Override public void initPanel() {
        super.initPanel();
        int width = getTransform().getWidth(), height = getTransform().getHeight();
        sidebar = Math.max(86, Math.min(174, width / 4));
        int x = sidebar + 6;
        int available = width - x - 5;
        int columns = Math.max(2, available / 47);
        String[] labels = {"打开", "移动", "连线", "大小", "新建", "吸附", "适应", "删除"};
        int rows = (labels.length + columns - 1) / columns;
        int top = 28 + 20 * rows;
        background(3, 3, sidebar - 2, height - 6, PresetTexture.PANEL_MAIN);
        background(x, 3, available, height - 6, PresetTexture.PANEL_MAIN);

        search = new WorkbenchField(new GuiRectangle(8, 8, sidebar - 13, 18), query).setWatermark("搜索章节");
        addPanel(search);
        int listHeight = Math.max(18, height - 82);
        chapters = new CanvasScrolling(new GuiRectangle(7, 29, sidebar - 17, listHeight));
        scrollbar = new PanelVScrollBar(new GuiRectangle(sidebar - 10, 29, 7, listHeight));
        chapters.setScrollDriverY(scrollbar);
        addPanel(chapters);
        addPanel(scrollbar);
        button(7, height - 50, sidebar - 11, "新建章节", () -> open(new ChapterCreateScreen(presentedScreen(), id -> chapterId = id)));
        int half = (sidebar - 13) / 2;
        button(7, height - 28, half, "搜任务", this::findTask);
        button(9 + half, height - 28, half, "返回", this::displayParent);

        title = new PanelTextBox(new GuiRectangle(x + 5, 9, available - 10, 15), "");
        addPanel(title);
        GuiRectangle grid = new GuiRectangle(x + 4, top, available - 8, Math.max(16, height - top - 8));
        background(grid.x, grid.y, grid.w, grid.h, PresetTexture.PANEL_INNER);
        canvas = new CanvasQuestLine(grid, -777);
        canvas.enableBlocking(false);
        addPanel(canvas);
        controller = new PanelToolController(new GuiRectangle(grid), canvas);
        addPanel(controller);
        canvas.setScrollDriverX(controller.getScrollX());
        canvas.setScrollDriverY(controller.getScrollY());
        PanelToolController.selected.clear();
        PanelToolController.highlights.clear();
        Runnable[] actions = {() -> selectTool(new PickTaskTool(this::openTask)),
            () -> selectTool(new DragQuestTool()), () -> selectTool(new ToolboxToolLink()),
            () -> selectTool(new ToolboxToolScale()), () -> selectTool(new NewTaskTool()),
            () -> ToolboxTabMain.INSTANCE.toggleSnap(), () -> canvas.fitToWindow(),
            () -> {
                selectTool(new PickTaskTool(this::chooseDeletion));
                title.setText("点选要移出或删除的任务");
            }};
        int step = (available - 8) / columns;
        for (int i = 0; i < labels.length; i++) {
            Runnable action = actions[i];
            button(x + 4 + i % columns * step, 26 + i / columns * 20, step - 2, labels[i], () -> {
                if (canvas.getQuestLine() != null) action.run();
            });
        }
        List<Map.Entry<UUID, IQuestLine>> ordered = QuestLineDatabase.INSTANCE.getOrderedEntries();
        if (chapterId == null || QuestLineDatabase.INSTANCE.get(chapterId) == null) {
            chapterId = ordered.isEmpty() ? null : ordered.get(0).getKey();
        }
        showChapter();
        renderChapters(chapterScroll);
    }

    @Override public void func_73876_c() {
        super.func_73876_c();
        if (search != null && !query.equals(search.getRawText())) {
            query = search.getRawText();
            renderChapters(0);
        }
    }

    private void renderChapters(int scroll) {
        chapters.resetCanvas();
        WorkbenchSearch filter = new WorkbenchSearch(query);
        int row = 0;
        for (Map.Entry<UUID, IQuestLine> entry : QuestLineDatabase.INSTANCE.getOrderedEntries()) {
            UUID id = entry.getKey();
            String name = QuestTranslation.translateQuestLineName(id, entry.getValue());
            if (!filter.matches(name, null)) continue;
            int width = chapters.getTransform().getWidth() - 2;
            PanelButton chapter = new PanelButton(new GuiRectangle(0, row++ * 21, width, 20), 0,
                (id.equals(chapterId) ? "§a" : "") + field_146289_q.func_78269_a(name, width - 8));
            chapter.setTextAlignment(0).setTooltip(Collections.singletonList(name));
            chapter.setClickAction(button -> {
                rememberView();
                chapterId = id;
                showChapter();
                renderChapters(chapters.getScrollY());
            });
            chapters.addPanel(chapter);
        }
        chapters.refreshScrollBounds();
        scrollbar.setActive(row * 21 > chapters.getTransform().getHeight());
        chapters.setScrollY(scroll);
    }

    private void showChapter() {
        IQuestLine line = chapterId == null ? null : QuestLineDatabase.INSTANCE.get(chapterId);
        PanelToolController.selected.clear();
        PanelToolController.highlights.clear();
        updateCanvas(line, views.get(chapterId));
        selectTool(new PickTaskTool(this::openTask));
    }

    private void selectTool(IToolboxTool tool) {
        controller.setActiveTool(tool);
        IQuestLine line = canvas.getQuestLine();
        title.setText(line == null ? "选择或新建章节" : QuestTranslation.translateQuestLineName(chapterId, line));
    }

    private void updateCanvas(IQuestLine line, View view) {
        // BQ fits the canvas on every setQuestLine, including server updates.
        canvas.setQuestLine(line);
        if (view != null) {
            canvas.setZoom(view.zoom);
            canvas.setScrollX(view.x);
            canvas.setScrollY(view.y);
        }
        controller.refreshCanvas();
    }

    private void rememberView() {
        if (chapterId != null && canvas != null && canvas.getQuestLine() != null) {
            views.put(chapterId, new View(canvas));
        }
    }

    @Override public void refreshGui() {
        if (canvas == null) return;
        if (chapterId != null && QuestLineDatabase.INSTANCE.get(chapterId) == null) {
            chapterId = null;
            initPanel();
            return;
        }
        if (chapterId != null) {
            rememberView();
            updateCanvas(QuestLineDatabase.INSTANCE.get(chapterId), views.get(chapterId));
        }
        renderChapters(chapters.getScrollY());
    }

    @Override public void func_146281_b() {
        rememberView();
        if (chapters != null) chapterScroll = chapters.getScrollY();
        if (controller != null && controller.getActiveTool() != null) controller.getActiveTool().disableTool();
        PanelToolController.selected.clear();
        PanelToolController.highlights.clear();
        super.func_146281_b();
    }

    private void findTask() {
        open(new QuestFindScreen(presentedScreen(), quest -> {
            IQuestLine current = chapterId == null ? null : QuestLineDatabase.INSTANCE.get(chapterId);
            if (current == null || !current.containsKey(quest)) {
                for (Map.Entry<UUID, IQuestLine> entry : QuestLineDatabase.INSTANCE.getOrderedEntries()) {
                    if (entry.getValue().containsKey(quest)) {
                        chapterId = entry.getKey();
                        break;
                    }
                }
            }
            openTask(quest);
        }));
    }

    private void openTask(UUID quest) {
        QuestWorkbench editor = new QuestWorkbench(presentedScreen());
        editor.openQuest(quest);
        if (editor.currentQuestId() != null) open(editor.withNei());
    }

    private void chooseDeletion(UUID quest) {
        UUID chapter = chapterId;
        String name = QuestTranslation.translateQuestName(quest, QuestDatabase.INSTANCE.get(quest));
        openPopup(new PopChoiceExt(name + "\n\n请选择操作范围。", PresetIcon.ICON_NOTICE.getTexture())
            .addOption("移出章节", button -> {
                IQuestLine live = QuestLineDatabase.INSTANCE.get(chapter);
                if (live != null && live.containsKey(quest)) {
                    QuestLine edited = new QuestLine();
                    edited.readFromNBT(live.writeToNBT(new NBTTagCompound(), false), false);
                    edited.remove(quest);
                    NetChapterEdit.requestEdit(chapter, edited);
                }
                closePopup();
                selectTool(new PickTaskTool(this::openTask));
            }, false, "仅移出当前章节，保留任务定义和其他章节中的节点")
            .addOption("永久删除", button -> confirmDeletion(quest, name), false, "从任务库及所有章节删除")
            .addOption("取消", button -> closePopup(), false));
    }

    private void confirmDeletion(UUID quest, String name) {
        openPopup(new PopChoiceExt(name + "\n\n确认从任务库和所有章节永久删除？",
            PresetIcon.ICON_NOTICE.getTexture())
            .addOption("确认删除", button -> {
                NetQuestEdit.requestDelete(Collections.singleton(quest));
                closePopup();
                selectTool(new PickTaskTool(this::openTask));
            }, false)
            .addOption("取消", button -> closePopup(), false));
    }

    private void button(int x, int y, int width, String text, Runnable action) {
        addPanel(new PanelButton(new GuiRectangle(x, y, width, 18), 0, text).setClickAction(button -> action.run()));
    }

    private void open(GuiScreen screen) { Minecraft.func_71410_x().func_147108_a(screen); }

    private final class PickTaskTool extends ToolboxToolOpen {
        private final Consumer<UUID> select;

        PickTaskTool(Consumer<UUID> select) { this.select = select; }

        @Override public boolean onMouseClick(int x, int y, int click) {
            if (click != 0 || !canvas.getTransform().contains(x, y)) return false;
            PanelButtonQuest node = canvas.getButtonAt(x, y);
            if (node == null) return false;
            select.accept(node.getStoredValue().getKey());
            return true;
        }
    }

    private final class NewTaskTool extends ToolboxToolNew {
        @Override public boolean onMouseClick(int x, int y, int click) {
            if (click != 0 || !canvas.getTransform().contains(x, y)) return false;
            IQuestLine line = canvas.getQuestLine();
            if (line == null) return false;

            // Match BQ's placement preview, using the actual click instead of the last rendered mouse position.
            int localX = (int) ((x - canvas.getTransform().getX()) / canvas.getZoom()) + canvas.getScrollX();
            int localY = (int) ((y - canvas.getTransform().getY()) / canvas.getZoom()) + canvas.getScrollY();
            int snap = ToolboxTabMain.INSTANCE.getSnapValue();
            UUID quest = QuestDatabase.INSTANCE.generateKey();
            line.put(quest, new QuestLineEntry(localX - Math.floorMod(localX, snap),
                localY - Math.floorMod(localY, snap), 24, 24));
            NetQuestEdit.requestCreate(quest);
            NetChapterEdit.requestEdit(chapterId, line);
            return true;
        }
    }

    private static final class View {
        final int x, y;
        final float zoom;
        View(CanvasQuestLine canvas) { x = canvas.getScrollX(); y = canvas.getScrollY(); zoom = canvas.getZoom(); }
    }
}
