package se.oscarwiklund.twlan2.backend.service;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Slows down password guessing per user name: after FREE failed logins in a row each further try waits 30 s,
// doubling up to 15 min. A blocked try costs no password hash. In memory only (a restart forgets).
@Component
public class LoginThrottle {

    static final int FREE = 5;
    private static final Duration FIRST = Duration.ofSeconds(30), MAX = Duration.ofMinutes(15);

    private record Failures(int count, Instant last) {}

    private final Map<String, Failures> failures = new ConcurrentHashMap<>();

    // Seconds until the next try is allowed, 0 = now.
    public long waitSeconds(String name, Instant now) {
        Failures f = failures.get(key(name));
        if (f == null || f.count() < FREE) return 0;
        Instant until = f.last().plus(delay(f.count()));
        return now.isBefore(until) ? Duration.between(now, until).toSeconds() + 1 : 0;
    }

    public void failed(String name, Instant now) {
        if (failures.size() > 10_000) failures.values().removeIf(f -> f.last().isBefore(now.minus(MAX)));
        failures.merge(key(name), new Failures(1, now), (a, b) -> new Failures(a.count() + 1, now));
    }

    public void succeeded(String name) { failures.remove(key(name)); }

    static Duration delay(int count) {
        int steps = Math.min(count - FREE, 10);
        Duration d = FIRST.multipliedBy(1L << steps);
        return d.compareTo(MAX) > 0 ? MAX : d;
    }

    private static String key(String name) { return name == null ? "" : name.trim().toLowerCase(); }
}
