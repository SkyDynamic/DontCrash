package io.github.skydynamic.dontcrash.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.skydynamic.dontcrash.util.AtomicFiles;
import io.github.skydynamic.dontcrash.util.DcLog;
import io.github.skydynamic.dontcrash.util.Json;

public final class RuntimeState {
    public record Action(String modId, String file, String reason, String action) {
    }

    public record State(boolean agentNoticeShown, List<Action> startupActions) {
    }

    private static final State EMPTY = new State(false, List.of());

    private RuntimeState() {
    }

    public static Path file(Path gameDir) {
        return gameDir.resolve("config").resolve("dontcrash").resolve("state.json");
    }

    public static synchronized State load(Path gameDir) {
        Path file = file(gameDir);
        if (!Files.isRegularFile(file)) {
            return EMPTY;
        }
        try {
            Map<String, Object> root = Json.readObject(Files.readString(file, StandardCharsets.UTF_8));
            boolean notice = Boolean.TRUE.equals(root.get("agentNoticeShown"));
            List<Action> actions = new ArrayList<>();
            if (root.get("startupActions") instanceof List<?> list) {
                for (Object element : list) {
                    if (element instanceof Map<?, ?> map) {
                        actions.add(new Action(string(map.get("modId")), string(map.get("file")),
                                string(map.get("reason")), string(map.get("action"))));
                    }
                }
            }
            return new State(notice, List.copyOf(actions));
        } catch (Throwable t) {
            DcLog.warn("Could not read " + file + ": " + t);
            return EMPTY;
        }
    }

    public static synchronized void save(Path gameDir, State state) throws Exception {
        List<Object> actions = new ArrayList<>();
        for (Action action : state.startupActions()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("modId", action.modId());
            entry.put("file", action.file());
            entry.put("reason", action.reason());
            entry.put("action", action.action());
            actions.add(entry);
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("agentNoticeShown", state.agentNoticeShown());
        root.put("startupActions", actions);
        AtomicFiles.write(file(gameDir), Json.write(root));
    }

    public static void markAgentNoticeShown(Path gameDir) {
        try {
            State current = load(gameDir);
            save(gameDir, new State(true, current.startupActions()));
        } catch (Throwable t) {
            DcLog.warn("Could not update " + file(gameDir) + ": " + t);
        }
    }

    public static void recordStartup(Path gameDir, List<Action> actions) {
        try {
            State current = load(gameDir);
            save(gameDir, new State(current.agentNoticeShown(), List.copyOf(actions)));
        } catch (Throwable t) {
            DcLog.warn("Could not update " + file(gameDir) + ": " + t);
        }
    }

    private static String string(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
