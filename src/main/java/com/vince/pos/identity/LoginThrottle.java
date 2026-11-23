package com.vince.pos.identity;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class LoginThrottle {

    private static final int MAX_FAILURES = 5;
    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final Duration LOCK = Duration.ofMinutes(5);

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    public boolean isLocked(String username) {
        return isLocked(username, Instant.now());
    }

    public void recordFailure(String username) {
        recordFailure(username, Instant.now());
    }

    public void recordSuccess(String username) {
        entries.remove(key(username));
    }

    // The versions below take the time as a parameter so tests can control it
    boolean isLocked(String username, Instant now) {
        Entry entry = entries.get(key(username));
        return entry != null && entry.lockedUntil != null && entry.lockedUntil.isAfter(now);
    }

    void recordFailure(String username, Instant now) {
        entries.compute(key(username), (k, entry) -> {
            if (entry == null || entry.windowStart.plus(WINDOW).isBefore(now)) {
                entry = new Entry(now);   // start a fresh counting window
            }
            entry.failures++;
            if (entry.failures >= MAX_FAILURES) {
                entry.lockedUntil = now.plus(LOCK);
                entry.failures = 0;
                entry.windowStart = now;
            }
            return entry;
        });
    }

    private static String key(String username) {
        return username == null ? "" : username.trim().toLowerCase();
    }

    private static class Entry {
        Instant windowStart;
        int failures;
        Instant lockedUntil;

        Entry(Instant windowStart) {
            this.windowStart = windowStart;
        }
    }
}