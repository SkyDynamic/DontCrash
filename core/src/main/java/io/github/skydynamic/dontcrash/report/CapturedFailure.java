package io.github.skydynamic.dontcrash.report;

public record CapturedFailure(String phase, String modId, String detail, Throwable throwable, long time) {
}
