package sh.aki.freshworld.config;

import java.util.Locale;

/** Lengths of time in the config: {@code 45s}, {@code 30m}, {@code 2h} or {@code 1d}. */
public final class Durations {

    private Durations() {
    }

    /** Seconds. @throws IllegalArgumentException for anything else */
    public static long parse(String raw) {
        String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        long factor = s.length() < 2 ? 0 : switch (s.charAt(s.length() - 1)) {
            case 's' -> 1;
            case 'm' -> 60;
            case 'h' -> 3600;
            case 'd' -> 86400;
            default -> 0;
        };
        if (factor == 0 || !s.matches("\\d{1,7}[smhd]")) {
            throw new IllegalArgumentException("not a length of time like 30s, 10m, 2h or 1d: " + raw);
        }
        return Long.parseLong(s.substring(0, s.length() - 1)) * factor;
    }
}
