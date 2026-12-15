package io.github.skydynamic.dontcrash.fixture;

import net.fabricmc.api.ModInitializer;

import io.github.skydynamic.dontcrash.fixture.stub.AbsentApi;

public final class MissingClassFixture implements ModInitializer {
    @Override
    public void onInitialize() {
        AbsentApi.hello();
    }
}
