package io.github.skydynamic.dontcrash.console;

import java.io.PrintStream;
import java.util.List;

import io.github.skydynamic.dontcrash.preflight.ModScan;
import io.github.skydynamic.dontcrash.preflight.ResolutionCheck;

public final class ConsolePrompts {
    public enum CrashChoice {
        CONTINUE, STOP
    }

    private ConsolePrompts() {
    }

    public static String chooseBreak(ConsoleBuffer input, PrintStream out, ResolutionCheck.Conflict conflict,
            List<ModScan.FoundMod> active) {
        List<String> choices = conflict.choices();
        if (choices.size() < 2) {
            return null;
        }
        out.println("冲突: " + conflict.detail());
        String first = describe(active, choices.get(0));
        String second = describe(active, choices.get(1));
        out.println("  [1] " + first);
        out.println("  [2] " + second);
        while (true) {
            out.print("保留哪一个? 输入 1 或 2: ");
            out.flush();
            ConsoleBuffer.Line line = input.readLine(0);
            if (line.eof() || line.timedOut()) {
                out.println();
                out.println("没有收到选择，停止启动。");
                return null;
            }
            String answer = line.text().trim();
            if ("1".equals(answer)) {
                return choices.get(0);
            }
            if ("2".equals(answer)) {
                return choices.get(1);
            }
            out.println("请输入 1 或 2。");
        }
    }

    private static String describe(List<ModScan.FoundMod> active, String id) {
        for (ModScan.FoundMod mod : active) {
            if (mod.id().equals(id)) {
                return mod.name() + " (" + id + ") " + mod.version();
            }
        }
        return id;
    }

    public static CrashChoice askContinue(ConsoleBuffer input, PrintStream out, String phase, double seconds) {
        out.println("加载阶段 " + phase + " 遇到崩溃，已记录。");
        while (true) {
            out.print("继续启动服务器? [Y/n]，" + (int) Math.ceil(seconds) + " 秒后继续: ");
            out.flush();
            ConsoleBuffer.Line line = input.readLine((long) (seconds * 1000));
            if (line.timedOut()) {
                out.println();
                out.println("等待超时，继续启动。");
                return CrashChoice.CONTINUE;
            }
            if (line.eof()) {
                out.println();
                out.println("控制台没有输入，继续启动。");
                return CrashChoice.CONTINUE;
            }
            String answer = line.text().trim().toLowerCase(java.util.Locale.ROOT);
            if (answer.isEmpty() || answer.equals("y") || answer.equals("yes")) {
                return CrashChoice.CONTINUE;
            }
            if (answer.equals("n") || answer.equals("no")) {
                return CrashChoice.STOP;
            }
            out.println("请输入 y 或 n。");
        }
    }
}
