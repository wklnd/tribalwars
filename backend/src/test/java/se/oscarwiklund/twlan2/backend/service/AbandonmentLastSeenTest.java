package se.oscarwiklund.twlan2.backend.service;

import se.oscarwiklund.twlan2.backend.domain.ServerUptime;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.AccountRepository;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

// A player who stays logged in ("Stay logged in" keeps the token) is still playing: using the token counts as a visit,
// so the abandonment sweep leaves their villages alone. Only a token nobody uses lets them turn barbarian.
@SpringBootTest
@Transactional
class AbandonmentLastSeenTest {

    @Autowired AuthService auth;
    @Autowired WorldService worlds;
    @Autowired AccountRepository accounts;
    @Autowired AbandonmentService abandonment;
    @Autowired se.oscarwiklund.twlan2.backend.repo.ServerUptimeRepository uptime;
    @Autowired EntityManager em;

    private record Player(Account account, String token, Village village) {}

    private Player playerLastLoggedIn(World world, String name, Duration ago) {
        AuthService.Login login = auth.register(name + System.nanoTime() % 100000, "secret12");
        login.account().setAdmin(false); // (the first account ever registered is an admin)
        accounts.save(login.account());
        Village v = worlds.joinWorld(world, login.account());
        accounts.touchLastLogin(login.account().getId(), Instant.now().minus(ago));
        em.refresh(login.account());
        return new Player(login.account(), login.token(), v);
    }

    @Test
    void playingWithAKeptTokenKeepsTheVillages() {
        World world = worlds.createWorld("lastseen-test", 1);
        world.getSettings().put("leftVillagesGrow", "5000");
        Player playing = playerLastLoggedIn(world, "stays", Duration.ofDays(10));
        Player gone = playerLastLoggedIn(world, "gone", Duration.ofDays(10));

        assertTrue(auth.resolve(playing.token()).isPresent());
        em.refresh(playing.account());
        assertTrue(Duration.between(playing.account().getLastLoginAt(), Instant.now()).toSeconds() < 30);

        uptime.save(ServerUptime.ran(Instant.now().minus(30, java.time.temporal.ChronoUnit.DAYS), Instant.now())); // the server was up all along
        abandonment.sweep();
        em.flush(); // (refresh would otherwise throw the unflushed sweep away)
        em.refresh(playing.village());
        em.refresh(gone.village());
        assertEquals(OwnerType.PLAYER, playing.village().getOwnerType());
        assertEquals(playing.account().getId(), playing.village().getOwner().getId());
        assertEquals(OwnerType.BARBARIAN, gone.village().getOwnerType());
    }

    // The server was off for most of the 10 days: only the day it ran counts, so nobody is swept.
    @Test
    void downtimeDoesNotCountAsAbsence() {
        World world = worlds.createWorld("downtime-test", 1);
        world.getSettings().put("leftVillagesGrow", "5000");
        Player p = playerLastLoggedIn(world, "away", Duration.ofDays(10));
        uptime.deleteAll();
        uptime.save(ServerUptime.ran(Instant.now().minus(Duration.ofDays(10)), Instant.now().minus(Duration.ofDays(9))));

        abandonment.sweep();
        em.flush();
        em.refresh(p.village());
        assertEquals(OwnerType.PLAYER, p.village().getOwnerType());
    }

    @Test
    void adminsAreNeverSwept() {
        World world = worlds.createWorld("admin-sweep-test", 1);
        world.getSettings().put("leftVillagesGrow", "5000");
        Player p = playerLastLoggedIn(world, "boss", Duration.ofDays(10));
        p.account().setAdmin(true);
        accounts.save(p.account());
        uptime.save(ServerUptime.ran(Instant.now().minus(Duration.ofDays(30)), Instant.now()));

        abandonment.sweep();
        em.flush();
        em.refresh(p.village());
        assertEquals(OwnerType.PLAYER, p.village().getOwnerType());
    }
}
