package com.erul.fixcore.editor;

import betterquesting.api.properties.NativeProps;
import betterquesting.api.questing.IQuest;
import betterquesting.api2.client.gui.controls.PanelButton;
import betterquesting.api2.client.gui.misc.GuiRectangle;
import betterquesting.api2.client.gui.panels.content.PanelTextBox;
import betterquesting.api2.client.gui.themes.presets.PresetTexture;
import betterquesting.api2.utils.QuestTranslation;
import betterquesting.questing.QuestDatabase;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiScreen;

final class QuestFindScreen extends WorkbenchScreen {
    private final Consumer<UUID> selected;
    private WorkbenchField search;
    private String query = "";
    private int page;

    QuestFindScreen(GuiScreen parent, Consumer<UUID> selected) {
        super(parent);
        this.selected = selected;
        useMargins(false);
    }

    @Override public void initPanel() {
        super.initPanel();
        int w = getTransform().getWidth(), h = getTransform().getHeight();
        background(4, 4, w - 8, h - 8, PresetTexture.PANEL_MAIN);
        search = new WorkbenchField(new GuiRectangle(10, 10, w - 20, 20), query);
        addPanel(search.setWatermark("任务名称、拼音或任务 ID"));
        refresh();
    }

    @Override public void func_73876_c() {
        if (search != null && !query.equals(search.getRawText())) {
            query = search.getRawText();
            page = 0;
            refresh();
        }
    }

    private void refresh() { replaceSearchResults(this::addResults); }

    private void addResults() {
        int w = getTransform().getWidth(), h = getTransform().getHeight();
        List<Map.Entry<UUID, String>> results = new ArrayList<>();
        WorkbenchSearch filter = new WorkbenchSearch(query);
        if (!filter.isEmpty()) {
            UUID id = QuestIds.tryParse(query);
            for (Map.Entry<UUID, IQuest> entry : QuestDatabase.INSTANCE.entrySet()) {
                String name = QuestTranslation.translateQuestName(entry.getKey(), entry.getValue());
                if (entry.getKey().equals(id) || filter.matches(name + " " + entry.getValue().getProperty(NativeProps.NAME), null)) {
                    results.add(new AbstractMap.SimpleImmutableEntry<>(entry.getKey(), name));
                }
            }
            results.sort(Map.Entry.comparingByValue());
        }
        int rows = Math.max(1, (h - 69) / 21);
        int last = Math.max(0, (results.size() - 1) / rows);
        page = Math.max(0, Math.min(page, last));
        for (int i = page * rows; i < Math.min(results.size(), (page + 1) * rows); i++) {
            Map.Entry<UUID, String> result = results.get(i);
            String name = field_146289_q.func_78269_a(result.getValue(), w - 27);
            addPanel(new PanelButton(new GuiRectangle(10, 36 + i % rows * 21, w - 20, 18), 0, name)
                .setClickAction(button -> selected.accept(result.getKey())));
        }
        if (!filter.isEmpty() && results.isEmpty()) {
            addPanel(new PanelTextBox(new GuiRectangle(10, 39, w - 20, 16), "没有匹配任务"));
        }
        addPanel(new PanelButton(new GuiRectangle(10, h - 27, 55, 18), 0, "返回").setClickAction(button -> displayParent()));
        if (last == 0) return;
        addPanel(new PanelButton(new GuiRectangle(70, h - 27, 55, 18), 0, "上一页")
            .setClickAction(button -> { page--; refresh(); }));
        addPanel(new PanelButton(new GuiRectangle(130, h - 27, 55, 18), 0, "下一页")
            .setClickAction(button -> { page++; refresh(); }));
    }
}
