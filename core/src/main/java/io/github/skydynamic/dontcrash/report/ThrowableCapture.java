package io.github.skydynamic.dontcrash.report;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;

import io.github.skydynamic.dontcrash.report.Report.ThrowableInfo;

public final class ThrowableCapture {
    private static final int MAX_FRAMES = 200;
    private static final int MAX_DEPTH = 12;

    private ThrowableCapture() {
    }

    public static ThrowableInfo of(Throwable throwable) {
        Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        return of(throwable, 0, seen);
    }

    private static ThrowableInfo of(Throwable throwable, int depth, Set<Throwable> seen) {
        if (throwable == null) {
            return new ThrowableInfo("", "", List.of(), List.of());
        }

        List<String> frames = new ArrayList<>();
        StackTraceElement[] trace = throwable.getStackTrace();
        for (int i = 0; i < trace.length && i < MAX_FRAMES; i++) {
            frames.add("at " + trace[i]);
        }
        if (trace.length > MAX_FRAMES) {
            frames.add("... (" + (trace.length - MAX_FRAMES) + " more frames)");
        }

        List<ThrowableInfo> causes = new ArrayList<>();
        if (depth < MAX_DEPTH && seen.add(throwable)) {
            if (throwable.getCause() != null && throwable.getCause() != throwable) {
                causes.add(of(throwable.getCause(), depth + 1, seen));
            }
        }

        return new ThrowableInfo(throwable.getClass().getName(),
                throwable.getMessage() == null ? "" : throwable.getMessage(), frames, causes);
    }

    public static List<Throwable> causeChain(Throwable throwable) {
        List<Throwable> out = new ArrayList<>();
        Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Throwable current = throwable; current != null && seen.add(current); current = current.getCause()) {
            out.add(current);
        }
        return out;
    }

    public static List<Throwable> flatten(Throwable throwable) {
        List<Throwable> out = new ArrayList<>();
        Deque<Throwable> queue = new ArrayDeque<>();
        Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        if (throwable != null) {
            queue.add(throwable);
        }
        while (!queue.isEmpty()) {
            Throwable current = queue.poll();
            if (!seen.add(current)) {
                continue;
            }
            out.add(current);
            if (current.getCause() != null) {
                queue.add(current.getCause());
            }
            for (Throwable suppressed : current.getSuppressed()) {
                if (suppressed != null) {
                    queue.add(suppressed);
                }
            }
        }
        return out;
    }

    public static String render(ThrowableInfo info, String indent) {
        StringBuilder sb = new StringBuilder();
        sb.append(indent).append(info.type());
        if (!info.message().isEmpty()) {
            sb.append(": ").append(firstLine(info.message()));
        }
        sb.append('\n');
        for (String frame : info.frames()) {
            sb.append(indent).append("  ").append(frame).append('\n');
        }
        for (ThrowableInfo cause : info.causes()) {
            sb.append(indent).append("Caused by: ");
            sb.append(render(cause, indent).stripLeading());
        }
        return sb.toString();
    }

    public static String firstLine(String text) {
        int idx = text.indexOf('\n');
        return idx < 0 ? text : text.substring(0, idx);
    }
}
