package io.github.skydynamic.dontcrash.agent;

import java.awt.GraphicsEnvironment;
import java.util.List;

import javax.swing.JOptionPane;

import io.github.skydynamic.dontcrash.preflight.ModScan;
import io.github.skydynamic.dontcrash.preflight.ResolutionCheck;

final class SwingBreakPrompt {
    private SwingBreakPrompt() {
    }

    static String choose(ResolutionCheck.Conflict conflict, List<ModScan.FoundMod> active) {
        if (GraphicsEnvironment.isHeadless() || conflict.choices().size() < 2) {
            return null;
        }
        try {
            String[] options = {
                    "保留 " + describe(active, conflict.choices().get(0)),
                    "保留 " + describe(active, conflict.choices().get(1))
            };
            int picked = JOptionPane.showOptionDialog(null,
                    conflict.detail() + "\n\n选择一个保留，另一个会改名为 .disable。",
                    "DontCrash", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE,
                    null, options, options[0]);
            return picked == 0 ? conflict.choices().get(0)
                    : picked == 1 ? conflict.choices().get(1) : null;
        } catch (Throwable t) {
            AgentBridge.log("Client conflict dialog failed: " + t);
            return null;
        }
    }

    private static String describe(List<ModScan.FoundMod> active, String id) {
        for (ModScan.FoundMod mod : active) {
            if (mod.id().equals(id)) {
                return mod.name() + " (" + id + ")";
            }
        }
        return id;
    }
}
