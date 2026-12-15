package io.github.skydynamic.dontcrash.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

import io.github.skydynamic.dontcrash.config.RuntimeState;
import io.github.skydynamic.dontcrash.report.Report;
import io.github.skydynamic.dontcrash.report.ThrowableCapture;

public final class UiModel {
    public static final int COLOR_BG = 0xE0101010;
    public static final int COLOR_PANEL = 0xE0181818;
    public static final int COLOR_PANEL_ACTIVE = 0xE0263A52;
    public static final int COLOR_BORDER = 0xFF3A3A3A;
    public static final int COLOR_TITLE = 0xFFFFFFFF;
    public static final int COLOR_TEXT = 0xFFD0D0D0;
    public static final int COLOR_DIM = 0xFF8A8A8A;
    public static final int COLOR_CONFLICT = 0xFFFFB300;
    public static final int COLOR_CRASH = 0xFFFF5555;
    public static final int COLOR_BUTTON = 0xFF2B4C7E;
    public static final int COLOR_BUTTON_ACTIVE = 0xFF3C6BB0;

    private static final int PADDING = 8;
    private static final int ROW_HEIGHT = 22;
    private static final int BUTTON_HEIGHT = 20;

    private final List<Report> reports = new ArrayList<>();
    private final List<RuntimeState.Action> startupActions = new ArrayList<>();
    private int selected;
    private int listScroll;
    private int detailScroll;
    private int width;
    private int height;
    private ToIntFunction<String> measure = text -> text.length() * 6;

    public void setReports(List<Report> newReports) {
        reports.clear();
        reports.addAll(newReports);
        selected = 0;
        listScroll = 0;
        detailScroll = 0;
    }

    public void setStartupActions(List<RuntimeState.Action> actions) {
        startupActions.clear();
        startupActions.addAll(actions);
        listScroll = 0;
    }

    public List<Report> reports() {
        return reports;
    }

    public boolean isEmpty() {
        return reports.isEmpty();
    }

    public int selected() {
        return selected;
    }

    public Report selectedReport() {
        return reports.isEmpty() ? null : reports.get(Math.min(selected, reports.size() - 1));
    }

    public void selectNext() {
        if (!reports.isEmpty()) {
            selected = Math.min(selected + 1, reports.size() - 1);
            detailScroll = 0;
            ensureListVisible();
        }
    }

    public void selectPrevious() {
        if (!reports.isEmpty()) {
            selected = Math.max(selected - 1, 0);
            detailScroll = 0;
            ensureListVisible();
        }
    }

    public int listScroll() {
        return listScroll;
    }

    public int detailScroll() {
        return detailScroll;
    }

    public void scrollDetail(int lines, int visibleLines) {
        detailScroll = Math.max(0, Math.min(detailScroll + lines, Math.max(0, detailLineCount() - visibleLines)));
    }

    public void scrollList(int rows) {
        listScroll = Math.max(0, Math.min(listScroll + rows, Math.max(0, reports.size() - visibleRows(height))));
    }

    private void ensureListVisible() {
        int rows = Math.max(1, visibleRows(height));
        if (selected < listScroll) {
            listScroll = selected;
        } else if (selected >= listScroll + rows) {
            listScroll = selected - rows + 1;
        }
    }

    public void setViewport(int width, int height) {
        setViewport(width, height, text -> text.length() * 6);
    }

    public void setViewport(int width, int height, ToIntFunction<String> textMeasure) {
        this.width = width;
        this.height = height;
        this.measure = textMeasure;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int headerHeight() {
        return 28;
    }

    public int footerHeight() {
        if (width <= 0) {
            return 30;
        }
        List<List<Button>> rows = buttonRows(buttons());
        return 10 + rows.size() * BUTTON_HEIGHT + Math.max(0, rows.size() - 1) * 4;
    }

    public List<String> startupLines() {
        List<String> lines = new ArrayList<>();
        for (RuntimeState.Action action : startupActions) {
            lines.add("启动前禁用 " + action.modId() + ": " + action.reason());
        }
        if (lines.size() > 2) {
            int hidden = lines.size() - 2;
            lines = new ArrayList<>(lines.subList(0, 2));
            lines.add("另有 " + hidden + " 个启动前修改，详见日志");
        }
        return lines;
    }

    public int startupHeight() {
        return startupLines().size() * ROW_HEIGHT;
    }

    public int startupActionCount() {
        return startupActions.size();
    }

    public int leftWidth() {
        return Math.max(160, (int) (width * 0.40));
    }

    public int listTop() {
        return headerHeight() + PADDING + startupHeight();
    }

    public int listBottom() {
        return height - footerHeight() - PADDING;
    }

    public int listLeft() {
        return PADDING;
    }

    public int listRight() {
        return leftWidth();
    }

    public int detailLeft() {
        return leftWidth() + PADDING;
    }

    public int detailRight() {
        return width - PADDING;
    }

    public int rowHeight() {
        return ROW_HEIGHT;
    }

    public int visibleRows(int viewportHeight) {
        return Math.max(1, (listBottom() - listTop()) / ROW_HEIGHT);
    }

    public int rowAt(int mouseX, int mouseY) {
        if (mouseX < listLeft() || mouseX > listRight() || mouseY < listTop() || mouseY > listBottom()) {
            return -1;
        }
        int row = (mouseY - listTop()) / ROW_HEIGHT + listScroll;
        return row >= 0 && row < reports.size() ? row : -1;
    }

    public void select(int index) {
        if (index >= 0 && index < reports.size()) {
            selected = index;
            detailScroll = 0;
            ensureListVisible();
        }
    }

    public List<String> detailLines() {
        Report report = selectedReport();
        if (report == null) {
            return List.of();
        }

        List<String> lines = new ArrayList<>();
        lines.add(report.summary());
        lines.add("");
        lines.add("阶段: " + report.phase());
        lines.add("分类: " + report.category().id() + "  (" + report.category().label() + ")");
        if (!report.conflictGroupId().isEmpty()) {
            lines.add("冲突组: " + report.conflictGroupId());
        }
        if (!report.detail().isEmpty()) {
            lines.add("详情: " + report.detail());
        }
        lines.add("");
        if (report.mods().isEmpty()) {
            lines.add("涉及的 mod: 无法归因");
        } else {
            lines.add("涉及的 mod:");
            for (Report.ModRef ref : report.mods()) {
                lines.add("  - " + ref.name() + " (" + ref.id() + ") " + ref.version()
                        + (Report.ROLE_PRIMARY.equals(ref.role()) ? "  [主要]" : "  [相关]"));
            }
        }
        lines.add("");
        lines.add("堆栈");
        for (Report.ThrowableInfo info : report.chain()) {
            for (String line : ThrowableCapture.render(info, "").split("\n")) {
                lines.add(line);
            }
        }
        return lines;
    }

    public int detailLineCount() {
        return detailLines().size();
    }

    public List<Button> buttons() {
        List<Button> buttons = new ArrayList<>();
        Report report = selectedReport();

        buttons.add(new Button(Action.COPY, "复制报告"));
        buttons.add(new Button(Action.CONTINUE, "继续进入游戏"));

        if (report != null && report.isConflict() && report.mods().size() >= 2) {
            Report.ModRef first = report.mods().get(0);
            Report.ModRef second = report.mods().get(1);
            buttons.add(new Button(Action.KEEP_FIRST, "保留 " + first.id()));
            buttons.add(new Button(Action.KEEP_SECOND, "保留 " + second.id()));
        } else if (report != null && !report.mods().isEmpty()) {
            buttons.add(new Button(Action.DISABLE, "禁用 " + report.mods().get(0).id()));
        }

        buttons.add(new Button(Action.RESTORE, "恢复已禁用的 mod"));
        return buttons;
    }

    public List<Button> laidOutButtons() {
        List<Button> buttons = buttons();
        List<List<Button>> rows = buttonRows(buttons);
        int y = height - footerHeight() + 5;
        for (List<Button> row : rows) {
            int x = PADDING;
            for (Button button : row) {
                button.setBounds(x, y, button.width(), BUTTON_HEIGHT);
                x += button.width() + 6;
            }
            y += BUTTON_HEIGHT + 4;
        }
        return buttons;
    }

    private List<List<Button>> buttonRows(List<Button> buttons) {
        List<List<Button>> rows = new ArrayList<>();
        int maxRight = Math.max(PADDING + 1, width - PADDING);
        int x = PADDING;
        List<Button> row = new ArrayList<>();
        for (Button button : buttons) {
            int w = Math.min(maxRight - PADDING, measure.applyAsInt(button.label()) + 12);
            button.w = Math.max(1, w);
            if (!row.isEmpty() && x + button.w > maxRight) {
                rows.add(row);
                row = new ArrayList<>();
                x = PADDING;
            }
            row.add(button);
            x += button.w + 6;
        }
        if (!row.isEmpty()) {
            rows.add(row);
        }
        return rows;
    }

    public Action actionAt(int mouseX, int mouseY) {
        for (Button button : laidOutButtons()) {
            if (button.contains(mouseX, mouseY)) {
                return button.action();
            }
        }
        return null;
    }

    public enum Action {
        COPY, CONTINUE, DISABLE, KEEP_FIRST, KEEP_SECOND, RESTORE
    }

    public static final class Button {
        private final Action action;
        private final String label;
        private int x;
        private int y;
        private int w;
        private int h;

        Button(Action action, String label) {
            this.action = action;
            this.label = label;
        }

        public Action action() {
            return action;
        }

        public String label() {
            return label;
        }

        void setBounds(int x, int y, int w, int h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int width() {
            return w;
        }

        public int height() {
            return h;
        }

        public boolean contains(int px, int py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }
}
