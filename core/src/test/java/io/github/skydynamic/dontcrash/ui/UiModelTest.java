package io.github.skydynamic.dontcrash.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.skydynamic.dontcrash.analysis.CrashCategory;
import io.github.skydynamic.dontcrash.report.Report;

class UiModelTest {
    private static Report report(String id, String modId, CrashCategory category, String summary) {
        return new Report()
                .id(id)
                .phase("entrypoint:main")
                .category(category)
                .summary(summary)
                .primaryModId(modId)
                .addMod(new Report.ModRef(modId, modId.toUpperCase(), "1.0", "/mods/" + modId + ".jar",
                        Report.ROLE_PRIMARY));
    }

    private static UiModel model() {
        UiModel model = new UiModel();
        List<Report> reports = new ArrayList<>();
        reports.add(report("r1", "alpha", CrashCategory.INIT_FAULT, "alpha 初始化失败"));
        Report conflict = report("r2", "beta", CrashCategory.CONFLICT, "beta 与 gamma 冲突")
                .conflictGroupId("beta+gamma");
        conflict.addMod(new Report.ModRef("gamma", "GAMMA", "2.0", "/mods/gamma.jar", Report.ROLE_INVOLVED));
        reports.add(conflict);
        model.setReports(reports);
        model.setViewport(1000, 600);
        return model;
    }

    @Test
    void selectionMovesAndClamps() {
        UiModel model = model();
        assertEquals(0, model.selected());
        model.selectNext();
        assertEquals(1, model.selected());
        model.selectNext();
        assertEquals(1, model.selected());
        model.selectPrevious();
        assertEquals(0, model.selected());
    }

    @Test
    void layoutSplitsScreenIntoLists() {
        UiModel model = model();
        assertEquals(400, model.leftWidth());
        assertTrue(model.detailLeft() > model.listRight());
        assertEquals(600 - model.footerHeight() - 8, model.listBottom());
    }

    @Test
    void rowAtMapsMouseToReport() {
        UiModel model = model();
        int row = model.rowAt(model.listLeft() + 5, model.listTop() + 2);
        assertEquals(0, row);
        assertEquals(-1, model.rowAt(model.detailLeft() + 5, model.listTop() + 2));
        assertEquals(-1, model.rowAt(model.listLeft() + 5, 0));
    }

    @Test
    void conflictReportExposesTwoKeepButtons() {
        UiModel model = model();
        model.select(1);
        List<UiModel.Button> buttons = model.buttons();
        assertTrue(buttons.stream().anyMatch(b -> b.action() == UiModel.Action.KEEP_FIRST));
        assertTrue(buttons.stream().anyMatch(b -> b.action() == UiModel.Action.KEEP_SECOND));
    }

    @Test
    void singleModReportOffersDisable() {
        UiModel model = model();
        List<UiModel.Button> buttons = model.buttons();
        assertTrue(buttons.stream().anyMatch(b -> b.action() == UiModel.Action.DISABLE));
        assertTrue(buttons.stream().noneMatch(b -> b.action() == UiModel.Action.KEEP_FIRST));
    }

    @Test
    void buttonsAreHitTestable() {
        UiModel model = model();
        UiModel.Button first = model.laidOutButtons().get(0);
        assertEquals(UiModel.Action.COPY, model.actionAt(first.x() + 1, first.y() + 1));
        assertNull(model.actionAt(0, 0));
    }

    @Test
    void longButtonLabelsWrapInsideFooter() {
        UiModel model = model();
        model.select(1);
        model.setViewport(220, 600);
        List<UiModel.Button> buttons = model.laidOutButtons();
        assertTrue(buttons.stream().allMatch(b -> b.x() + b.width() <= 212));
        assertTrue(buttons.stream().anyMatch(b -> b.y() > 600 - model.footerHeight() + 5),
                "at least one button moved to a second row");
    }

    @Test
    void startupActionsGetTheirOwnRows() {
        UiModel model = model();
        model.setViewport(1000, 600);
        model.setStartupActions(List.of(
                new io.github.skydynamic.dontcrash.config.RuntimeState.Action("a", "a.jar.disable", "缺少前置", "disable")));
        assertTrue(model.startupHeight() > 0);
        assertTrue(model.listTop() > model.headerHeight() + 8);
        assertTrue(model.startupLines().get(0).contains("缺少前置"));
    }

    @Test
    void startupOnlyScreenExplainsWhyNoStackIsShown() {
        UiModel model = new UiModel();
        model.setReports(List.of());
        model.setStartupActions(List.of(
                new io.github.skydynamic.dontcrash.config.RuntimeState.Action("a", "a.jar.disable", "缺少前置", "disable")));
        RecordingRenderer renderer = new RecordingRenderer(1000, 600);
        UiPainter.draw(model, renderer);

        assertNotNull(renderer.textAt("DontCrash: 已处理 1 个启动前冲突"), renderer.texts.toString());
        assertTrue(renderer.texts.stream().anyMatch(t -> t.contains("原因见左侧")), renderer.texts.toString());
    }

    @Test
    void detailLinesContainModsAndStack() {
        UiModel model = model();
        List<String> lines = model.detailLines();
        assertTrue(lines.stream().anyMatch(l -> l.contains("alpha")), lines.toString());
        assertTrue(lines.stream().anyMatch(l -> l.contains("堆栈")));
    }

    @Test
    void detailScrollingIsClamped() {
        UiModel model = model();
        model.scrollDetail(5, 3);
        assertTrue(model.detailScroll() > 0, "scrolling down moves the view");
        int afterFirst = model.detailScroll();
        model.scrollDetail(10_000, 3);
        assertTrue(model.detailScroll() >= afterFirst, "scrolling further never goes backwards");
        model.scrollDetail(-1_000_000, 3);
        assertEquals(0, model.detailScroll());
    }

    @Test
    void painterDrawsBothPanes() {
        UiModel model = model();
        RecordingRenderer renderer = new RecordingRenderer(1000, 600);
        UiPainter.draw(model, renderer);

        assertNotNull(renderer.textAt("DontCrash: 2 个 mod 加载失败"), renderer.texts.toString());
        assertTrue(renderer.texts.stream().anyMatch(t -> t.contains("ALPHA")), renderer.texts.toString());
        assertTrue(renderer.fills.stream().anyMatch(f -> f[0] == 0 && f[2] == 1000));
    }

    static final class RecordingRenderer implements UiRenderer {
        final List<String> texts = new ArrayList<>();
        final List<int[]> fills = new ArrayList<>();
        private final int width;
        private final int height;

        RecordingRenderer(int width, int height) {
            this.width = width;
            this.height = height;
        }

        String textAt(String text) {
            return texts.contains(text) ? text : null;
        }

        @Override
        public int width() {
            return width;
        }

        @Override
        public int height() {
            return height;
        }

        @Override
        public int textWidth(String text) {
            return text.length() * 6;
        }

        @Override
        public int lineHeight() {
            return 9;
        }

        @Override
        public void fill(int x1, int y1, int x2, int y2, int argb) {
            fills.add(new int[] {x1, y1, x2, y2, argb});
        }

        @Override
        public void text(String text, int x, int y, int argb) {
            texts.add(text);
        }
    }
}
