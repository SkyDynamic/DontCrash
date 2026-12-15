package io.github.skydynamic.dontcrash.preflight;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ResolutionCheck {

    public static final Set<String> BUILTIN_IDS = Set.of("minecraft", "fabricloader", "java", "fabric");

    public enum Kind {
        DUPLICATE_ID("重复 mod id"),
        MISSING_DEPENDENCY("缺少前置"),
        DEPENDENCY_VERSION("前置版本不匹配"),
        BREAK("声明了不兼容（breaks）");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public record Conflict(Kind kind, String modId, String otherId, String detail, List<String> choices) {
        public boolean hasChoice() {
            return choices.size() >= 2;
        }
    }

    private ResolutionCheck() {
    }

    public static List<Conflict> check(List<ModScan.FoundMod> mods) {
        List<Conflict> conflicts = new ArrayList<>();
        Map<String, List<ModScan.FoundMod>> byId = new LinkedHashMap<>();
        for (ModScan.FoundMod mod : mods) {
            byId.computeIfAbsent(mod.id(), key -> new ArrayList<>()).add(mod);
        }

        for (Map.Entry<String, List<ModScan.FoundMod>> entry : byId.entrySet()) {
            if (entry.getValue().size() > 1) {
                List<String> jars = new ArrayList<>();
                for (ModScan.FoundMod mod : entry.getValue()) {
                    jars.add(mod.jar().getFileName().toString());
                }
                conflicts.add(new Conflict(Kind.DUPLICATE_ID, entry.getKey(), entry.getKey(),
                        "同一个 mod id 出现在多个 jar: " + String.join(", ", jars),
                        List.of(entry.getKey())));
            }
        }

        for (ModScan.FoundMod mod : mods) {
            for (Map.Entry<String, String> dependency : mod.depends().entrySet()) {
                String targetId = dependency.getKey();
                String range = dependency.getValue();
                if (BUILTIN_IDS.contains(targetId)) {
                    continue;
                }

                List<ModScan.FoundMod> providers = byId.get(targetId);
                if (providers == null || providers.isEmpty()) {
                    conflicts.add(new Conflict(Kind.MISSING_DEPENDENCY, mod.id(), targetId,
                            mod.name() + " 需要前置 " + targetId + " " + range + "，但没有任何 jar 提供它",
                            List.of()));
                    continue;
                }

                boolean satisfied = false;
                for (ModScan.FoundMod provider : providers) {
                    if (VersionPredicate.test(provider.version(), range)) {
                        satisfied = true;
                        break;
                    }
                }
                if (!satisfied) {
                    conflicts.add(new Conflict(Kind.DEPENDENCY_VERSION, mod.id(), targetId,
                            mod.name() + " 需要 " + targetId + " " + range + "，实际是 "
                                    + providers.get(0).version(),
                            List.of()));
                }
            }
        }

        Set<String> reported = new LinkedHashSet<>();
        for (ModScan.FoundMod mod : mods) {
            for (Map.Entry<String, String> broken : mod.breaks().entrySet()) {
                String targetId = broken.getKey();
                String range = broken.getValue();
                List<ModScan.FoundMod> targets = byId.get(targetId);
                if (targets == null || targets.isEmpty()) {
                    continue;
                }
                for (ModScan.FoundMod target : targets) {
                    if (!VersionPredicate.test(target.version(), range)) {
                        continue;
                    }
                    String key = min(mod.id(), targetId) + "|" + max(mod.id(), targetId);
                    if (!reported.add(key)) {
                        continue; // both sides declared it; report once
                    }
                    List<String> choices = List.of(mod.id(), targetId);
                    conflicts.add(new Conflict(Kind.BREAK, mod.id(), targetId,
                            mod.name() + " 声明与 " + target.name() + " " + range + " 不兼容",
                            choices));
                }
            }
        }

        return conflicts;
    }

    private static String min(String a, String b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    private static String max(String a, String b) {
        return a.compareTo(b) <= 0 ? b : a;
    }
}
