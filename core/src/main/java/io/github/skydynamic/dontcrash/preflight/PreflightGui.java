package io.github.skydynamic.dontcrash.preflight;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextArea;

final class PreflightGui {
    private PreflightGui() {
    }

    static String choose(Path modsDir, List<ResolutionCheck.Conflict> conflicts) {
        try {
            StringBuilder text = new StringBuilder();
            Set<String> choices = new LinkedHashSet<>();
            for (ResolutionCheck.Conflict conflict : conflicts) {
                text.append(conflict.detail()).append('\n');
                choices.addAll(conflict.choices());
            }

            JTextArea area = new JTextArea(text.toString());
            area.setEditable(false);
            area.setLineWrap(true);
            area.setWrapStyleWord(true);
            area.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

            JComboBox<String> keep = new JComboBox<>(choices.toArray(new String[0]));

            JPanel panel = new JPanel(new BorderLayout(0, 8));
            panel.add(new JLabel("检测到启动期冲突，选择要保留的 mod（其余文件名会加上 .disable）:"),
                    BorderLayout.NORTH);
            panel.add(area, BorderLayout.CENTER);
            JPanel bottom = new JPanel(new GridLayout(2, 1, 0, 4));
            bottom.add(new JLabel("保留:"));
            bottom.add(keep);
            panel.add(bottom, BorderLayout.SOUTH);

            int result = JOptionPane.showConfirmDialog(null, panel, "DontCrash 启动前冲突检查",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
            if (result != JOptionPane.OK_OPTION) {
                return null;
            }
            Object selected = keep.getSelectedItem();
            return selected == null ? null : selected.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }
}
