package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.AccountRepository;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class InventoryUseTest {

    @Autowired WorldService worlds;
    @Autowired AccountRepository accounts;
    @Autowired InventoryService inventory;
    @Autowired VillageService villageService;

    @Test
    void boostsOnceAndPackagesFillEveryVillage() {
        World world = worlds.createWorld("inventory-test", 1);
        Account a = new Account();
        a.setUsername("inv-" + System.nanoTime());
        a.setPasswordHash("x");
        accounts.save(a);
        Village v = worlds.joinWorld(world, a);
        int cap = villageService.warehouseCapacity(v);

        inventory.give(a, world, ItemType.BOOST_STORAGE, 2, "test");
        inventory.use(a, world, ItemType.BOOST_STORAGE, v.getId());
        assertTrue(ItemType.has(v, ItemType.BOOST_STORAGE));
        assertEquals(Math.round(cap * 1.25), villageService.warehouseCapacity(v));
        assertThrows(IllegalArgumentException.class, () -> inventory.use(a, world, ItemType.BOOST_STORAGE, v.getId()));

        v.setWood(0); v.setClay(0); v.setIron(0);
        inventory.give(a, world, ItemType.RES_10, 1, "test");
        inventory.use(a, world, ItemType.RES_10, v.getId());
        int expected = (int) (villageService.warehouseCapacity(v) * 0.10);
        assertEquals(expected, (int) v.getWood());
        assertThrows(IllegalArgumentException.class, () -> inventory.use(a, world, ItemType.RES_10, v.getId())); // used up
        assertEquals(1, inventory.list(a, world).stream().filter(i -> i.getCode().equals("BOOST_STORAGE")).findFirst().orElseThrow().getAmount());
    }
}
