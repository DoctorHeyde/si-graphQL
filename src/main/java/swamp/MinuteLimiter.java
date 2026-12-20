package swamp;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;

// Each app instance keeps only the counters for the current minute.
class MinuteLimiter {
    private final Map<String, Integer> counts = new HashMap<>();
    private final int maximum;
    private final Clock clock;
    private long minute;

    MinuteLimiter(int maximum, Clock clock) {
        this.maximum = maximum;
        this.clock = clock;
    }

    synchronized boolean allow(String ip) {
        long now = clock.millis() / 60_000;
        if (now != minute) {
            counts.clear();
            minute = now;
        }
        int used = counts.getOrDefault(ip, 0);
        if (used >= maximum) {
            return false;
        }
        counts.put(ip, used + 1);
        return true;
    }
}
