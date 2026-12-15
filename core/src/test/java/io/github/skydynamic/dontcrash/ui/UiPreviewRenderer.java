package io.github.skydynamic.dontcrash.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

final class UiPreviewRenderer implements UiRenderer {
    private final BufferedImage image;
    private final Graphics2D graphics;
    private final Font font = new Font(Font.MONOSPACED, Font.PLAIN, 12);
    private final Font headerFont = new Font(Font.SANS_SERIF, Font.BOLD, 14);

    UiPreviewRenderer(int width, int height) {
        this.image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        this.graphics = image.createGraphics();
        this.graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        this.graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
    }

    BufferedImage image() {
        graphics.dispose();
        return image;
    }

    @Override
    public int width() {
        return image.getWidth();
    }

    @Override
    public int height() {
        return image.getHeight();
    }

    @Override
    public int textWidth(String text) {
        graphics.setFont(font);
        return graphics.getFontMetrics().stringWidth(text);
    }

    @Override
    public int lineHeight() {
        return 12;
    }

    @Override
    public void fill(int x1, int y1, int x2, int y2, int argb) {
        Color color = new Color(argb, true);
        graphics.setColor(color);
        graphics.fillRect(Math.min(x1, x2), Math.min(y1, y2), Math.abs(x2 - x1), Math.abs(y2 - y1));
    }

    @Override
    public void text(String text, int x, int y, int argb) {
        graphics.setColor(new Color(argb, true));
        graphics.setFont(text.startsWith("DontCrash") ? headerFont : font);
        graphics.drawString(text, x, y + graphics.getFontMetrics().getAscent() - 1);
    }
}
