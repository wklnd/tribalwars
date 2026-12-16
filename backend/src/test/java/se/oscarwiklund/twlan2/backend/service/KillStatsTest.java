package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.*;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

// "Opponents defeated" (the kills counter behind the ranking and profile) counts for the defender too.
@SpringBootTest
@Transactional
class KillStatsTest {

    @Autowired WorldService worlds;
    @Autowired AccountRepository accounts;
    @Autowired UnitStockRepository stocks;
    @Autowired MovementRepository movements;
    @Autowired AchievementCounterRepository counters;
    @Autowired TickService tick;
    @Autowired SupportService support;

    private Account account(String name) {
        Account a = new Account();
        a.setUsername(name + "-" + System.nanoTime());
        a.setPasswordHash("x");
        return accounts.save(a);
    }

    private long kills(Account a, World w) { return kills(a, w, "kills"); }

    private long kills(Account a, World w, String key) {
        return counters.findByAccountIdAndWorldIdAndCounterKey(a.getId(), w.getId(), key).map(AchievementCounter::getValue).orElse(0L);
    }

    @Test
    void theDefenderGetsTheAttackersItKilled() {
        World world = worlds.createWorld("kill-stats-test", 1);
        Account attacker = account("attacker");
        Account defender = account("defender");
        Village home = worlds.joinWorld(world, attacker);
        Village target = worlds.joinWorld(world, defender);
        stocks.deleteAll(stocks.findByVillage(target));
        UnitStock spears = new UnitStock();
        spears.setVillage(target);
        spears.setType(UnitType.SPEAR);
        spears.setCount(2000);
        stocks.save(spears);

        Movement attack = new Movement();
        attack.setOriginVillage(home);
        attack.setTargetVillage(target);
        attack.setType(MovementType.ATTACK);
        attack.getUnits().putAll(Map.of(UnitType.AXE, 100));
        attack.setDepartedAt(Instant.now().minusSeconds(600));
        attack.setArrivesAt(Instant.now().minusSeconds(1));
        movements.save(attack);
        tick.tick();

        assertEquals(100, kills(defender, world)); // the whole attack died at the wall
    }

    // Half the spears in the village were a supporter's: the supporter gets half the kills (ODS), the owner the rest (ODD).
    @Test
    void killsAreSharedWithSupportersByTheirTroops() {
        World world = worlds.createWorld("kill-share-test", 1);
        Account attacker = account("attacker"), defender = account("defender"), helper = account("helper");
        Village home = worlds.joinWorld(world, attacker);
        Village target = worlds.joinWorld(world, defender);
        Village helperHome = worlds.joinWorld(world, helper);
        stocks.deleteAll(stocks.findByVillage(target));
        UnitStock spears = new UnitStock();
        spears.setVillage(target);
        spears.setType(UnitType.SPEAR);
        spears.setCount(2000);
        stocks.save(spears);
        support.station(helperHome, target, Map.of(UnitType.SPEAR, 2000));

        Movement attack = new Movement();
        attack.setOriginVillage(home);
        attack.setTargetVillage(target);
        attack.setType(MovementType.ATTACK);
        attack.getUnits().putAll(Map.of(UnitType.AXE, 100));
        attack.setDepartedAt(Instant.now().minusSeconds(600));
        attack.setArrivesAt(Instant.now().minusSeconds(1));
        movements.save(attack);
        tick.tick();

        assertEquals(50, kills(defender, world, "kills_def"));
        assertEquals(50, kills(helper, world, "kills_sup"));
        assertEquals(50, kills(helper, world));
        assertEquals(kills(attacker, world), kills(attacker, world, "kills_att"));
    }
}
