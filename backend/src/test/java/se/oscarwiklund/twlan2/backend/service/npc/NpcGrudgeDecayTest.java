package se.oscarwiklund.twlan2.backend.service.npc;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NpcGrudgeDecayTest {

    @Test
    void aGrudgeHalvesOncePerHalfLifeInWorldHours() {
        Instant now = Instant.now();
        assertEquals(2.0, NpcIntelService.decayed(4, now.minus(Duration.ofHours(168)), 1, 168, now), 1e-6);
        assertEquals(1.0, NpcIntelService.decayed(4, now.minus(Duration.ofHours(168)), 1, 84, now), 1e-6);
        // speed 2: a real week is two world weeks
        assertEquals(1.0, NpcIntelService.decayed(4, now.minus(Duration.ofHours(168)), 2, 168, now), 1e-6);
    }
}
