package io.github.skydynamic.dontcrash.mc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import io.github.skydynamic.dontcrash.ui.NoticeModel;
import io.github.skydynamic.dontcrash.ui.NoticePainter;
import io.github.skydynamic.dontcrash.ui.UiRenderer;

public final class AgentNoticeScreen extends Screen implements UiRenderer {
    private final NoticeModel model = new NoticeModel();
    private final String argument;
    private GuiGraphicsExtractor graphics;

    public AgentNoticeScreen(String argument) {
        super(Component.literal("DontCrash"));
        this.argument = argument;
        model.setArgument(argument);
    }

    @Override
    protected void init() {
        model.setViewport(this.width, this.height, this::textWidth);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float delta) {
        this.graphics = extractor;
        try {
            NoticePainter.draw(model, this);
        } finally {
            this.graphics = null;
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        NoticeModel.Action action = model.actionAt((int) event.x(), (int) event.y());
        if (action == NoticeModel.Action.COPY) {
            Minecraft.getInstance().keyboardHandler.setClipboard(argument);
            model.markCopied();
            return true;
        }
        if (action == NoticeModel.Action.CLOSE) {
            closeNotice();
            return true;
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 256) {
            closeNotice();
            return true;
        }
        return super.keyPressed(event);
    }

    private void closeNotice() {
        Minecraft.getInstance().setScreenAndShow(new TitleScreen());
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
