package io.github.skydynamic.dontcrash.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

public final class TextWrap {
    private TextWrap() {
    }

    public static List<String> wrap(String text, int maxWidth, ToIntFunction<String> widthOf) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            lines.add("");
            return lines;
        }
        if (maxWidth <= 0) {
            lines.add(text);
            return lines;
        }

        StringBuilder current = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n') {
                lines.add(current.toString());
                current.setLength(0);
                continue;
            }
            current.append(c);
            if (widthOf.applyAsInt(current.toString()) > maxWidth) {
                current.setLength(current.length() - 1);
                if (!current.isEmpty()) {
                    lines.add(current.toString());
                    current.setLength(0);
                }
                current.append(c);
            }
        }
        if (!current.isEmpty()) {
            lines.add(current.toString());
        }
        return lines;
    }

    public static String ellipsize(String text, int maxWidth, ToIntFunction<String> widthOf) {
        if (widthOf.applyAsInt(text) <= maxWidth) {
            return text;
        }
        String suffix = "…";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            sb.append(text.charAt(i));
            if (widthOf.applyAsInt(sb + suffix) > maxWidth) {
                sb.setLength(Math.max(0, sb.length() - 1));
                break;
            }
        }
        return sb + suffix;
    }
}
