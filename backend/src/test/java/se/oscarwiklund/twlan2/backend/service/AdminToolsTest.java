package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.*;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class AdminToolsTest {

    @Autowired AuthService auth;
    @Autowired AdminService admin;
    @Autowired WorldService worlds;
    @Autowired AccountRepository accounts;
    @Autowired UnitStockRepository stocks;
    @Autowired MovementService movements;
    @Autowired MovementRepository movementRepo;

    @Test
    void aBannedAccountIsLoggedOutAndCannotLogIn() {
        var boss = auth.register("boss" + System.nanoTime() % 100000, "secret1").account();
        boss.setAdmin(true);
        String name = "rogue" + System.nanoTime() % 100000;
        var rogue = auth.register(name, "secret1");
        rogue.account().setAdmin(false);
        admin.setBanned(rogue.account().getId(), true, boss);
        assertTrue(auth.resolve(rogue.token()).isEmpty());
        assertThrows(AuthService.AuthException.class, () -> auth.login(name, "secret1"));
        admin.setBanned(rogue.account().getId(), false, boss);
        assertNotNull(auth.login(name, "secret1").token());
        assertThrows(IllegalArgumentException.class, () -> admin.setBanned(boss.getId(), true, boss));
    }

    @Test
    void anAdminTurnsAnAttackBack() {
        World world = worlds.createWorld("recall-test", 1);
        world.getSettings().put("beginnerProtection", "0");
        Account a = new Account(), b = new Account();
        a.setUsername("ra" + System.nanoTime());
        a.setPasswordHash("x");
        b.setUsername("rb" + System.nanoTime());
        b.setPasswordHash("x");
        Village from = worlds.joinWorld(world, accounts.save(a)), to = worlds.joinWorld(world, accounts.save(b));
        UnitStock s = new UnitStock();
        s.setVillage(from);
        s.setType(UnitType.AXE);
        s.setCount(10);
        stocks.save(s);
        Movement m = movements.sendAttack(from, to, Map.of(UnitType.AXE, 5));
        assertEquals(1, movements.adminList(world.getId()).size());
        movements.adminRecall(m.getId());
        var left = movements.adminList(world.getId());
        assertEquals(1, left.size());
        assertEquals("RETURN", left.get(0).type());
    }
}
