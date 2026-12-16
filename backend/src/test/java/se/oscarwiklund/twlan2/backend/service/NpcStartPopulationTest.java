package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.OwnerType;
import se.oscarwiklund.twlan2.backend.domain.World;
import se.oscarwiklund.twlan2.backend.repo.VillageRepository;

import static org.junit.jupiter.api.Assertions.*;

// A new world gets its starting NPCs a few per sweep, then only the slow trickle.
@SpringBootTest
@Transactional
class NpcStartPopulationTest {

    @Autowired WorldService worlds;
    @Autowired NpcJoinService joins;
    @Autowired VillageRepository villages;

    private long npcs(World w) {
        return villages.findByWorldAndOwnerType(w, OwnerType.PLAYER).stream().filter(v -> v.getOwner().isNpc()).count();
    }

    @Test
    void aNewWorldIsFilledUpToItsStartCount() {
        World w = worlds.createWorld("start-population-test", 1);
        w.getSettings().put("npcStartCount", "7");
        joins.sweep();
        assertEquals(5, npcs(w));
        joins.sweep();
        assertTrue(npcs(w) >= 7 && npcs(w) <= 8, "topped up to 7, then maybe one by chance");
    }
}
