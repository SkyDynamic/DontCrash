package io.github.skydynamic.dontcrash.preflight;

import java.util.ArrayList;
import java.util.List;

public final class VersionPredicate {
    private VersionPredicate() {
    }

    public static boolean test(String version, String predicate) {
        if (version == null || predicate == null) {
            return true;
        }
        String trimmed = predicate.trim();
        if (trimmed.isEmpty() || trimmed.equals("*")) {
            return true;
        }

        Version candidate = Version.parse(version);
        if (candidate == null) {
            return true;
        }

        for (String alternative : trimmed.split("\\|\\|")) {
            String branch = alternative.trim();
            if (branch.isEmpty()) {
                continue;
            }
            boolean all = true;
            for (String term : branch.split("\\s+")) {
                if (term.isEmpty()) {
                    continue;
                }
                if (!evaluate(candidate, term)) {
                    all = false;
                    break;
                }
            }
            if (all) {
                return true;
            }
        }
        return false;
    }

    private static boolean evaluate(Version candidate, String term) {
        String op = "";
        String value = term;
        for (String candidateOp : new String[] {">=", "<=", ">", "<", "=", "~", "^"}) {
            if (term.startsWith(candidateOp)) {
                op = candidateOp;
                value = term.substring(candidateOp.length()).trim();
                break;
            }
        }

        if (value.contains("x") || value.contains("X") || value.contains("*")) {
            return matchesWildcard(candidate, value);
        }

        Version bound = Version.parse(value);
        if (bound == null) {
            return true; // unparseable: stay permissive
        }

        return switch (op) {
            case ">=" -> candidate.compareTo(bound) >= 0;
            case ">" -> candidate.compareTo(bound) > 0;
            case "<=" -> candidate.compareTo(bound) <= 0;
            case "<" -> candidate.compareTo(bound) < 0;
            case "~" -> candidate.samePrefix(bound, bound.components.size());
            case "^" -> candidate.major() == bound.major() && candidate.compareTo(bound) >= 0;
            default -> candidate.compareTo(bound) == 0 || candidate.samePrefix(bound, bound.components.size())
                    && candidate.components.size() == bound.components.size();
        };
    }

    private static boolean matchesWildcard(Version candidate, String value) {
        String[] parts = value.split("[.\\-+]");
        List<Integer> wanted = new ArrayList<>();
        for (String part : parts) {
            if (part.equalsIgnoreCase("x") || part.contains("*")) {
                break;
            }
            try {
                wanted.add(Integer.parseInt(part.replaceAll("[^0-9]", "")));
            } catch (NumberFormatException e) {
                return true;
            }
        }
        for (int i = 0; i < wanted.size(); i++) {
            if (i >= candidate.components.size() || !candidate.components.get(i).equals(wanted.get(i))) {
                return false;
            }
        }
        return true;
    }

    static final class Version implements Comparable<Version> {
        private final List<Integer> components = new ArrayList<>();

        static Version parse(String raw) {
            if (raw == null) {
                return null;
            }
            String release = raw.trim();
            int plus = release.indexOf('+');
            if (plus > 0) {
                release = release.substring(0, plus);
            }
            int dash = release.indexOf('-');
            if (dash > 0) {
                release = release.substring(0, dash);
            }

            Version version = new Version();
            for (String part : release.split("\\.")) {
                String digits = part.replaceAll("[^0-9].*$", "");
                if (digits.isEmpty()) {
                    break;
                }
                try {
                    version.components.add(Integer.parseInt(digits));
                } catch (NumberFormatException e) {
                    break;
                }
            }
            return version.components.isEmpty() ? null : version;
        }

        int major() {
            return components.isEmpty() ? 0 : components.get(0);
        }

        boolean samePrefix(Version other, int componentCount) {
            int limit = Math.min(componentCount, Math.min(components.size(), other.components.size()));
            if (limit <= 0) {
                return false;
            }
            for (int i = 0; i < limit; i++) {
                if (!components.get(i).equals(other.components.get(i))) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public int compareTo(Version other) {
            int length = Math.max(components.size(), other.components.size());
            for (int i = 0; i < length; i++) {
                int left = i < components.size() ? components.get(i) : 0;
                int right = i < other.components.size() ? other.components.get(i) : 0;
                if (left != right) {
                    return Integer.compare(left, right);
                }
            }
            return 0;
        }
    }
}
