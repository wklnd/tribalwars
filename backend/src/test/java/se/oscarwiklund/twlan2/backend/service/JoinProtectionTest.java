package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.Account;
import se.oscarwiklund.twlan2.backend.domain.Village;
import se.oscarwiklund.twlan2.backend.domain.World;
import se.oscarwiklund.twlan2.backend.repo.AccountRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.*;

// An old account that joins a new world is protected there from its join, not from when the account was made.
@SpringBootTest
@Transactional
class JoinProtectionTest {

    @Autowired WorldService worlds;
    @Autowired AccountRepository accounts;

    @Test
    void protectionCountsFromJoiningTheWorld() {
        Account a = new Account();
        a.setUsername("veteran-" + System.nanoTime());
        a.setPasswordHash("x");
        a.setCreatedAt(Instant.now().minus(30, ChronoUnit.DAYS));
        a = accounts.save(a);
        World w = worlds.createWorld("join-protection-test", 1);
        Village v = worlds.joinWorld(w, a);
        assertTrue(MovementService.underProtection(v));
    }
}
