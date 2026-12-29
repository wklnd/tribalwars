package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.Account;
import se.oscarwiklund.twlan2.backend.domain.World;
import se.oscarwiklund.twlan2.backend.repo.AccountRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;

// The number shown on Profile > Daily Bonus: chests that can be opened now.
@SpringBootTest
@Transactional
class DailyBonusBadgeTest {

    @Autowired WorldService worlds;
    @Autowired AccountRepository accounts;
    @Autowired InventoryService inventory;

    @Test
    void aNewCycleOffersTheFirstChestUntilItIsOpened() {
        World world = worlds.createWorld("daily-badge-test", 1);
        Account a = new Account();
        a.setUsername("daily-" + System.nanoTime());
        a.setPasswordHash("x");
        accounts.save(a);

        assertEquals(1, inventory.claimableChests(a, world)); // day 1 is unlocked
        inventory.open(a, world, 1);
        assertEquals(0, inventory.claimableChests(a, world));
        assertEquals(0, inventory.claimableChests(null, world));
    }
}
