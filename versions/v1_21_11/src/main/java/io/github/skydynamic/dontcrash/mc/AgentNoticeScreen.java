package io.github.skydynamic.dontcrash.mc;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.text.Text;

import io.github.skydynamic.dontcrash.ui.NoticeModel;
import io.github.skydynamic.dontcrash.ui.NoticePainter;
import io.github.skydynamic.dontcrash.ui.UiRenderer;

public final class AgentNoticeScreen extends Screen implements UiRenderer {
    private final NoticeModel model = new NoticeModel();
    private final String argument;
    private DrawContext context;

    public AgentNoticeScreen(String argument) {
        super(Text.literal("DontCrash"));
        this.argument = argument;
        model.setArgument(argument);
    }

    @Override
    protected void init() {
        model.setViewport(this.width, this.height, this::textWidth);
    }

    @Override
    public void render(DrawContext drawContext, int mouseX, int mouseY, float delta) {
        this.context = drawContext;
        try {
            NoticePainter.draw(model, this);
        } finally {
            this.context = null;
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        NoticeModel.Action action = model.actionAt((int) click.x(), (int) click.y());
        if (action == NoticeModel.Action.COPY) {
            this.client.keyboard.setClipboard(argument);
            model.markCopied();
            return true;
        }
        if (action == NoticeModel.Action.CLOSE) {
            closeNotice();
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == 256) {
            closeNotice();
            return true;
        }
        return super.keyPressed(input);
    }

    private void closeNotice() {
        this.client.setScreen(new TitleScreen());
    }

    @Override
    public boolean shouldPause() {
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
        return this.textRenderer.getWidth(text);
    }

    @Override
    public int lineHeight() {
        return this.textRenderer.fontHeight;
    }

    @Override
    public void fill(int x1, int y1, int x2, int y2, int argb) {
        if (context != null) {
            context.fill(x1, y1, x2, y2, argb);
        }
    }

    @Override
    public void text(String text, int x, int y, int argb) {
        if (context != null) {
            context.drawTextWithShadow(this.textRenderer, text, x, y, argb);
        }
    }
}
