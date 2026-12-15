package io.github.skydynamic.dontcrash.early;

import java.util.ArrayList;
import java.util.List;

import io.github.skydynamic.dontcrash.report.CapturedFailure;

public final class EventReader {
    private EventReader() {
    }

    public static List<CapturedFailure> read() {
        List<CapturedFailure> failures = new ArrayList<>();
        for (Object[] event : SystemSide.snapshot()) {
            try {
                if (event == null || event.length < 5) {
                    continue;
                }
                String phase = asString(event[0]);
                String modId = asString(event[1]);
                String detail = asString(event[2]);
                Throwable throwable = event[3] instanceof Throwable t ? t : null;
                long time = event[4] instanceof Number n ? n.longValue() : System.currentTimeMillis();
                if (throwable == null) {
                    continue;
                }
                failures.add(new CapturedFailure(phase, modId, detail, throwable, time));
            } catch (Throwable ignored) {
            }
        }
        return failures;
    }

    private static String asString(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
