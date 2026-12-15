package io.github.skydynamic.dontcrash.fixture;

import net.fabricmc.api.ModInitializer;

import io.github.skydynamic.dontcrash.fixture.conflict.Exploder;

public final class ConflictFixture implements ModInitializer {
    @Override
    public void onInitialize() {
        Exploder.explode();
    }
}
