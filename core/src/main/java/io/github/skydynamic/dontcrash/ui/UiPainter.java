package io.github.skydynamic.dontcrash.ui;

import java.util.List;

import io.github.skydynamic.dontcrash.analysis.CrashCategory;
import io.github.skydynamic.dontcrash.report.Report;

public final class UiPainter {
    private UiPainter() {
    }

    public static void draw(UiModel model, UiRenderer renderer) {
        model.setViewport(renderer.width(), renderer.height(), renderer::textWidth);

        renderer.fill(0, 0, renderer.width(), renderer.height(), UiModel.COLOR_BG);
        drawHeader(model, renderer);
        drawStartupActions(model, renderer);
        drawList(model, renderer);
        drawDetail(model, renderer);
        drawFooter(model, renderer);
    }

    private static void drawHeader(UiModel model, UiRenderer renderer) {
        String title = model.reports().isEmpty() && model.startupActionCount() > 0
                ? "DontCrash: 已处理 " + model.startupActionCount() + " 个启动前冲突"
                : "DontCrash: " + model.reports().size() + " 个 mod 加载失败";
        renderer.text(title, 10, 9, UiModel.COLOR_TITLE);
        renderer.fill(0, model.headerHeight() - 1, renderer.width(), model.headerHeight(), UiModel.COLOR_BORDER);
    }

    private static void drawStartupActions(UiModel model, UiRenderer renderer) {
        List<String> lines = model.startupLines();
        int y = model.headerHeight() + 2;
        int maxWidth = model.listRight() - model.listLeft() - 12;
        for (String line : lines) {
            String shown = TextWrap.ellipsize(line, maxWidth, renderer::textWidth);
            renderer.text(shown, model.listLeft() + 4, y + 5, UiModel.COLOR_CONFLICT);
            y += model.rowHeight();
        }
    }

    private static void drawList(UiModel model, UiRenderer renderer) {
        int left = model.listLeft();
        int right = model.listRight();
        int top = model.listTop();
        int bottom = model.listBottom();

        renderer.fill(left, top, right, bottom, UiModel.COLOR_PANEL);

        int rows = model.visibleRows(renderer.height());
        int rowHeight = model.rowHeight();

        for (int i = 0; i < rows; i++) {
            int index = model.listScroll() + i;
            if (index >= model.reports().size()) {
                break;
            }
            Report report = model.reports().get(index);
            int y = top + i * rowHeight;
            boolean active = index == model.selected();

            if (active) {
                renderer.fill(left + 1, y, right - 1, y + rowHeight - 1, UiModel.COLOR_PANEL_ACTIVE);
            }

            String name = report.primaryMod() != null ? report.primaryMod().name() : "(未知 mod)";
            String id = report.primaryMod() != null ? report.primaryMod().id() : "?";
            String badge = report.isConflict() ? "[冲突]" : report.fatal() ? "[致命]" : "[崩溃]";
            int badgeColor = report.isConflict() ? UiModel.COLOR_CONFLICT : UiModel.COLOR_CRASH;

            String label = name + " (" + id + ")";
            int badgeWidth = renderer.textWidth(badge);
            String shown = TextWrap.ellipsize(label, right - left - badgeWidth - 16, renderer::textWidth);
            renderer.text(shown, left + 6, y + 6, active ? UiModel.COLOR_TITLE : UiModel.COLOR_TEXT);
            renderer.text(badge, right - badgeWidth - 6, y + 6, badgeColor);
        }
        if (model.reports().size() > rows) {
            String hint = (model.listScroll() + 1) + "-" + Math.min(model.reports().size(), model.listScroll() + rows)
                    + "/" + model.reports().size();
            renderer.text(hint, right - renderer.textWidth(hint) - 6, top + 2, UiModel.COLOR_DIM);
        }

        renderer.fill(right - 1, top, right, bottom, UiModel.COLOR_BORDER);
    }

    private static void drawDetail(UiModel model, UiRenderer renderer) {
        int left = model.detailLeft();
        int right = model.detailRight();
        int top = model.listTop();
        int bottom = model.listBottom();

        renderer.fill(left, top, right, bottom, UiModel.COLOR_PANEL);

        Report report = model.selectedReport();
        if (report == null) {
            String message = model.startupActionCount() > 0
                    ? "本次启动前禁用了 mod，原因见左侧。"
                    : "没有可显示的失败信息。";
            renderer.text(message, left + 8, top + 8, UiModel.COLOR_TEXT);
            return;
        }

        String header = report.primaryMod() != null
                ? report.primaryMod().name() + ": " + report.category().label()
                : report.category().label();
        renderer.text(TextWrap.ellipsize(header, right - left - 16, renderer::textWidth),
                left + 8, top + 6, categoryColor(report.category()));
        renderer.fill(left + 4, top + 6 + renderer.lineHeight(), right - 4, top + 7 + renderer.lineHeight(),
                UiModel.COLOR_BORDER);

        int contentTop = top + 10 + renderer.lineHeight();
        int lineHeight = renderer.lineHeight();
        int availableLines = Math.max(1, (bottom - contentTop) / lineHeight);
        int textWidth = right - left - 16;

        List<String> wrapped = TextWrap.wrap(String.join("\n", model.detailLines()), textWidth, renderer::textWidth);
        int scroll = Math.min(model.detailScroll(), Math.max(0, wrapped.size() - availableLines));

        for (int i = 0; i < availableLines; i++) {
            int index = scroll + i;
            if (index >= wrapped.size()) {
                break;
            }
            String line = TextWrap.ellipsize(wrapped.get(index), textWidth, renderer::textWidth);
            int color = UiModel.COLOR_TEXT;
            if (line.startsWith("Caused by:") || line.startsWith("堆栈")) {
                color = UiModel.COLOR_DIM;
            }
            renderer.text(line, left + 8, contentTop + i * lineHeight, color);
        }

        if (wrapped.size() > availableLines) {
            String hint = (scroll + 1) + "/" + wrapped.size();
            renderer.text(hint, right - renderer.textWidth(hint) - 6, bottom - lineHeight - 2, UiModel.COLOR_DIM);
        }
    }

    private static void drawFooter(UiModel model, UiRenderer renderer) {
        int top = renderer.height() - model.footerHeight();
        renderer.fill(0, top, renderer.width(), renderer.height(), UiModel.COLOR_BG);

        for (UiModel.Button button : model.laidOutButtons()) {
            renderer.fill(button.x(), button.y(), button.x() + button.width(), button.y() + button.height(),
                    UiModel.COLOR_BUTTON);
            String label = TextWrap.ellipsize(button.label(), button.width() - 12, renderer::textWidth);
            renderer.text(label, button.x() + 6, button.y() + 6, UiModel.COLOR_TITLE);
        }
    }

    private static int categoryColor(CrashCategory category) {
        return switch (category) {
            case CONFLICT -> UiModel.COLOR_CONFLICT;
            case FATAL -> UiModel.COLOR_CRASH;
            default -> UiModel.COLOR_TITLE;
        };
    }
}
