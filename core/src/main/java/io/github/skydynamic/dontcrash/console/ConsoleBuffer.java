package io.github.skydynamic.dontcrash.console;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public final class ConsoleBuffer {
    public record Line(String text, boolean eof, boolean timedOut) {
    }

    private final Object lock = new Object();
    private byte[] bytes = new byte[256];
    private int head;
    private int size;
    private boolean eof;
    private final InputStream source;

    public ConsoleBuffer(InputStream source) {
        this(source, true);
    }

    public ConsoleBuffer(InputStream source, boolean start) {
        this.source = source;
        if (start) {
            start();
        }
    }

    public void start() {
        Thread pump = new Thread(() -> pump(source), "dontcrash-console-input");
        pump.setDaemon(true);
        pump.start();
    }

    private void pump(InputStream source) {
        if (source == null) {
            finish();
            return;
        }
        try {
            while (true) {
                int next = source.read();
                if (next < 0) {
                    finish();
                    return;
                }
                append((byte) next);
            }
        } catch (Throwable t) {
            finish();
        }
    }

    private void finish() {
        synchronized (lock) {
            eof = true;
            lock.notifyAll();
        }
    }

    private void append(byte value) {
        synchronized (lock) {
            if (size == bytes.length) {
                bytes = java.util.Arrays.copyOf(bytes, bytes.length * 2);
            }
            bytes[(head + size) % bytes.length] = value;
            size++;
            lock.notifyAll();
        }
    }

    private byte take() {
        byte value = bytes[head];
        head = (head + 1) % bytes.length;
        size--;
        return value;
    }

    public Line readLine(long timeoutMillis) {
        long deadline = timeoutMillis <= 0 ? Long.MAX_VALUE
                : System.nanoTime() + timeoutMillis * 1_000_000L;
        synchronized (lock) {
            while (true) {
                for (int i = 0; i < size; i++) {
                    if (bytes[(head + i) % bytes.length] == '\n') {
                        byte[] line = new byte[i];
                        for (int j = 0; j < i; j++) {
                            line[j] = take();
                        }
                        take();
                        String text = new String(line, StandardCharsets.UTF_8);
                        if (text.endsWith("\r")) {
                            text = text.substring(0, text.length() - 1);
                        }
                        return new Line(text, false, false);
                    }
                }
                if (eof) {
                    byte[] rest = new byte[size];
                    for (int i = 0; i < rest.length; i++) {
                        rest[i] = take();
                    }
                    String text = new String(rest, StandardCharsets.UTF_8);
                    return new Line(text, true, false);
                }
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) {
                    return new Line("", false, true);
                }
                try {
                    lock.wait(remaining / 1_000_000L, (int) (remaining % 1_000_000L));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return new Line("", false, true);
                }
            }
        }
    }

    public InputStream asInputStream() {
        return new InputStream() {
            @Override
            public int read() {
                synchronized (lock) {
                    while (size == 0 && !eof) {
                        try {
                            lock.wait();
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                            return -1;
                        }
                    }
                    if (size == 0) {
                        return -1;
                    }
                    return take() & 0xFF;
                }
            }

            @Override
            public int read(byte[] target, int offset, int length) {
                if (length == 0) {
                    return 0;
                }
                synchronized (lock) {
                    while (size == 0 && !eof) {
                        try {
                            lock.wait();
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                            return -1;
                        }
                    }
                    if (size == 0) {
                        return -1;
                    }
                    int count = Math.min(length, size);
                    for (int i = 0; i < count; i++) {
                        target[offset + i] = take();
                    }
                    return count;
                }
            }

            @Override
            public int available() {
                synchronized (lock) {
                    return size;
                }
            }
        };
    }
}
