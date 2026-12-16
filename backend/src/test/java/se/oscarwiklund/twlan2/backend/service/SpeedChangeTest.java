package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.*;
import se.oscarwiklund.twlan2.backend.web.dto.AdminDto;

import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// Doubling a world's speed halves what is left of every march and build; what was produced so far stays.
@SpringBootTest
@Transactional
class SpeedChangeTest {

    @Autowired WorldService worlds;
    @Autowired AdminService admin;
    @Autowired AccountRepository accounts;
    @Autowired MovementRepository movements;
    @Autowired BuildQueueItemRepository builds;
    @Autowired VillageRepository villages;
    @Autowired EntityManager em;

    @Test
    void doublingTheSpeedHalvesTheRemainingTime() {
        World world = worlds.createWorld("speed-change", 1);
        Account a = new Account();
        a.setUsername("speedy" + System.nanoTime() % 100000);
        a.setPasswordHash("x");
        accounts.save(a);
        Village home = worlds.joinWorld(world, a);
        Village other = worlds.joinWorld(world, accounts.save(withName("slow")));
        Instant now = Instant.now();
        Movement m = new Movement();
        m.setOriginVillage(home);
        m.setTargetVillage(other);
        m.setType(MovementType.SUPPORT);
        m.getUnits().putAll(Map.of(UnitType.SPEAR, 1));
        m.setDepartedAt(now.minusSeconds(600));
        m.setArrivesAt(now.plusSeconds(3600));
        movements.save(m);
        BuildQueueItem b = new BuildQueueItem();
        b.setVillage(home);
        b.setType(BuildingType.FARM);
        b.setTargetLevel(2);
        b.setStartedAt(now.minusSeconds(100));
        b.setCompletesAt(now.plusSeconds(1000));
        builds.save(b);
        home.setResourcesSettledAt(now.minusSeconds(3600));
        villages.save(home);

        admin.updateWorld(world.getId(), new AdminDto.WorldRequest(null, 2.0, null, null, null));
        em.flush();
        em.clear();

        Movement after = movements.findById(m.getId()).orElseThrow();
        long left = Duration.between(Instant.now(), after.getArrivesAt()).getSeconds();
        assertTrue(left > 1790 && left <= 1800, "left " + left);
        BuildQueueItem bAfter = builds.findById(b.getId()).orElseThrow();
        long bLeft = Duration.between(Instant.now(), bAfter.getCompletesAt()).getSeconds();
        assertTrue(bLeft > 490 && bLeft <= 500, "build left " + bLeft);
        Village h = villages.findById(home.getId()).orElseThrow();
        assertTrue(Duration.between(h.getResourcesSettledAt(), Instant.now()).getSeconds() < 30); // settled at the old speed
        assertEquals(2.0, h.getWorld().getSpeed());
    }

    private static Account withName(String n) {
        Account a = new Account();
        a.setUsername(n + System.nanoTime() % 100000);
        a.setPasswordHash("x");
        return a;
    }
}
