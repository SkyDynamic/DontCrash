package io.github.skydynamic.dontcrash.mc;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import io.github.skydynamic.dontcrash.config.RuntimeState;
import io.github.skydynamic.dontcrash.early.Early;
import io.github.skydynamic.dontcrash.report.Report;
import io.github.skydynamic.dontcrash.report.ReportStore;
import io.github.skydynamic.dontcrash.report.Reporting;
import io.github.skydynamic.dontcrash.ui.ScreenActions;
import io.github.skydynamic.dontcrash.ui.UiModel;
import io.github.skydynamic.dontcrash.ui.UiPainter;
import io.github.skydynamic.dontcrash.ui.UiRenderer;

public final class DontCrashScreen extends Screen implements UiRenderer {
    private final UiModel model = new UiModel();
    private GuiGraphicsExtractor graphics;
    private String statusLine = "";

    public DontCrashScreen(List<Report> reports) {
        super(Component.literal("DontCrash"));
        model.setReports(reports);
        model.setStartupActions(RuntimeState.load(Early.gameDir()).startupActions());
    }

    @Override
    protected void init() {
        model.setViewport(this.width, this.height, this::textWidth);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float delta) {
        this.graphics = extractor;
        try {
            UiPainter.draw(model, this);
            if (!statusLine.isEmpty()) {
                extractor.text(this.font, statusLine, 10, this.height - model.footerHeight() - 14, 0xFFFFE082);
            }
        } finally {
            this.graphics = null;
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        int mouseX = (int) event.x();
        int mouseY = (int) event.y();
        int row = model.rowAt(mouseX, mouseY);
        if (row >= 0) {
            model.select(row);
            return true;
        }
        UiModel.Action action = model.actionAt(mouseX, mouseY);
        if (action != null) {
            perform(action);
            return true;
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (mouseX > model.leftWidth()) {
            int visibleLines = Math.max(1, (model.listBottom() - model.listTop()) / lineHeight());
            model.scrollDetail((int) (-vertical * 3), visibleLines);
        } else {
            model.scrollList((int) -vertical);
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        switch (event.key()) {
            case 264 -> {
                model.selectNext();
                return true;
            }
            case 265 -> {
                model.selectPrevious();
                return true;
            }
            case 266 -> {
                model.scrollDetail(-5, 10);
                return true;
            }
            case 267 -> {
                model.scrollDetail(5, 10);
                return true;
            }
            default -> {
                return super.keyPressed(event);
            }
        }
    }

    private void perform(UiModel.Action action) {
        switch (action) {
            case COPY -> {
                Minecraft.getInstance().keyboardHandler.setClipboard(clipboardText());
                statusLine = "报告已复制";
            }
            case CONTINUE -> Minecraft.getInstance().setScreenAndShow(new TitleScreen());
            case DISABLE -> {
                Report report = model.selectedReport();
                if (report != null && !report.mods().isEmpty()) {
                    Report.ModRef ref = report.mods().get(0);
                    statusLine = ScreenActions.disable(Early.gameDir(), ref.jar(), ref.id());
                }
            }
            case KEEP_FIRST -> keepAndDrop(0, 1);
            case KEEP_SECOND -> keepAndDrop(1, 0);
            case RESTORE -> restoreAll();
        }
    }

    private void keepAndDrop(int keepIndex, int dropIndex) {
        Report report = model.selectedReport();
        if (report == null || report.mods().size() <= Math.max(keepIndex, dropIndex)) {
            return;
        }
        Report.ModRef keep = report.mods().get(keepIndex);
        Report.ModRef drop = report.mods().get(dropIndex);
        statusLine = "已保留 " + keep.id() + "，" + ScreenActions.disable(Early.gameDir(), drop.jar(), drop.id());
    }

    private void restoreAll() {
        try {
            int restored = ScreenActions.restoreAll(Early.gameDir());
            statusLine = restored == 0 ? "没有需要恢复的 mod" : "已恢复 " + restored + " 个 mod，下次启动生效";
            model.setReports(Reporting.refresh(Early.gameDir(), 50));
            model.setStartupActions(List.of());
        } catch (Throwable t) {
            statusLine = "恢复失败: " + t.getMessage();
        }
    }

    private String clipboardText() {
        StringBuilder sb = new StringBuilder("DontCrash\n");
        for (Report report : model.reports()) {
            sb.append('\n').append(ReportStore.render(report));
        }
        return sb.toString();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public int width() {
        return this.width;
    }

    @Override
    public int height() {
        return this.height;
    }

    @Override
    public int textWidth(String text) {
        return this.font.width(text);
    }

    @Override
    public int lineHeight() {
        return this.font.lineHeight;
    }

    @Override
    public void fill(int x1, int y1, int x2, int y2, int argb) {
        if (graphics != null) {
            graphics.fill(x1, y1, x2, y2, argb);
        }
    }

    @Override
    public void text(String text, int x, int y, int argb) {
        if (graphics != null) {
            graphics.text(this.font, text, x, y, argb);
        }
    }
}
