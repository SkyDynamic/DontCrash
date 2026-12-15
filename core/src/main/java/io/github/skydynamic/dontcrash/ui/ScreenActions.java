package io.github.skydynamic.dontcrash.ui;

import java.nio.file.Path;

import io.github.skydynamic.dontcrash.disable.ModDisabler;

public final class ScreenActions {
    private ScreenActions() {
    }

    public static String disable(Path gameDir, String jarPath, String modId) {
        try {
            if (jarPath == null || jarPath.isEmpty()) {
                return "找不到 " + modId + " 的 jar";
            }
            ModDisabler disabler = new ModDisabler(gameDir);
            boolean disabled = disabler.disable(Path.of(jarPath));
            return disabled ? "已禁用 " + modId + "，下次启动生效" : "无法禁用 " + modId + "，文件可能已不存在或已禁用";
        } catch (Throwable t) {
            return "禁用失败: " + t.getMessage();
        }
    }

    public static int restoreAll(Path gameDir) {
        ModDisabler disabler = new ModDisabler(gameDir);
        int restored = 0;
        for (Path disabled : disabler.disabled()) {
            if (disabler.enable(disabled)) {
                restored++;
            }
        }
        return restored;
    }
}
