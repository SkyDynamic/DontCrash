package io.github.skydynamic.dontcrash.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ThrowableCaptureTest {
    @Test
    void capturesCauseChain() {
        Throwable root = new IllegalStateException("boom");
        Throwable wrapper = new ExceptionInInitializerError(root);

        Report.ThrowableInfo info = ThrowableCapture.of(wrapper);

        assertEquals("java.lang.ExceptionInInitializerError", info.type());
        assertEquals(1, info.causes().size());
        assertEquals("java.lang.IllegalStateException", info.causes().get(0).type());
        assertTrue(ThrowableCapture.render(info, "").contains("Caused by:"));
    }

    @Test
    void survivesCyclicThrowableGraphs() {
        RuntimeException first = new RuntimeException("first");
        RuntimeException second = new RuntimeException("second", first);
        first.addSuppressed(second); // cycle: first -> suppressed second -> cause first

        Report.ThrowableInfo info = ThrowableCapture.of(first);

        assertNotNull(info);
        assertTrue(ThrowableCapture.flatten(first).size() <= 3, "flatten must not loop forever");
    }

    @Test
    void boundsFrameCount() {
        Throwable deep = new RuntimeException("deep");
        StackTraceElement[] frames = new StackTraceElement[500];
        for (int i = 0; i < frames.length; i++) {
            frames[i] = new StackTraceElement("com.example.Cls", "m" + i, "Cls.java", i);
        }
        deep.setStackTrace(frames);

        Report.ThrowableInfo info = ThrowableCapture.of(deep);

        assertTrue(info.frames().size() <= 201, "frames must be capped, was " + info.frames().size());
        assertTrue(info.frames().get(info.frames().size() - 1).contains("more frames"));
    }

    @Test
    void suppressedFailuresAreNotMergedIntoOneFailure() {
        RuntimeException primary = new RuntimeException("primary");
        primary.addSuppressed(new IllegalArgumentException("suppressed-one"));
        assertEquals(0, ThrowableCapture.of(primary).causes().size());
        assertEquals(2, ThrowableCapture.flatten(primary).size());
    }
}
