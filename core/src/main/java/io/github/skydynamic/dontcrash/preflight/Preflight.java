package io.github.skydynamic.dontcrash.preflight;

import java.io.PrintStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.skydynamic.dontcrash.util.Json;

public final class Preflight {
    public static void main(String[] args) {
        int code = run(args, System.out, System.err);
        if (code != 0) {
            System.exit(code);
        }
    }

    public static int run(String[] args, PrintStream out, PrintStream err) {
        String modsArg = "mods";
        boolean json = false;
        boolean apply = false;
        boolean gui = false;
        String keep = null;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--mods" -> {
                    if (i + 1 >= args.length) {
                        err.println("--mods needs a directory");
                        return 3;
                    }
                    modsArg = args[++i];
                }
                case "--json" -> json = true;
                case "--apply" -> apply = true;
                case "--gui" -> gui = true;
                case "--keep" -> {
                    if (i + 1 >= args.length) {
                        err.println("--keep needs a mod id");
                        return 3;
                    }
                    keep = args[++i];
                }
                case "--help", "-h" -> {
                    printUsage(out);
                    return 0;
                }
                default -> {
                    err.println("unknown argument: " + args[i]);
                    printUsage(err);
                    return 3;
                }
            }
        }

        Path modsDir = Paths.get(modsArg).toAbsolutePath().normalize();
        List<ModScan.FoundMod> mods = ModScan.scan(modsDir);
        List<ResolutionCheck.Conflict> conflicts = ResolutionCheck.check(mods);

        if (json) {
            out.println(toJson(modsDir, mods, conflicts));
        } else {
            printReport(out, modsDir, mods, conflicts);
        }

        if (conflicts.isEmpty()) {
            return 0;
        }

        if (gui && !java.awt.GraphicsEnvironment.isHeadless()) {
            String chosen = PreflightGui.choose(modsDir, conflicts);
            if (chosen != null) {
                keep = chosen;
                apply = true;
            }
        }

        if (keep != null && apply) {
            boolean resolved = applyChoice(modsDir, conflicts, keep, out, err);
            return resolved ? 2 : 1;
        }

        return 1;
    }

    static boolean applyChoice(Path modsDir, List<ResolutionCheck.Conflict> conflicts, String keep,
            PrintStream out, PrintStream err) {
        Path gameDir = modsDir.getParent() == null ? modsDir : modsDir.getParent();
        io.github.skydynamic.dontcrash.disable.ModDisabler disabler = new io.github.skydynamic.dontcrash.disable.ModDisabler(gameDir);

        List<ModScan.FoundMod> mods = ModScan.scan(modsDir);
        Map<String, Path> jars = new LinkedHashMap<>();
        for (ModScan.FoundMod mod : mods) {
            jars.put(mod.id(), mod.jar());
        }

        boolean changed = false;
        boolean choiceUnresolved = false;
        for (ResolutionCheck.Conflict conflict : conflicts) {
            if (!conflict.hasChoice()) {
                continue;
            }
            if (!conflict.choices().contains(keep)) {
                choiceUnresolved = true;
                continue;
            }
            String drop = conflict.choices().get(0).equals(keep)
                    ? conflict.choices().get(1)
                    : conflict.choices().get(0);

            Path jar = jars.get(drop);
            if (jar == null) {
                err.println("cannot locate the jar of " + drop);
                choiceUnresolved = true;
                continue;
            }
            boolean ok = disabler.disable(jar);
            out.println((ok ? "disabled " : "FAILED to disable ") + drop + " (" + jar.getFileName() + ")");
            changed |= ok;
            choiceUnresolved |= !ok;
        }

        for (ResolutionCheck.Conflict conflict : conflicts) {
            if (!conflict.hasChoice() && !jars.containsKey(conflict.otherId())) {
                out.println("warning: " + conflict.detail());
            }
        }

        if (choiceUnresolved) {
            out.println("some conflicts still need a decision; rerun with --keep <modId>");
        }
        return changed && !choiceUnresolved;
    }

    private static void printUsage(PrintStream out) {
        out.println("""
                DontCrash pre-flight conflict check
                  --mods <dir>     mods directory (default: ./mods)
                  --json           print machine readable output
                  --keep <modId>   mod to keep; its conflicting counterpart gets .disable added
                  --apply          actually rename the conflicting jars
                  --gui            ask interactively (Swing)
                Exit codes: 0 clean, 1 conflicts found, 2 resolved, 3 error""");
    }

    private static void printReport(PrintStream out, Path modsDir, List<ModScan.FoundMod> mods,
            List<ResolutionCheck.Conflict> conflicts) {
        out.println("modules: " + mods.size() + " in " + modsDir);
        if (conflicts.isEmpty()) {
            out.println("no conflicts detected");
            return;
        }
        out.println("conflicts: " + conflicts.size());
        for (ResolutionCheck.Conflict conflict : conflicts) {
            out.println("  [" + conflict.kind().name().toLowerCase() + "] " + conflict.detail());
            if (conflict.hasChoice()) {
                out.println("      choose one: --keep " + conflict.choices().get(0)
                        + "   or   --keep " + conflict.choices().get(1));
            }
        }
    }

    private static String toJson(Path modsDir, List<ModScan.FoundMod> mods,
            List<ResolutionCheck.Conflict> conflicts) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("modsDir", modsDir.toString());
        root.put("mods", mods.size());

        List<Object> conflictList = new ArrayList<>();
        for (ResolutionCheck.Conflict conflict : conflicts) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("kind", conflict.kind().name().toLowerCase());
            entry.put("mod", conflict.modId());
            entry.put("other", conflict.otherId());
            entry.put("detail", conflict.detail());
            entry.put("choices", new ArrayList<Object>(conflict.choices()));
            conflictList.add(entry);
        }
        root.put("conflicts", conflictList);
        return Json.write(root);
    }
}
