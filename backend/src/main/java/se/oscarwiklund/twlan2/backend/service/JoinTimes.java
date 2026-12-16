package se.oscarwiklund.twlan2.backend.service;

import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;
import se.oscarwiklund.twlan2.backend.domain.WorldJoin;
import se.oscarwiklund.twlan2.backend.repo.WorldJoinRepository;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// world_join kept in memory: MovementService.underProtection is static and runs for every NPC target check.
// shortcut: static map shared by the one Spring context; make underProtection an instance method if that ever changes.
@Component
public class JoinTimes {

    private static final Map<String, Instant> JOINED = new ConcurrentHashMap<>();
    private final WorldJoinRepository joins;

    public JoinTimes(WorldJoinRepository joins) {
        this.joins = joins;
    }

    @PostConstruct
    void load() {
        for (WorldJoin j : joins.findAll()) JOINED.put(key(j.getAccountId(), j.getWorldId()), j.getJoinedAt());
    }

    public void joined(Long accountId, Long worldId, Instant at) {
        WorldJoin j = joins.findByAccountIdAndWorldId(accountId, worldId).orElseGet(() -> new WorldJoin(accountId, worldId, at));
        j.setJoinedAt(at);
        joins.save(j);
        JOINED.put(key(accountId, worldId), at);
    }

    // null: joined before join times were recorded.
    public static Instant of(Long accountId, Long worldId) {
        return accountId == null || worldId == null ? null : JOINED.get(key(accountId, worldId));
    }

    private static String key(Long accountId, Long worldId) { return accountId + ":" + worldId; }
}
