package io.github.skydynamic.dontcrash.ui;

import java.util.List;

public final class NoticePainter {
    private NoticePainter() {
    }

    public static void draw(NoticeModel model, UiRenderer renderer) {
        model.setViewport(renderer.width(), renderer.height(), renderer::textWidth);
        renderer.fill(0, 0, renderer.width(), renderer.height(), 0x99000000);
        renderer.fill(model.panelLeft(), model.panelTop(), model.panelRight(), model.panelBottom(),
                UiModel.COLOR_PANEL);
        renderer.fill(model.panelLeft(), model.panelTop(), model.panelRight(), model.panelTop() + 1,
                UiModel.COLOR_BORDER);
        renderer.text("DontCrash", model.panelLeft() + 12, model.panelTop() + 10, UiModel.COLOR_TITLE);

        int textWidth = model.panelRight() - model.panelLeft() - 24;
        int y = model.contentTop();
        int lineHeight = renderer.lineHeight();
        for (String line : TextWrap.wrap(String.join("\n", model.bodyLines()), textWidth, renderer::textWidth)) {
            if (y + lineHeight > model.contentBottom()) {
                break;
            }
            int color = line.startsWith("-javaagent:") ? UiModel.COLOR_CONFLICT : UiModel.COLOR_TEXT;
            renderer.text(TextWrap.ellipsize(line, textWidth, renderer::textWidth),
                    model.panelLeft() + 12, y, color);
            y += lineHeight + 2;
        }

        for (NoticeModel.Button button : model.laidOutButtons()) {
            renderer.fill(button.x(), button.y(), button.x() + button.width(), button.y() + button.height(),
                    UiModel.COLOR_BUTTON);
            String label = TextWrap.ellipsize(button.label(), button.width() - 12, renderer::textWidth);
            renderer.text(label, button.x() + 6, button.y() + 6, UiModel.COLOR_TITLE);
        }
    }
}
