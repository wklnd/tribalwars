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
class VacationTest {

    @Autowired WorldService worlds;
    @Autowired AccountRepository accounts;
    @Autowired UnitStockRepository stocks;
    @Autowired MovementService movementService;
    @Autowired VacationService vacation;

    private Account account(String name) {
        Account a = new Account();
        a.setUsername(name + "-" + System.nanoTime());
        a.setPasswordHash("x");
        return accounts.save(a);
    }

    private void axes(Village v) {
        UnitStock s = new UnitStock();
        s.setVillage(v);
        s.setType(UnitType.AXE);
        s.setCount(10);
        stocks.save(s);
    }

    @Test
    void onVacationNobodyAttacksAndItSendsNothing() {
        World world = worlds.createWorld("vacation-test", 1);
        world.getSettings().put("beginnerProtection", "0");
        Account away = account("away"), other = account("other");
        Village awayV = worlds.joinWorld(world, away), otherV = worlds.joinWorld(world, other);
        axes(awayV);
        axes(otherV);

        assertNotNull(vacation.set(away, true));
        assertTrue(MovementService.underProtection(awayV));
        assertThrows(MovementService.MovementException.class, () -> movementService.sendAttack(otherV, awayV, Map.of(UnitType.AXE, 1)));
        assertThrows(MovementService.MovementException.class, () -> movementService.sendAttack(awayV, otherV, Map.of(UnitType.AXE, 1)));

        assertNull(vacation.set(away, false));
        assertNotNull(movementService.sendAttack(otherV, awayV, Map.of(UnitType.AXE, 1)));
        assertThrows(IllegalArgumentException.class, () -> vacation.set(away, true), "not while attacks are on the way");
    }
}
