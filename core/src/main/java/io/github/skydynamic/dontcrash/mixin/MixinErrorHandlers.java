package io.github.skydynamic.dontcrash.mixin;

import io.github.skydynamic.dontcrash.util.DcLog;

public final class MixinErrorHandlers {
    private static final String MIXINS_CLASS = "org.spongepowered.asm.mixin.Mixins";
    private static volatile boolean registered;

    private MixinErrorHandlers() {
    }

    public static boolean register() {
        if (registered) {
            return true;
        }
        try {
            Class<?> mixins = Class.forName(MIXINS_CLASS, true, MixinErrorHandlers.class.getClassLoader());
            mixins.getMethod("registerErrorHandlerClass", String.class)
                    .invoke(null, DcMixinErrorHandler.class.getName());
            registered = true;
            DcLog.info("Registered mixin error handler (fatal mixin errors become recorded warnings)");
        } catch (Throwable t) {
            DcLog.warn("Could not register mixin error handler: " + t);
        }
        return registered;
    }

    public static boolean registered() {
        return registered;
    }
}
