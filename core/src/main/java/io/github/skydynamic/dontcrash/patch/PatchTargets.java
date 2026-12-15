package io.github.skydynamic.dontcrash.patch;

import java.util.List;

final class PatchTargets {

    static final String HOOK_OWNER = "io/github/skydynamic/dontcrash/hook/Registry";

    private static final PatchTarget ENTRYPOINTS = new PatchTarget(
            "loader-entrypoints",
            "net/fabricmc/loader/impl/FabricLoaderImpl",
            "invokeEntrypoints",
            "(Ljava/lang/String;Ljava/lang/Class;Ljava/util/function/Consumer;)V",
            "onEntrypointStageFailure",
            "(Ljava/lang/Throwable;Ljava/lang/String;)V",
            new int[] {1},
            true);

    private static final PatchTarget MIXIN_BOOTSTRAP = new PatchTarget(
            "mixin-bootstrap",
            "net/fabricmc/loader/impl/launch/FabricMixinBootstrap",
            "init",
            "(Lnet/fabricmc/api/EnvType;Lnet/fabricmc/loader/impl/FabricLoaderImpl;)V",
            "onMixinBootstrapFailure",
            "(Ljava/lang/Throwable;)V",
            new int[0],
            false);

    private PatchTargets() {
    }

    static List<PatchTarget> all() {
        return List.of(ENTRYPOINTS, MIXIN_BOOTSTRAP);
    }
}
