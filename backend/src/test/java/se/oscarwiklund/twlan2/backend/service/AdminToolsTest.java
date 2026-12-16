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
    @Autowired WorldRepository worldRepo;

    @Test
    void aBannedAccountIsLoggedOutAndCannotLogIn() {
        var boss = auth.register("boss" + System.nanoTime() % 100000, "secret12").account();
        boss.setAdmin(true);
        String name = "rogue" + System.nanoTime() % 100000;
        var rogue = auth.register(name, "secret12");
        rogue.account().setAdmin(false);
        admin.setBanned(rogue.account().getId(), true, boss);
        assertTrue(auth.resolve(rogue.token()).isEmpty());
        assertThrows(AuthService.AuthException.class, () -> auth.login(name, "secret12"));
        admin.setBanned(rogue.account().getId(), false, boss);
        assertNotNull(auth.login(name, "secret12").token());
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

    @Test
    void aNewRoundCopiesSpeedAndSettings() {
        World old = worlds.createWorld("round-one", 250);
        old.getSettings().put("npcStartCount", "3");
        var row = admin.copyWorld(old.getId(), "round-two");
        assertEquals("round-two", row.name());
        World fresh = worldRepo.findById(row.id()).orElseThrow();
        assertEquals(250, fresh.getSpeed());
        assertEquals("3", fresh.getSettings().get("npcStartCount"));
    }

    @Test
    void theVillageEditorKeepsResourcesInsideTheWarehouse() {
        World world = worlds.createWorld("cap-test", 1);
        var a = auth.register("capper" + System.nanoTime() % 100000, "secret12").account();
        Village v = worlds.joinWorld(world, a);
        var d = admin.updateVillage(v.getId(), new se.oscarwiklund.twlan2.backend.web.dto.AdminDto.VillageUpdate(null, 900000.0, 10.0, null, Map.of("WAREHOUSE", 1), null, null, null));
        assertEquals(se.oscarwiklund.twlan2.backend.domain.BuildingType.warehouseCapacity(1), (int) Math.round(d.wood()));
        assertEquals(10, (int) Math.round(d.clay()));
    }

    @Test
    void aMissingEnumFieldIsABadRequest() {
        var h = new se.oscarwiklund.twlan2.backend.web.ApiExceptionHandler();
        NullPointerException npe = assertThrows(NullPointerException.class, () -> UnitType.valueOf(null));
        assertEquals(400, h.handleNull(npe).getStatusCode().value());
        assertEquals(500, h.handleNull(new NullPointerException("ours")).getStatusCode().value());
    }
}
