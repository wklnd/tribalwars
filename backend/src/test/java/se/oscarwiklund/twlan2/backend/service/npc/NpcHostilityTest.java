package se.oscarwiklund.twlan2.backend.service.npc;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.AccountRepository;
import se.oscarwiklund.twlan2.backend.repo.MovementRepository;
import se.oscarwiklund.twlan2.backend.repo.VillageRepository;
import se.oscarwiklund.twlan2.backend.service.WorldPoints;
import se.oscarwiklund.twlan2.backend.service.TribeService;
import se.oscarwiklund.twlan2.backend.service.WorldService;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class NpcHostilityTest {

    @Autowired WorldService worlds;
    @Autowired AccountRepository accounts;
    @Autowired NpcHostilityService hostility;
    @Autowired NpcProfiles profiles;
    @Autowired TribeService tribes;
    @Autowired VillageRepository villages;
    @Autowired MovementRepository movements;
    @Autowired WorldPoints worldPoints;

    World world;
    Account human;

    @BeforeEach
    void setUp() {
        world = worlds.createWorld("hostility-test", 1);
        world.getSettings().put("beginnerProtection", "0");
        human = account("human", false);
    }

    private Account account(String name, boolean npc) {
        Account a = new Account();
        a.setUsername(name + "-" + System.nanoTime());
        a.setPasswordHash("x");
        a.setNpc(npc);
        return accounts.save(a);
    }

    private Account npc(NpcArchetype archetype) {
        Account a = account(archetype.name().toLowerCase(), true);
        profiles.update(a, archetype.name(), null);
        worlds.joinWorld(world, a);
        return a;
    }

    @Test
    void itHalvesOncePerHalfLifeInWorldHours() {
        Instant now = Instant.now();
        assertEquals(2.0, NpcHostilityService.decayed(4, now.minus(Duration.ofHours(168)), 1, 168, now), 1e-6);
        assertEquals(1.0, NpcHostilityService.decayed(4, now.minus(Duration.ofHours(168)), 1, 84, now), 1e-6);
        assertEquals(1.0, NpcHostilityService.decayed(4, now.minus(Duration.ofHours(168)), 2, 168, now), 1e-6); // speed 2
    }

    @Test
    void onlyNpcsHoldItAndItStaysWithinItsBounds() {
        Account npc = npc(NpcArchetype.RAIDER);
        assertEquals(0, hostility.raise(world, human, npc, 3));
        assertEquals(NpcHostilityService.MAX, hostility.raise(world, npc, human, 50));
        assertEquals(0, hostility.raise(world, npc, human, -50));
    }

    @Test
    void aRaiderHitsBackHarderThanATurtleAndLoyalMatesJoinIn() {
        Account raider = npc(NpcArchetype.RAIDER), turtle = npc(NpcArchetype.TURTLE), mate = npc(NpcArchetype.CONQUEROR);
        tribes.join(mate, world, tribes.found(raider, world, "Band", "BD"));
        hostility.onBattle(world, human, raider, false, true, false, 0, 0);
        hostility.onBattle(world, human, turtle, false, true, false, 0, 0);
        double r = hostility.of(world, raider, human), t = hostility.of(world, turtle, human), m = hostility.of(world, mate, human);
        assertTrue(r > t && t > 0, r + " vs " + t);
        assertTrue(m > 0 && m < NpcHostilityService.BEATEN, "mate " + m);
    }

    @Test
    void aBeatingCalmsACautiousNpcButAngersAStubbornOne() {
        Account trader = npc(NpcArchetype.TRADER), conqueror = npc(NpcArchetype.CONQUEROR);
        hostility.raise(world, trader, human, 3);
        hostility.raise(world, conqueror, human, 3);
        hostility.onBattle(world, trader, human, false, false, false, 1, 0); // both lost their whole army
        hostility.onBattle(world, conqueror, human, false, false, false, 1, 0);
        assertTrue(hostility.of(world, trader, human) < 3);
        assertTrue(hostility.of(world, conqueror, human) > 3);
    }

    @Test
    void itDoesNotFadeWhileTheTargetIsProtected() {
        Account npc = npc(NpcArchetype.RAIDER);
        hostility.raise(world, npc, human, 4);
        hostility.settle(world, Set.of(human.getId()));
        assertEquals(4, hostility.of(world, npc, human), 1e-3);
    }

    private Village village(Account owner, int x, int y) {
        Village v = new Village();
        v.setName(owner.getUsername());
        v.setWorld(world);
        v.setOwner(owner);
        v.setOwnerType(OwnerType.PLAYER);
        v.setX(x);
        v.setY(y);
        v.setResourcesSettledAt(Instant.now());
        return villages.save(v);
    }

    private Instant clock = Instant.now();

    // a tick now, and one `hours` later
    private void tickHours(double hours) {
        WorldView view = WorldView.build(world, villages, movements, tribes, worldPoints);
        clock = clock.plusSeconds(3600);
        hostility.tick(view, clock);
        clock = clock.plusMillis((long) (hours * 3_600_000));
        hostility.tick(view, clock);
    }

    @Test
    void neighboursProvokeTerritorialNpcsUpToTheirCap() {
        Account conqueror = account("conq", true), balanced = account("bal", true), farmer = account("farm", true);
        profiles.update(conqueror, "CONQUEROR", null);
        profiles.update(balanced, "BALANCED", null);
        profiles.update(farmer, "FARMER", null);
        village(human, 500, 500);
        village(conqueror, 505, 500);
        village(balanced, 500, 505);
        village(farmer, 495, 500);
        village(account("far", false), 600, 600);
        tickHours(200);
        assertTrue(hostility.of(world, conqueror, human) >= NpcHostilityService.CONQUER, "conqueror wants the land");
        assertEquals(1.5, hostility.of(world, balanced, human), 0.01); // only watches
        assertEquals(0, hostility.of(world, farmer, human));
    }

    @Test
    void protectedNeighboursAndPactsDoNotProvoke() {
        world.getSettings().put("beginnerProtection", "100000");
        Account conqueror = account("conq", true);
        profiles.update(conqueror, "CONQUEROR", null);
        village(human, 500, 500);
        village(conqueror, 505, 500);
        tickHours(50);
        assertEquals(0, hostility.of(world, conqueror, human));

        world.getSettings().put("beginnerProtection", "0");
        Tribe theirs = tribes.found(conqueror, world, "Land", "LA");
        Tribe mine = tribes.found(human, world, "Mine", "MI");
        tribes.addRelation(conqueror, world, mine.getTag(), "NAP");
        tickHours(50);
        assertEquals(0, hostility.of(world, conqueror, human));
        assertNotNull(theirs);
    }

    @Test
    void anNpcTribeMarksAHatedPlayersTribeEnemy() {
        Account npc = account("npc", true);
        profiles.update(npc, "TURTLE", null);
        village(npc, 500, 500);
        village(human, 520, 520);
        Tribe theirs = tribes.found(npc, world, "Wall", "WA");
        Tribe mine = tribes.found(human, world, "Mine", "MI");
        hostility.raise(world, npc, human, 4);
        tickHours(0.1);
        assertEquals(TribeRelation.Kind.ENEMY, tribes.relationOf(theirs.getId(), mine.getId()));
        hostility.raise(world, npc, human, -4);
        tickHours(0.1);
        assertNull(tribes.relationOf(theirs.getId(), mine.getId()));
    }
}
