package io.github.skydynamic.dontcrash.agent;

import java.nio.file.Path;

public final class AgentArgument {
    private AgentArgument() {
    }

    public static String of(Path jar) {
        String path = jar.toAbsolutePath().normalize().toString();
        if (path.indexOf(' ') >= 0 || path.indexOf('\t') >= 0) {
            path = "\"" + path.replace("\"", "\\\"") + "\"";
        }
        return "-javaagent:" + path;
    }
}
