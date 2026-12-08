package com.attendance.security;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory brute-force guard: too many failed sign-ins for a user or address lock further attempts for a while. */
@Component
public class LoginThrottle {
    private static final int MAX_FAILURES = 5;
    private static final long WINDOW_MS = Duration.ofMinutes(15).toMillis();

    private record Entry(int failures, long firstFailureMs) {}

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();

    private static String key(String userId, String address) {
        return (userId == null ? "" : userId.trim().toLowerCase(Locale.ROOT)) + "|" + (address == null ? "" : address);
    }

    public boolean isBlocked(String userId, String address) {
        long now = System.currentTimeMillis();
        Entry e = entries.get(key(userId, address));
        if (e == null) return false;
        if (now - e.firstFailureMs() > WINDOW_MS) {
            entries.remove(key(userId, address));
            return false;
        }
        return e.failures() >= MAX_FAILURES;
    }

    public void recordFailure(String userId, String address) {
        long now = System.currentTimeMillis();
        if (entries.size() > 10_000) {
            entries.entrySet().removeIf(en -> now - en.getValue().firstFailureMs() > WINDOW_MS);
        }
        entries.merge(key(userId, address), new Entry(1, now),
                (old, ignored) -> now - old.firstFailureMs() > WINDOW_MS
                        ? new Entry(1, now) : new Entry(old.failures() + 1, old.firstFailureMs()));
    }

    public void recordSuccess(String userId, String address) {
        entries.remove(key(userId, address));
    }
}
