package io.github.skydynamic.dontcrash.analysis;

public enum CrashCategory {

    MIXIN_FAILURE("mixin", "Mixin 应用失败"),

    MISSING_CLASS("missing-class", "缺少前置或类不存在"),

    SYMBOL_MISMATCH("symbol-mismatch", "依赖或游戏版本不匹配"),

    WRONG_JAVA("wrong-java", "Java 版本过低"),

    INIT_FAULT("init-fault", "初始化异常"),

    RUNTIME_FAULT("runtime-fault", "运行期异常"),

    CONFLICT("conflict", "疑似 mod 冲突"),

    FATAL("fatal", "致命错误"),

    UNKNOWN("unknown", "未分类错误");

    private final String id;
    private final String label;

    CrashCategory(String id, String label) {
        this.id = id;
        this.label = label;
    }

    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    public boolean fatal() {
        return this == FATAL;
    }

    public static CrashCategory byId(String id) {
        for (CrashCategory category : values()) {
            if (category.id.equals(id)) {
                return category;
            }
        }
        return UNKNOWN;
    }
}
