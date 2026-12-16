package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.junit.jupiter.api.Assertions.*;

class HealthMonitorTest {

    @Test
    void tickStatsKeepTheLastSamples() {
        HealthMonitor h = new HealthMonitor();
        for (int i = 0; i < HealthMonitor.TICKS_KEPT + 10; i++) h.tick("game", 100);
        h.tick("game", 1500);
        HealthMonitor.TickStats s = h.stats("game", 1000);
        assertEquals(HealthMonitor.TICKS_KEPT, s.samples());
        assertEquals(1500, s.lastMs());
        assertEquals(1500, s.maxMs());
        assertEquals(1, s.slow());
        assertEquals(0, h.stats("npc", 1000).samples());
    }

    @Test
    void warningsAreCaughtNewestFirstAndInfoIsNot() {
        HealthMonitor h = new HealthMonitor();
        h.attach();
        var log = LoggerFactory.getLogger("x.y.HealthProbe");
        log.info("not kept");
        log.warn("first {}", 1);
        log.error("second", new IllegalStateException("boom"));
        var lines = h.logs().stream().filter(l -> l.logger().equals("HealthProbe")).toList();
        assertEquals(2, lines.size());
        assertEquals("ERROR", lines.get(0).level());
        assertTrue(lines.get(0).message().contains("IllegalStateException: boom"));
        assertEquals("first 1", lines.get(1).message());
    }
}
