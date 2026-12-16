package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.*;

import static org.junit.jupiter.api.Assertions.*;

// Noble claims are shared within a tribe and block a second claim there; strangers neither see nor are blocked by them.
@SpringBootTest
@Transactional
class ClaimTest {

    @Autowired WorldService worlds;
    @Autowired AccountRepository accounts;
    @Autowired ClaimService claims;
    @Autowired TribeService tribes;
    @Autowired ConquestService conquest;

    private Account account(String name) {
        Account a = new Account();
        a.setUsername(name + System.nanoTime() % 100000);
        a.setPasswordHash("x");
        return accounts.save(a);
    }

    @Test
    void tribeMatesShareClaims() {
        World world = worlds.createWorld("claim-test", 1);
        Account me = account("duke"), mate = account("mate"), stranger = account("other"), victim = account("victim");
        worlds.joinWorld(world, me);
        worlds.joinWorld(world, mate);
        worlds.joinWorld(world, stranger);
        Village target = worlds.joinWorld(world, victim);
        Tribe t = tribes.found(me, world, "Claimers", "CLM");
        tribes.join(mate, world, t);

        assertTrue(claims.claim(me, world, target.getId()).get(0).mine());
        assertEquals(1, claims.visible(mate, world).size());
        assertFalse(claims.visible(mate, world).get(0).mine());
        assertThrows(IllegalArgumentException.class, () -> claims.claim(mate, world, target.getId()));
        assertTrue(claims.visible(stranger, world).isEmpty());
        assertEquals(1, claims.claim(stranger, world, target.getId()).size());

        claims.unclaim(me, world, target.getId());
        assertTrue(claims.visible(mate, world).isEmpty());
        claims.claim(mate, world, target.getId());
        conquest.conquer(target, mate);
        assertTrue(claims.visible(mate, world).isEmpty());
        assertTrue(claims.visible(stranger, world).isEmpty());
    }
}
