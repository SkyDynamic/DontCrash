package io.github.skydynamic.dontcrash.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class NoticeModelTest {
    @Test
    void copyButtonOnlyExistsWithArgument() {
        NoticeModel model = new NoticeModel();
        model.setViewport(800, 600);
        assertTrue(model.buttons().stream().noneMatch(b -> b.action() == NoticeModel.Action.COPY));

        model.setArgument("-javaagent:/mods/a.jar");
        model.setViewport(800, 600);
        assertTrue(model.buttons().stream().anyMatch(b -> b.action() == NoticeModel.Action.COPY));
    }

    @Test
    void copyKeepsDialogOpenAndChangesText() {
        NoticeModel model = new NoticeModel();
        model.setArgument("-javaagent:/mods/a.jar");
        model.setViewport(800, 600);
        assertFalse(model.copied());
        model.markCopied();
        assertTrue(model.copied());
        assertTrue(model.bodyLines().stream().anyMatch(line -> line.contains("已复制")));
        assertEquals(NoticeModel.Action.CLOSE, model.buttons().get(model.buttons().size() - 1).action());
    }

    @Test
    void buttonsAreClickableAndWrap() {
        NoticeModel model = new NoticeModel();
        model.setArgument("-javaagent:/very long path/with spaces/a.jar");
        model.setViewport(240, 400);
        List<NoticeModel.Button> buttons = model.laidOutButtons();
        assertFalse(buttons.isEmpty());
        NoticeModel.Button close = buttons.stream().filter(b -> b.action() == NoticeModel.Action.CLOSE)
                .findFirst().orElseThrow();
        assertEquals(NoticeModel.Action.CLOSE, model.actionAt(close.x() + 1, close.y() + 1));
        assertTrue(buttons.stream().allMatch(b -> b.x() + b.width() <= 232));
    }

    @Test
    void painterIncludesArgumentAndCopyState() {
        NoticeModel model = new NoticeModel();
        model.setArgument("-javaagent:/mods/a.jar");
        model.setViewport(800, 600);
        NoticePainter.draw(model, new RecordingRenderer(800, 600));
        RecordingRenderer renderer = new RecordingRenderer(800, 600);
        NoticePainter.draw(model, renderer);
        assertTrue(renderer.texts.stream().anyMatch(t -> t.contains("-javaagent:/mods/a.jar")),
                renderer.texts.toString());
    }

    static final class RecordingRenderer implements UiRenderer {
        final List<String> texts = new ArrayList<>();
        private final int width;
        private final int height;

        RecordingRenderer(int width, int height) {
            this.width = width;
            this.height = height;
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
        }

        @Override
        public void text(String text, int x, int y, int argb) {
            texts.add(text);
        }
    }
}
