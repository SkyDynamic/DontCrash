package io.github.skydynamic.dontcrash.console;

import io.github.skydynamic.dontcrash.util.DcLog;

public final class ServerConsole {
    private static volatile ConsoleBuffer buffer;

    private ServerConsole() {
    }

    public static synchronized void install() {
        if (buffer != null) {
            return;
        }
        try {
            ConsoleBuffer installed = new ConsoleBuffer(System.in, false);
            System.setIn(installed.asInputStream());
            installed.start();
            buffer = installed;
        } catch (Throwable t) {
            DcLog.warn("Could not take over server console input: " + t);
        }
    }

    public static ConsoleBuffer buffer() {
        return buffer;
    }
}
