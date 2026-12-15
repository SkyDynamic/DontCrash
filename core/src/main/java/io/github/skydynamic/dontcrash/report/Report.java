package io.github.skydynamic.dontcrash.report;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.skydynamic.dontcrash.analysis.CrashCategory;
import io.github.skydynamic.dontcrash.util.Json;

public final class Report {

    public static final String ROLE_PRIMARY = "primary";

    public static final String ROLE_INVOLVED = "involved";

    private String id = "";
    private long timestamp = System.currentTimeMillis();
    private String phase = "";
    private CrashCategory category = CrashCategory.UNKNOWN;
    private String summary = "";
    private String detail = "";
    private String primaryModId = "";
    private String conflictGroupId = "";
    private boolean fatal;
    private boolean autoDisabled;
    private final List<ModRef> mods = new ArrayList<>();
    private final List<ThrowableInfo> chain = new ArrayList<>();

    public String id() {
        return id;
    }

    public Report id(String value) {
        this.id = value;
        return this;
    }

    public long timestamp() {
        return timestamp;
    }

    public Report timestamp(long value) {
        this.timestamp = value;
        return this;
    }

    public String phase() {
        return phase;
    }

    public Report phase(String value) {
        this.phase = value;
        return this;
    }

    public CrashCategory category() {
        return category;
    }

    public Report category(CrashCategory value) {
        this.category = value;
        return this;
    }

    public String summary() {
        return summary;
    }

    public Report summary(String value) {
        this.summary = value;
        return this;
    }

    public String detail() {
        return detail;
    }

    public Report detail(String value) {
        this.detail = value;
        return this;
    }

    public String primaryModId() {
        return primaryModId;
    }

    public Report primaryModId(String value) {
        this.primaryModId = value;
        return this;
    }

    public String conflictGroupId() {
        return conflictGroupId;
    }

    public Report conflictGroupId(String value) {
        this.conflictGroupId = value;
        return this;
    }

    public boolean fatal() {
        return fatal;
    }

    public Report fatal(boolean value) {
        this.fatal = value;
        return this;
    }

    public boolean autoDisabled() {
        return autoDisabled;
    }

    public Report autoDisabled(boolean value) {
        this.autoDisabled = value;
        return this;
    }

    public List<ModRef> mods() {
        return mods;
    }

    public Report addMod(ModRef ref) {
        for (ModRef existing : mods) {
            if (existing.id().equals(ref.id())) {
                return this;
            }
        }
        mods.add(ref);
        return this;
    }

    public List<ThrowableInfo> chain() {
        return chain;
    }

    public boolean isConflict() {
        return category == CrashCategory.CONFLICT && mods.size() >= 2;
    }

    public ModRef primaryMod() {
        for (ModRef ref : mods) {
            if (ref.id().equals(primaryModId)) {
                return ref;
            }
        }
        return mods.isEmpty() ? null : mods.get(0);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("timestamp", timestamp);
        map.put("phase", phase);
        map.put("category", category.id());
        map.put("summary", summary);
        map.put("detail", detail);
        map.put("primaryModId", primaryModId);
        map.put("conflictGroupId", conflictGroupId);
        map.put("fatal", fatal);
        map.put("autoDisabled", autoDisabled);

        List<Object> modList = new ArrayList<>();
        for (ModRef ref : mods) {
            modList.add(ref.toMap());
        }
        map.put("mods", modList);

        List<Object> throwableList = new ArrayList<>();
        for (ThrowableInfo info : chain) {
            throwableList.add(info.toMap());
        }
        map.put("throwables", throwableList);
        return map;
    }

    @SuppressWarnings("unchecked")
    public static Report fromMap(Map<String, Object> map) {
        Report report = new Report();
        report.id = str(map.get("id"));
        report.timestamp = map.get("timestamp") instanceof Number n ? n.longValue() : 0L;
        report.phase = str(map.get("phase"));
        report.category = CrashCategory.byId(str(map.get("category")));
        report.summary = str(map.get("summary"));
        report.detail = str(map.get("detail"));
        report.primaryModId = str(map.get("primaryModId"));
        report.conflictGroupId = str(map.get("conflictGroupId"));
        report.fatal = Boolean.TRUE.equals(map.get("fatal"));
        report.autoDisabled = Boolean.TRUE.equals(map.get("autoDisabled"));

        Object mods = map.get("mods");
        if (mods instanceof List<?> list) {
            for (Object element : list) {
                if (element instanceof Map<?, ?> modMap) {
                    report.mods.add(ModRef.fromMap((Map<String, Object>) modMap));
                }
            }
        }

        Object throwables = map.get("throwables");
        if (throwables instanceof List<?> list) {
            for (Object element : list) {
                if (element instanceof Map<?, ?> throwableMap) {
                    report.chain.add(ThrowableInfo.fromMap((Map<String, Object>) throwableMap));
                }
            }
        }

        return report;
    }

    public String toJson() {
        return Json.write(toMap());
    }

    public static Report fromJson(String text) {
        return fromMap(Json.readObject(text));
    }

    private static String str(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    public record ModRef(String id, String name, String version, String jar, String role) {
        public Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", id);
            map.put("name", name);
            map.put("version", version);
            map.put("jar", jar);
            map.put("role", role);
            return map;
        }

        public static ModRef fromMap(Map<String, Object> map) {
            return new ModRef(str(map.get("id")), str(map.get("name")), str(map.get("version")),
                    str(map.get("jar")), str(map.get("role")));
        }
    }

    public record ThrowableInfo(String type, String message, List<String> frames, List<ThrowableInfo> causes) {
        public Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("type", type);
            map.put("message", message);
            map.put("frames", new ArrayList<Object>(frames));
            List<Object> causeList = new ArrayList<>();
            if (causes != null) {
                for (ThrowableInfo cause : causes) {
                    causeList.add(cause.toMap());
                }
            }
            map.put("causes", causeList);
            return map;
        }

        @SuppressWarnings("unchecked")
        public static ThrowableInfo fromMap(Map<String, Object> map) {
            List<String> frames = new ArrayList<>();
            if (map.get("frames") instanceof List<?> list) {
                for (Object frame : list) {
                    frames.add(str(frame));
                }
            }
            List<ThrowableInfo> causes = new ArrayList<>();
            if (map.get("causes") instanceof List<?> list) {
                for (Object cause : list) {
                    if (cause instanceof Map<?, ?> causeMap) {
                        causes.add(fromMap((Map<String, Object>) causeMap));
                    }
                }
            }
            return new ThrowableInfo(str(map.get("type")), str(map.get("message")), frames, causes);
        }
    }
}
