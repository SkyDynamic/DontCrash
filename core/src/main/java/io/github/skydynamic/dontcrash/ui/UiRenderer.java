package io.github.skydynamic.dontcrash.ui;

public interface UiRenderer {
    int width();

    int height();

    int textWidth(String text);

    int lineHeight();

    void fill(int x1, int y1, int x2, int y2, int argb);

    void text(String text, int x, int y, int argb);
}
