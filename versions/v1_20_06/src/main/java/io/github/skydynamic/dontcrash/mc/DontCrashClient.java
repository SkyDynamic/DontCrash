package io.github.skydynamic.dontcrash.mc;

import net.minecraft.client.MinecraftClient;

import io.github.skydynamic.dontcrash.early.Early;
import io.github.skydynamic.dontcrash.ui.TitleFlow;

public final class DontCrashClient {
    private DontCrashClient() {
    }

    public static void onTitleScreen() {
        try {
            TitleFlow.Decision decision = TitleFlow.next(Early.gameDir());
            switch (decision.kind()) {
                case REPORTS, STARTUP -> MinecraftClient.getInstance()
                        .setScreen(new DontCrashScreen(decision.reports()));
                case AGENT_NOTICE -> MinecraftClient.getInstance()
                        .setScreen(new AgentNoticeScreen(decision.argument()));
                default -> {
                }
            }
        } catch (Throwable t) {
            io.github.skydynamic.dontcrash.util.DcLog.error("Could not open a DontCrash screen", t);
        }
    }
}
