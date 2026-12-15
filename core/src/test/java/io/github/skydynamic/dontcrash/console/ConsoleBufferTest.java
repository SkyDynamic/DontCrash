package io.github.skydynamic.dontcrash.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.skydynamic.dontcrash.preflight.ModScan;
import io.github.skydynamic.dontcrash.preflight.ResolutionCheck;

class ConsoleBufferTest {
    private static final class Feed extends InputStream {
        private final Deque<Integer> bytes = new ArrayDeque<>();
        private boolean closed;

        synchronized void put(String text) {
            for (byte b : text.getBytes(StandardCharsets.UTF_8)) {
                bytes.add((int) b & 0xFF);
            }
            notifyAll();
        }

        @Override
        public synchronized int read() throws IOException {
            while (bytes.isEmpty() && !closed) {
                try {
                    wait();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IOException(interrupted);
                }
            }
            return bytes.isEmpty() ? -1 : bytes.removeFirst();
        }

        @Override
        public synchronized void close() {
            closed = true;
            notifyAll();
        }
    }

    @Test
    void lineReadLeavesFollowingBytesForServerInput() throws Exception {
        Feed feed = new Feed();
        ConsoleBuffer buffer = new ConsoleBuffer(feed);
        feed.put("yes\nnext command\n");

        ConsoleBuffer.Line line = buffer.readLine(1000);
        assertFalse(line.eof());
        assertFalse(line.timedOut());
        assertEquals("yes", line.text());

        InputStream rest = buffer.asInputStream();
        byte[] out = new byte[12];
        int count = 0;
        while (count < out.length) {
            int read = rest.read(out, count, out.length - count);
            if (read < 0) {
                break;
            }
            count += read;
        }
        assertEquals("next command", new String(out, 0, count, StandardCharsets.UTF_8).trim());
    }

    @Test
    void timeoutDoesNotConsumePartialOrLaterInput() throws Exception {
        Feed feed = new Feed();
        ConsoleBuffer buffer = new ConsoleBuffer(feed);
        feed.put("par");

        ConsoleBuffer.Line timeout = buffer.readLine(80);
        assertTrue(timeout.timedOut());
        assertEquals("", timeout.text());

        feed.put("tial\nrest\n");
        ConsoleBuffer.Line complete = buffer.readLine(1000);
        assertEquals("partial", complete.text());
        assertEquals("rest", buffer.readLine(1000).text());
    }

    @Test
    void eofIsReported() throws Exception {
        Feed feed = new Feed();
        ConsoleBuffer buffer = new ConsoleBuffer(feed);
        feed.close();
        assertTrue(buffer.readLine(1000).eof());
    }

    @Test
    void breakPromptParsesNumberAndReprompts() throws Exception {
        Feed feed = new Feed();
        ConsoleBuffer buffer = new ConsoleBuffer(feed);
        feed.put("bad\n2\n");
        ResolutionCheck.Conflict conflict = new ResolutionCheck.Conflict(
                ResolutionCheck.Kind.BREAK, "a", "b", "a 与 b 冲突", List.of("a", "b"));
        List<ModScan.FoundMod> active = List.of();

        ByteArrayOutputStream err = new ByteArrayOutputStream();
        String choice = ConsolePrompts.chooseBreak(buffer, new PrintStream(err), conflict, active);

        assertEquals("b", choice);
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("1"));
    }

    @Test
    void crashPromptTimesOutToContinueAndClearsNoInput() throws Exception {
        Feed feed = new Feed();
        ConsoleBuffer buffer = new ConsoleBuffer(feed);
        PrintStream out = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);

        ConsolePrompts.CrashChoice timedOut = ConsolePrompts.askContinue(buffer, out, "entrypoint:main", 0.05);
        assertEquals(ConsolePrompts.CrashChoice.CONTINUE, timedOut);

        feed.put("n\n");
        assertEquals("n", buffer.readLine(1000).text(), "input after timeout must remain unread");
    }

    @Test
    void crashPromptAcceptsNo() throws Exception {
        Feed feed = new Feed();
        ConsoleBuffer buffer = new ConsoleBuffer(feed);
        feed.put("n\n");
        PrintStream out = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
        assertEquals(ConsolePrompts.CrashChoice.STOP,
                ConsolePrompts.askContinue(buffer, out, "entrypoint:main", 1));
    }
}
