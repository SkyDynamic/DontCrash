package io.github.skydynamic.dontcrash.mixin;

import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.extensibility.IMixinErrorHandler;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import io.github.skydynamic.dontcrash.early.SystemSide;

public final class DcMixinErrorHandler implements IMixinErrorHandler {
    @Override
    public ErrorAction onApplyError(String targetClassName, Throwable th, IMixinInfo mixin, ErrorAction action) {
        return downgrade("mixin-apply", targetClassName, th, mixin, action);
    }

    @Override
    public ErrorAction onPrepareError(IMixinConfig config, Throwable th, IMixinInfo mixin, ErrorAction action) {
        String target = config != null ? config.getName() : null;
        return downgrade("mixin-prepare", target, th, mixin, action);
    }

    private ErrorAction downgrade(String phase, String context, Throwable th, IMixinInfo mixin, ErrorAction action) {
        try {
            String config = null;
            String mixinClass = null;
            try {
                if (mixin != null) {
                    mixinClass = mixin.getClassName();
                    if (mixin.getConfig() != null) {
                        config = mixin.getConfig().getName();
                    }
                }
            } catch (Throwable ignored) {
            }

            SystemSide.record(phase, null,
                    "config=" + config + ";mixin=" + mixinClass + ";target=" + context, th);
            SystemSide.increment("mixinErrors");
        } catch (Throwable ignored) {
        }
        return action == ErrorAction.ERROR ? ErrorAction.WARN : null;
    }
}
