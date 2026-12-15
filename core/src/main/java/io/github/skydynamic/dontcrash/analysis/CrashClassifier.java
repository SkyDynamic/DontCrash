package io.github.skydynamic.dontcrash.analysis;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.skydynamic.dontcrash.report.ThrowableCapture;

public final class CrashClassifier {
    private static final Pattern ENTRYPOINT_PROVIDER =
            Pattern.compile("provided by '([^']+)' at '([^']+)'");
    private static final Pattern CLASS_FILE_VERSION =
            Pattern.compile("class file version (\\d+)");

    private CrashClassifier() {
    }

    public record Analysis(CrashCategory category, String summary, String detail,
            String primaryModId, Set<String> involvedMods) {

        public boolean isConflict() {
            return involvedMods.size() >= 2;
        }
    }

    public static Analysis classify(Throwable throwable, String phase, String hookDetail, ModIndex index) {
        ModIndex safeIndex = index == null ? ModIndex.empty() : index;
        String phaseName = phase == null ? "" : phase;
        String detail = hookDetail == null ? "" : hookDetail;

        List<Throwable> chain = ThrowableCapture.causeChain(throwable);
        Set<String> involved = new LinkedHashSet<>();
        String primary = "";
        List<String> entrypointMods = new ArrayList<>();
        for (Throwable element : chain) {
            String message = element.getMessage();
            if (message == null) {
                continue;
            }
            Matcher matcher = ENTRYPOINT_PROVIDER.matcher(message);
            while (matcher.find()) {
                entrypointMods.add(matcher.group(1));
            }
        }
        if (!entrypointMods.isEmpty()) {
            primary = entrypointMods.get(0);
            involved.addAll(entrypointMods);
        }
        for (Throwable element : chain) {
            involved.addAll(safeIndex.modsInFrames(framesOf(element)));
        }
        if (primary.isEmpty() && !involved.isEmpty()) {
            primary = involved.iterator().next();
        }
        for (Throwable element : chain) {
            String type = element.getClass().getName();
            if (type.startsWith("org.spongepowered.asm.mixin") && isMixinFailure(type)) {
                String config = extract(detail, "config=");
                String mixinClass = extract(detail, "mixin=");
                String target = extract(detail, "target=");
                String owner = safeIndex.ownerOfMixinConfig(config);
                if (owner != null) {
                    involved.add(owner);
                    if (primary.isEmpty()) {
                        primary = owner;
                    }
                }
                String mixinOwner = safeIndex.ownerOfClass(mixinClass);
                if (mixinOwner != null) {
                    involved.add(mixinOwner);
                    if (primary.isEmpty()) {
                        primary = mixinOwner;
                    }
                }
                involved.addAll(safeIndex.modsInFrames(framesOf(element)));

                String summary = owner != null
                        ? "mixin 配置 " + config + " 无法应用到 " + target + "（" + describeMixinError(element) + "）"
                        : "mixin 无法应用（" + describeMixinError(element) + "）";
                return new Analysis(involved.size() >= 2 ? CrashCategory.CONFLICT : CrashCategory.MIXIN_FAILURE,
                        summary, detail, primary, involved);
            }
        }
        for (Throwable element : chain) {
            String type = element.getClass().getName();
            if (type.equals("java.lang.NoClassDefFoundError") || type.equals("java.lang.ClassNotFoundException")) {
                String missing = classNameOf(element);
                String owner = safeIndex.ownerOfClass(missing);
                if (owner != null) {
                    involved.add(owner);
                    if (primary.isEmpty()) {
                        primary = owner;
                    }
                    return new Analysis(CrashCategory.MISSING_CLASS,
                            "缺少 " + modName(safeIndex, owner) + " 提供的类 " + missing + "（前置未安装或版本不符）",
                            missing, primary, involved);
                }
                return new Analysis(CrashCategory.MISSING_CLASS,
                        "找不到类 " + missing + "（缺少前置模组或版本不匹配）", missing, primary, involved);
            }
        }

        for (Throwable element : chain) {
            String type = element.getClass().getName();
            if (type.equals("java.lang.NoSuchMethodError") || type.equals("java.lang.NoSuchFieldError")
                    || type.equals("java.lang.AbstractMethodError")
                    || type.equals("java.lang.IncompatibleClassChangeError")
                    || type.equals("java.lang.IllegalAccessError")) {
                String symbol = shortMessage(element);
                String ownerClass = ownerClassOf(symbol);
                String owner = safeIndex.ownerOfClass(ownerClass);
                if (owner != null) {
                    involved.add(owner);
                    if (primary.isEmpty()) {
                        primary = owner;
                    }
                }
                String where = owner != null ? modName(safeIndex, owner) : ownerClass;
                String kind = type.substring(type.lastIndexOf('.') + 1);
                return new Analysis(CrashCategory.SYMBOL_MISMATCH,
                        kind + ": " + symbol + " 与 " + where + " 的期望不一致（版本不匹配）",
                        symbol, primary, involved);
            }
        }
        for (Throwable element : chain) {
            if (element.getClass().getName().equals("java.lang.UnsupportedClassVersionError")) {
                Matcher matcher = CLASS_FILE_VERSION.matcher(String.valueOf(element.getMessage()));
                String version = matcher.find() ? matcher.group(1) : "?";
                return new Analysis(CrashCategory.WRONG_JAVA,
                        "mod 使用更高版本的 Java 编译（class file " + version + "），当前运行时无法加载",
                        "classFileVersion=" + version, primary, involved);
            }
        }
        for (Throwable element : chain) {
            String type = element.getClass().getName();
            if (type.equals("java.lang.OutOfMemoryError") || type.equals("java.lang.StackOverflowError")
                    || type.equals("java.lang.ThreadDeath")) {
                return new Analysis(CrashCategory.FATAL,
                        type.substring(type.lastIndexOf('.') + 1) + ": " + shortMessage(element),
                        shortMessage(element), primary, involved);
            }
        }
        boolean staticInit = chain.stream().anyMatch(t -> t.getClass().getName().equals("java.lang.ExceptionInInitializerError"));
        Throwable deepest = chain.isEmpty() ? throwable : chain.get(chain.size() - 1);
        String summary = (staticInit ? "静态初始化失败: " : "初始化时抛出 ") + deepest.getClass().getSimpleName()
                + (shortMessage(deepest).isEmpty() ? "" : ": " + shortMessage(deepest));

        CrashCategory category = involved.size() >= 2 ? CrashCategory.CONFLICT
                : staticInit || phaseName.startsWith("entrypoint") || phaseName.startsWith("mixin")
                        ? CrashCategory.INIT_FAULT
                        : CrashCategory.RUNTIME_FAULT;

        return new Analysis(category, summary, detail, primary, involved);
    }

    public static String[] providerOf(Throwable throwable) {
        if (throwable == null || throwable.getMessage() == null) {
            return null;
        }
        Matcher matcher = ENTRYPOINT_PROVIDER.matcher(throwable.getMessage());
        return matcher.find() ? new String[] {matcher.group(1), matcher.group(2)} : null;
    }

    private static boolean isMixinFailure(String type) {
        return type.contains("MixinApplyError") || type.contains("MixinException")
                || type.contains("InvalidInjectionException") || type.contains("InvalidMixinException")
                || type.contains("InvalidAccessorException");
    }

    private static String describeMixinError(Throwable throwable) {
        List<Throwable> chain = ThrowableCapture.causeChain(throwable);
        for (int i = chain.size() - 1; i >= 0; i--) {
            String message = chain.get(i).getMessage();
            if (message != null && !message.isBlank()) {
                return ThrowableCapture.firstLine(message).trim();
            }
        }
        return throwable.getClass().getSimpleName();
    }

    private static List<String> framesOf(Throwable throwable) {
        List<String> frames = new ArrayList<>();
        for (StackTraceElement element : throwable.getStackTrace()) {
            frames.add("at " + element);
        }
        return frames;
    }

    private static String classNameOf(Throwable throwable) {
        String message = shortMessage(throwable);
        if (message.startsWith("Could not initialize class ")) {
            return message.substring("Could not initialize class ".length()).trim();
        }
        int space = message.indexOf(' ');
        return (space > 0 ? message.substring(0, space) : message).trim();
    }

    private static String ownerClassOf(String symbol) {
        if (symbol == null || symbol.isEmpty()) {
            return "";
        }
        int paren = symbol.indexOf('(');
        String head = paren > 0 ? symbol.substring(0, paren) : symbol;
        int lastDot = head.lastIndexOf('.');
        return lastDot > 0 ? head.substring(0, lastDot) : head;
    }

    private static String shortMessage(Throwable throwable) {
        String message = throwable.getMessage();
        return message == null ? "" : ThrowableCapture.firstLine(message).trim();
    }

    private static String extract(String detail, String key) {
        int start = detail.indexOf(key);
        if (start < 0) {
            return null;
        }
        start += key.length();
        int end = detail.indexOf(';', start);
        return (end < 0 ? detail.substring(start) : detail.substring(start, end)).trim();
    }

    private static String modName(ModIndex index, String modId) {
        ModIndex.ModEntry entry = index.mod(modId);
        if (entry == null) {
            return modId;
        }
        return entry.name() + " (" + entry.id() + ")";
    }
}
