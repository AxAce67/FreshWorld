package sh.aki.freshworld.reset;

import java.util.List;
import java.util.OptionalLong;

/** One countdown per world set. A restart must not replay missed warnings. */
final class ResetWarnings {
    private long last = Long.MAX_VALUE;
    private boolean first = true;

    void reset() {
        last = Long.MAX_VALUE;
        first = true;
    }

    OptionalLong poll(long remainingMillis, List<Long> thresholds) {
        long due = Long.MAX_VALUE;
        for (long seconds : thresholds) {
            if (remainingMillis <= seconds * 1000) due = seconds;
        }
        boolean justStarted = first;
        first = false;
        if (due >= last) return OptionalLong.empty();
        last = due;
        if (due * 1000 - remainingMillis < 5000) return OptionalLong.of(due);
        return justStarted ? OptionalLong.empty() : OptionalLong.of(Math.round(remainingMillis / 1000.0));
    }
}
