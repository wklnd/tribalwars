package se.oscarwiklund.twlan2.backend.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.core.AppenderBase;
import jakarta.annotation.PostConstruct;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// In-memory health numbers for the admin panel: recent tick durations and the last warnings/errors of the log.
// Lost on restart (the log files in ~/.local/state/twlan keep everything).
@Component
public class HealthMonitor {

    public static final int TICKS_KEPT = 300, LOGS_KEPT = 200;

    public record TickStats(int samples, long lastMs, long avgMs, long maxMs, int slow, long slowMs) {}
    public record LogLine(Instant at, String level, String logger, String message) {}

    private final Map<String, Deque<Long>> ticks = new ConcurrentHashMap<>();
    private final Deque<LogLine> logs = new ArrayDeque<>();

    @PostConstruct
    void attach() {
        if (!(LoggerFactory.getILoggerFactory() instanceof LoggerContext ctx)) return;
        AppenderBase<ILoggingEvent> appender = new AppenderBase<>() {
            @Override
            protected void append(ILoggingEvent e) {
                if (e.getLevel().isGreaterOrEqual(Level.WARN)) log(e);
            }
        };
        appender.setContext(ctx);
        appender.setName("health");
        appender.start();
        ctx.getLogger(Logger.ROOT_LOGGER_NAME).addAppender(appender);
    }

    public void tick(String kind, long ms) {
        Deque<Long> d = ticks.computeIfAbsent(kind, k -> new ArrayDeque<>());
        synchronized (d) {
            d.addLast(ms);
            if (d.size() > TICKS_KEPT) d.removeFirst();
        }
    }

    // slowMs: a tick at or above it counts as slow.
    public TickStats stats(String kind, long slowMs) {
        Deque<Long> d = ticks.get(kind);
        if (d == null) return new TickStats(0, 0, 0, 0, 0, slowMs);
        synchronized (d) {
            long sum = 0, max = 0;
            int slow = 0;
            for (long ms : d) {
                sum += ms;
                max = Math.max(max, ms);
                if (ms >= slowMs) slow++;
            }
            return new TickStats(d.size(), d.isEmpty() ? 0 : d.peekLast(), d.isEmpty() ? 0 : sum / d.size(), max, slow, slowMs);
        }
    }

    // Newest first.
    public synchronized List<LogLine> logs() {
        List<LogLine> out = new ArrayList<>(logs);
        java.util.Collections.reverse(out);
        return out;
    }

    public synchronized void clearLogs() { logs.clear(); }

    private synchronized void log(ILoggingEvent e) {
        String msg = e.getFormattedMessage();
        IThrowableProxy t = e.getThrowableProxy();
        if (t != null) msg += "\n" + t.getClassName() + ": " + t.getMessage();
        if (msg != null && msg.length() > 2000) msg = msg.substring(0, 2000) + "…";
        String name = e.getLoggerName();
        logs.addLast(new LogLine(Instant.ofEpochMilli(e.getTimeStamp()), e.getLevel().toString(),
                name.substring(name.lastIndexOf('.') + 1), msg));
        if (logs.size() > LOGS_KEPT) logs.removeFirst();
    }
}
