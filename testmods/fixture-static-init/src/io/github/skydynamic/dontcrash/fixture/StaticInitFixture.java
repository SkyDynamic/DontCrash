package io.github.skydynamic.dontcrash.fixture;

import net.fabricmc.api.ModInitializer;

public final class StaticInitFixture implements ModInitializer {
    static {
        if (Boolean.getBoolean("dontcrash.fixture.disabled")) {
        } else {
            throw new IllegalStateException("fixture-static-init: deliberate failure in <clinit>");
        }
    }

    @Override
    public void onInitialize() {
    }
}
