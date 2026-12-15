package io.github.skydynamic.dontcrash.preflight;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class LaunchResolver {
    @FunctionalInterface
    public interface BreakPrompt {
        String keep(ResolutionCheck.Conflict conflict, List<ModScan.FoundMod> active);
    }

    public record Action(String modId, Path jar, String reason) {
    }

    public record Plan(List<Action> disable, List<ModScan.FoundMod> remaining, boolean aborted, String message) {
    }

    private LaunchResolver() {
    }

    public static Plan resolve(List<ModScan.FoundMod> mods, BreakPrompt prompt) {
        List<ModScan.FoundMod> active = new ArrayList<>(mods);
        List<Action> disabled = new ArrayList<>();

        while (true) {
            List<ResolutionCheck.Conflict> conflicts = ResolutionCheck.check(active);
            if (conflicts.isEmpty()) {
                return new Plan(List.copyOf(disabled), List.copyOf(active), false, "");
            }

            ResolutionCheck.Conflict conflict = conflicts.get(0);
            List<ModScan.FoundMod> targets;
            String reason;

            switch (conflict.kind()) {
                case MISSING_DEPENDENCY, DEPENDENCY_VERSION -> {
                    ModScan.FoundMod owner = byId(active, conflict.modId());
                    if (owner == null) {
                        return abort("找不到 " + conflict.modId() + " 对应的 jar");
                    }
                    targets = List.of(owner);
                    reason = conflict.detail();
                }
                case DUPLICATE_ID -> {
                    List<ModScan.FoundMod> sameId = new ArrayList<>();
                    for (ModScan.FoundMod mod : active) {
                        if (mod.id().equals(conflict.modId())) {
                            sameId.add(mod);
                        }
                    }
                    sameId.sort(Comparator.comparing(mod -> mod.jar().toString()));
                    if (sameId.size() < 2) {
                        return abort("重复 mod id 记录与 jar 不一致: " + conflict.modId());
                    }
                    ModScan.FoundMod keep = sameId.get(0);
                    targets = new ArrayList<>(sameId.subList(1, sameId.size()));
                    reason = "重复 mod id，保留 " + keep.jar().getFileName();
                }
                case BREAK -> {
                    String keepId;
                    try {
                        keepId = prompt.keep(conflict, List.copyOf(active));
                    } catch (Throwable t) {
                        return abort("选择 breaks 冲突时出错: " + t);
                    }
                    if (keepId == null || !conflict.choices().contains(keepId)) {
                        return abort("没有为 breaks 冲突选择要保留的 mod: " + conflict.detail());
                    }
                    String dropId = conflict.choices().get(0).equals(keepId)
                            ? conflict.choices().get(1) : conflict.choices().get(0);
                    ModScan.FoundMod drop = byId(active, dropId);
                    if (drop == null) {
                        return abort("找不到 " + dropId + " 对应的 jar");
                    }
                    targets = List.of(drop);
                    reason = conflict.detail() + "，保留 " + keepId;
                }
                default -> {
                    return abort("无法处理冲突类型 " + conflict.kind());
                }
            }

            for (ModScan.FoundMod target : targets) {
                if (target.id().equals("dontcrash")) {
                    return abort("冲突涉及 DontCrash，不能自动禁用: " + conflict.detail());
                }
            }

            for (ModScan.FoundMod target : targets) {
                if (disabled.stream().anyMatch(action -> action.jar().equals(target.jar()))) {
                    continue;
                }
                disabled.add(new Action(target.id(), target.jar(), reason));
                active.removeIf(mod -> mod.jar().equals(target.jar()));
            }
        }
    }

    private static ModScan.FoundMod byId(List<ModScan.FoundMod> mods, String id) {
        for (ModScan.FoundMod mod : mods) {
            if (mod.id().equals(id)) {
                return mod;
            }
        }
        return null;
    }

    private static Plan abort(String message) {
        return new Plan(List.of(), List.of(), true, message);
    }
}
