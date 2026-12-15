package io.github.skydynamic.dontcrash.early;

import net.fabricmc.loader.api.LanguageAdapter;
import net.fabricmc.loader.api.LanguageAdapterException;
import net.fabricmc.loader.api.ModContainer;

public final class EarlyLanguageAdapter implements LanguageAdapter {
    static {
        try {
            Early.bootstrap();
        } catch (Throwable t) {
            Early.reportBootstrapFailure(t);
        }
    }

    @Override
    public <T> T create(ModContainer mod, String value, Class<T> type) throws LanguageAdapterException {
        throw new LanguageAdapterException("dontcrash:early is an injection adapter and cannot instantiate entrypoints");
    }
}
