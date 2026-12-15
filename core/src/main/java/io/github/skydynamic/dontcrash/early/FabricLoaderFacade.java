package io.github.skydynamic.dontcrash.early;

import java.nio.file.Path;

import net.fabricmc.loader.api.FabricLoader;

final class FabricLoaderFacade {
    private FabricLoaderFacade() {
    }

    static Object gameDir() {
        return FabricLoader.getInstance().getGameDir();
    }

    static String loaderVersion() {
        return FabricLoader.getInstance()
                .getModContainer("fabricloader")
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
    }

    static Path ownJar() {
        try {
            return FabricLoader.getInstance().getModContainer("dontcrash")
                    .flatMap(container -> container.getOrigin().getPaths().stream()
                            .filter(path -> path.getFileName().toString().endsWith(".jar"))
                            .findFirst())
                    .orElse(null);
        } catch (Throwable t) {
            return null;
        }
    }
}
