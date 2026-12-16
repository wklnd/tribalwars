package se.oscarwiklund.twlan2.backend.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.repo.AuthSessionRepository;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class LoginSecurityTest {

    @Autowired AuthService auth;
    @Autowired AuthSessionRepository sessions;
    @Autowired EntityManager em;

    @Test
    void wrongPasswordsSlowDownTheNextTries() {
        String name = "guess" + System.nanoTime() % 100000;
        auth.register(name, "secret12");
        for (int i = 0; i < LoginThrottle.FREE; i++) {
            AuthService.AuthException e = assertThrows(AuthService.AuthException.class, () -> auth.login(name, "wrong"));
            assertTrue(e.getMessage().startsWith("Wrong"));
        }
        AuthService.AuthException blocked = assertThrows(AuthService.AuthException.class, () -> auth.login(name, "secret12"));
        assertTrue(blocked.getMessage().startsWith("Too many"), "even the right password waits");
        assertEquals(Duration.ofSeconds(30), LoginThrottle.delay(LoginThrottle.FREE));
        assertEquals(Duration.ofMinutes(15), LoginThrottle.delay(LoginThrottle.FREE + 9));
    }

    @Test
    void aLoginUnusedFor30DaysEnds() {
        String token = auth.register("idle" + System.nanoTime() % 100000, "secret12").token();
        assertTrue(auth.resolve(token).isPresent());
        sessions.touch(token, Instant.now().minus(Duration.ofDays(31)));
        em.clear();
        assertTrue(auth.resolve(token).isEmpty());
    }

    @Test
    void closedRegistrationRefusesNewAccounts() {
        var boss = auth.register("boss" + System.nanoTime() % 100000, "secret12").account();
        boss.setAdmin(true);
        auth.setRegistrationOpen(false);
        assertThrows(IllegalArgumentException.class, () -> auth.register("late" + System.nanoTime() % 100000, "secret12"));
        auth.setRegistrationOpen(true);
        assertNotNull(auth.register("ontime" + System.nanoTime() % 100000, "secret12").token());
    }
}
