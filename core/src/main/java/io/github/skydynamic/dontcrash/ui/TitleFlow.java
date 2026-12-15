package io.github.skydynamic.dontcrash.ui;

import java.nio.file.Path;
import java.util.List;

import io.github.skydynamic.dontcrash.config.RuntimeState;
import io.github.skydynamic.dontcrash.early.Early;
import io.github.skydynamic.dontcrash.report.Report;
import io.github.skydynamic.dontcrash.report.Reporting;
import io.github.skydynamic.dontcrash.util.DcLog;

public final class TitleFlow {
    public enum Kind {
        NONE, REPORTS, STARTUP, AGENT_NOTICE
    }

    public record Decision(Kind kind, List<Report> reports, String argument) {
        static Decision none() {
            return new Decision(Kind.NONE, List.of(), null);
        }
    }

    private static boolean reportsShown;
    private static boolean startupShown;
    private static boolean noticeHandled;

    private TitleFlow() {
    }

    public static synchronized Decision next(Path gameDir) {
        if (gameDir == null) {
            return Decision.none();
        }
        try {
            if (!reportsShown) {
                List<Report> reports = Reporting.refresh(gameDir, 50);
                if (!reports.isEmpty()) {
                    reportsShown = true;
                    startupShown = true;
                    DcLog.info("Opening report screen with " + reports.size() + " report(s)");
                    return new Decision(Kind.REPORTS, reports, null);
                }
            }
            if (!startupShown) {
                startupShown = true;
                if (!RuntimeState.load(gameDir).startupActions().isEmpty()) {
                    DcLog.info("Opening startup action screen");
                    return new Decision(Kind.STARTUP, List.of(), null);
                }
            }
            if (!noticeHandled) {
                noticeHandled = true;
                if (!Early.agentActive() && !RuntimeState.load(gameDir).agentNoticeShown()) {
                    RuntimeState.markAgentNoticeShown(gameDir);
                    DcLog.info("Showing agent notice");
                    return new Decision(Kind.AGENT_NOTICE, List.of(), Early.agentArgument());
                }
            }
        } catch (Throwable t) {
            DcLog.error("Could not decide which DontCrash screen to open", t);
        }
        return Decision.none();
    }
}
