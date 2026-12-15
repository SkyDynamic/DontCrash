package io.github.skydynamic.dontcrash.mc;

import net.minecraft.client.Minecraft;

import io.github.skydynamic.dontcrash.early.Early;
import io.github.skydynamic.dontcrash.ui.TitleFlow;

public final class DontCrashClient {
    private DontCrashClient() {
    }

    public static void onTitleScreen() {
        try {
            TitleFlow.Decision decision = TitleFlow.next(Early.gameDir());
            switch (decision.kind()) {
                case REPORTS, STARTUP -> Minecraft.getInstance()
                        .setScreenAndShow(new DontCrashScreen(decision.reports()));
                case AGENT_NOTICE -> Minecraft.getInstance()
                        .setScreenAndShow(new AgentNoticeScreen(decision.argument()));
                default -> {
                }
            }
        } catch (Throwable t) {
            io.github.skydynamic.dontcrash.util.DcLog.error("Could not open a DontCrash screen", t);
        }
    }
}
