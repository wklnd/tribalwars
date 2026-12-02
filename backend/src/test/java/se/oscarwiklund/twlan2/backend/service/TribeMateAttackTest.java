package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// Attacking an NPC of your own tribe: warning, kick; and what a landed attack does to NPC hostility.
@SpringBootTest
@Transactional
class TribeMateAttackTest {

    @Autowired WorldService worlds;
    @Autowired AccountRepository accounts;
    @Autowired VillageRepository villages;
    @Autowired UnitStockRepository stocks;
    @Autowired MovementRepository movements;
    @Autowired MovementService movementService;
    @Autowired TickService tick;
    @Autowired TribeService tribes;
    @Autowired se.oscarwiklund.twlan2.backend.service.npc.NpcHostilityService hostility;
    @Autowired se.oscarwiklund.twlan2.backend.service.npc.NpcProfiles profiles;
    @Autowired MailParticipantRepository mailParticipants;
    @Autowired MailThreadRepository mailThreads;

    World world;
    Account human, npc, mate;
    Village humanHome, npcHome, mateHome;

    @BeforeEach
    void setUp() {
        world = worlds.createWorld("attack-war-test", 1);
        world.getSettings().put("beginnerProtection", "0");
        human = account("human", false);
        npc = account("npc", true);
        mate = account("mate", true);
        humanHome = village(human, 100, 100);
        npcHome = village(npc, 103, 100);
        mateHome = village(mate, 106, 100);
        stock(humanHome, UnitType.SCOUT, 10);
        stock(humanHome, UnitType.AXE, 100);
        stock(npcHome, UnitType.SCOUT, 10);
        tribes.join(mate, world, tribes.found(npc, world, "Npc Tribe", "NT"));
    }

    private Account account(String name, boolean isNpc) {
        Account a = new Account();
        a.setUsername(name + "-" + System.nanoTime());
        a.setPasswordHash("x");
        a.setNpc(isNpc);
        return accounts.save(a);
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

    private void stock(Village v, UnitType type, int n) {
        UnitStock s = new UnitStock();
        s.setVillage(v);
        s.setType(type);
        s.setCount(n);
        stocks.save(s);
    }

    private List<String> mailSubjects(Account a) {
        return mailParticipants.findByAccountId(a.getId()).stream()
                .map(p -> mailThreads.findById(p.getThreadId()).orElseThrow().getSubject()).toList();
    }

    @Test
    void aLandedAttackMakesTheNpcAndItsLoyalMatesHostile() {
        profiles.update(npc, "RAIDER", null);
        profiles.update(mate, "CONQUEROR", null);
        Movement m = movementService.sendAttack(humanHome, npcHome, Map.of(UnitType.AXE, 10));
        assertEquals(0, hostility.of(world, npc, human)); // nothing until it lands
        m.setArrivesAt(Instant.now().minusSeconds(1));
        tick.tick();
        assertTrue(hostility.of(world, npc, human) > 0);
        assertTrue(hostility.of(world, mate, human) > 0);
    }

    @Test
    void anNpcRuledTribeWarnsOnceThenKicks() {
        Tribe nt = tribes.tribeOf(npc, world).orElseThrow();
        tribes.join(human, world, nt);
        movementService.sendAttack(humanHome, mateHome, Map.of(UnitType.SCOUT, 1));
        assertTrue(tribes.sameTribe(human, npc, world)); // only warned
        assertTrue(mailSubjects(human).contains("Warning"));

        movementService.sendAttack(humanHome, mateHome, Map.of(UnitType.SCOUT, 1));
        assertTrue(tribes.tribeOf(human, world).isEmpty()); // kicked
        assertTrue(mailSubjects(human).contains("Kicked"));
    }

    @Test
    void inAPlayerRuledTribeTheAttackedNpcLeaves() {
        Account other = account("loner", true);
        Village otherHome = village(other, 109, 100);
        Tribe mine = tribes.found(human, world, "Mine", "MI");
        tribes.join(other, world, mine);
        movementService.sendAttack(humanHome, otherHome, Map.of(UnitType.SCOUT, 1));
        assertTrue(tribes.tribeOf(other, world).isEmpty());
    }
}
