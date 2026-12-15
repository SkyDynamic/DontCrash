package io.github.skydynamic.dontcrash.fixture.conflict;

public final class Exploder {
    private Exploder() {
    }

    public static void explode() {
        throw new IllegalStateException("fixture-conflict-b: incompatible with the caller");
    }
}
