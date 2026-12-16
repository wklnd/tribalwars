package se.oscarwiklund.twlan2.backend.web;

import org.springframework.web.bind.annotation.*;
import se.oscarwiklund.twlan2.backend.service.HealthMonitor;

import java.util.List;
import java.util.Map;

// Admin only (WebConfig's interceptor covers /api/admin/**).
@RestController
@RequestMapping("/api/admin/health")
public class AdminHealthController {

    public record Health(HealthMonitor.TickStats gameTick, HealthMonitor.TickStats npcTick, long memoryUsedBytes,
                         long memoryMaxBytes, List<HealthMonitor.LogLine> logs) {}

    private final HealthMonitor health;

    public AdminHealthController(HealthMonitor health) {
        this.health = health;
    }

    @GetMapping
    public Health get() {
        Runtime rt = Runtime.getRuntime();
        // a game tick runs every second, so one over a second delays everything; the NPC tick has a 2.5 s budget
        return new Health(health.stats("game", 1000), health.stats("npc", 2500),
                rt.totalMemory() - rt.freeMemory(), rt.maxMemory(), health.logs());
    }

    @DeleteMapping("/logs")
    public Map<String, Boolean> clearLogs() {
        health.clearLogs();
        return Map.of("cleared", true);
    }
}
