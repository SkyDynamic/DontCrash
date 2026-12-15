package io.github.skydynamic.dontcrash.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

public final class NoticeModel {
    private static final int BUTTON_HEIGHT = 20;
    private static final int PADDING = 12;

    private String argument;
    private boolean copied;
    private int width;
    private int height;
    private ToIntFunction<String> measure = text -> text.length() * 6;

    public void setArgument(String argument) {
        this.argument = argument;
    }

    public boolean copied() {
        return copied;
    }

    public void markCopied() {
        copied = true;
    }

    public void setViewport(int width, int height) {
        setViewport(width, height, text -> text.length() * 6);
    }

    public void setViewport(int width, int height, ToIntFunction<String> textMeasure) {
        this.width = width;
        this.height = height;
        this.measure = textMeasure;
    }

    public int panelLeft() {
        return Math.max(8, (width - Math.min(560, width - 32)) / 2);
    }

    public int panelRight() {
        return width - panelLeft();
    }

    public int panelTop() {
        return Math.max(8, (height - Math.min(260, height - 32)) / 2);
    }

    public int panelBottom() {
        return height - panelTop();
    }

    public int footerHeight() {
        List<List<Button>> rows = buttonRows(buttons());
        return 10 + rows.size() * BUTTON_HEIGHT + Math.max(0, rows.size() - 1) * 4;
    }

    public int contentTop() {
        return panelTop() + 32;
    }

    public int contentBottom() {
        return panelBottom() - footerHeight() - 4;
    }

    public List<String> bodyLines() {
        List<String> lines = new ArrayList<>();
        lines.add("本次启动没有启用 -javaagent。");
        lines.add("缺少前置、breaks 冲突和重复 mod id 仍可能让游戏在启动前退出。");
        if (argument != null) {
            lines.add("把这个参数加入启动器的自定义 JVM 参数，下次启动生效：");
            lines.add(argument);
            if (copied) {
                lines.add("已复制。把它粘贴到启动器的自定义 JVM 参数中。");
            }
        } else {
            lines.add("当前是开发环境，没有可复制的 mod jar 路径。请用构建出的 jar 启动，并添加 -javaagent:<jar 路径>。");
        }
        return lines;
    }

    public List<Button> buttons() {
        List<Button> buttons = new ArrayList<>();
        if (argument != null) {
            buttons.add(new Button(Action.COPY, "复制参数"));
        }
        buttons.add(new Button(Action.CLOSE, "关闭"));
        return buttons;
    }

    public List<Button> laidOutButtons() {
        List<Button> buttons = buttons();
        List<List<Button>> rows = buttonRows(buttons);
        int x = panelRight() - PADDING;
        int y = panelBottom() - 6 - rows.size() * BUTTON_HEIGHT - Math.max(0, rows.size() - 1) * 4;
        for (List<Button> row : rows) {
            int rowWidth = 0;
            for (Button button : row) {
                rowWidth += button.width() + 6;
            }
            if (!row.isEmpty()) {
                rowWidth -= 6;
            }
            x = panelRight() - PADDING - rowWidth;
            for (Button button : row) {
                button.setBounds(x, y, button.width(), BUTTON_HEIGHT);
                x += button.width() + 6;
            }
            y += BUTTON_HEIGHT + 4;
        }
        return buttons;
    }

    private List<List<Button>> buttonRows(List<Button> buttons) {
        int maxWidth = Math.max(1, panelRight() - panelLeft() - 2 * PADDING);
        List<List<Button>> rows = new ArrayList<>();
        List<Button> row = new ArrayList<>();
        int used = 0;
        for (Button button : buttons) {
            int w = Math.min(maxWidth, measure.applyAsInt(button.label()) + 12);
            button.w = Math.max(1, w);
            if (!row.isEmpty() && used + button.w > maxWidth) {
                rows.add(row);
                row = new ArrayList<>();
                used = 0;
            }
            row.add(button);
            used += button.w + 6;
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
        COPY, CLOSE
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
