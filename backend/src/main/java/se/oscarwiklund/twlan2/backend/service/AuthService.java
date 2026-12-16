package se.oscarwiklund.twlan2.backend.service;

import se.oscarwiklund.twlan2.backend.domain.Account;
import se.oscarwiklund.twlan2.backend.domain.AuthSession;
import se.oscarwiklund.twlan2.backend.domain.AccountPrefs;
import se.oscarwiklund.twlan2.backend.repo.AccountPrefsRepository;
import se.oscarwiklund.twlan2.backend.repo.AccountRepository;
import se.oscarwiklund.twlan2.backend.repo.AuthSessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class AuthService {

    public static class AuthException extends RuntimeException {
        public AuthException(String message) { super(message); }
    }

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_.-]{4,50}");
    // Account used by the fidelity tools in frontend/tools; it never inherits the pre-accounts save.
    private static final String DEV_ACCOUNT = "devtool";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AccountRepository accounts;
    private final AuthSessionRepository sessions;
    private final WorldService worldService;
    private final TransactionTemplate touchTx;
    private final AccountPrefsRepository prefs;
    private final LoginThrottle throttle;
    private final se.oscarwiklund.twlan2.backend.repo.ServerSettingRepository serverSettings;

    private static final Logger LOG = LoggerFactory.getLogger(AuthService.class);

    public AuthService(AccountRepository accounts, AuthSessionRepository sessions, WorldService worldService,
                       PlatformTransactionManager txManager, AccountPrefsRepository prefs, LoginThrottle throttle,
                       se.oscarwiklund.twlan2.backend.repo.ServerSettingRepository serverSettings) {
        this.serverSettings = serverSettings;
        this.throttle = throttle;
        this.prefs = prefs;
        this.accounts = accounts;
        this.sessions = sessions;
        this.worldService = worldService;
        this.touchTx = new TransactionTemplate(txManager); // called outside any transaction (WebConfig), so its own short one
    }

    public record Login(Account account, String token) {}

    @Transactional
    public Login register(String username, String password) {
        String name = username == null ? "" : username.trim();
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("The user name must be 4 to 50 characters long and may only contain letters, digits, '_', '-' and '.'.");
        }
        checkPassword(name, password);
        boolean hasAdmin = accounts.findAll().stream().anyMatch(a -> a.isAdmin() && !a.isNpc());
        if (hasAdmin && !registrationOpen()) {
            throw new IllegalArgumentException("This server doesn't take new accounts right now. Ask its admin.");
        }
        if (accounts.findByUsernameLower(name.toLowerCase()).isPresent()) {
            throw new IllegalArgumentException("The requested user name is already being used!");
        }
        Account account = new Account();
        account.setUsername(name);
        account.setPasswordHash(PasswordHasher.hash(password));
        accounts.save(account);
        if (!name.equalsIgnoreCase(DEV_ACCOUNT)) {
            // the save that existed before accounts belongs to the first real player who registers
            // (worldService only hands over villages that still have no owner)
            worldService.claimLegacyVillages(account);
            // whoever founds the game (first real account) runs it: they get the admin panel
            if (!hasAdmin) {
                account.setAdmin(true);
                accounts.save(account);
            }
        }
        return new Login(account, newSession(account));
    }

    // Admin switch "Allow new accounts" (default on). A server without an admin always takes the first one.
    public boolean registrationOpen() {
        return serverSettings.findById(REGISTRATION).map(x -> !"false".equals(x.getVal())).orElse(true);
    }

    @Transactional
    public void setRegistrationOpen(boolean open) {
        serverSettings.save(new se.oscarwiklund.twlan2.backend.domain.ServerSetting(REGISTRATION, String.valueOf(open)));
    }

    private static final String REGISTRATION = "registrationOpen";

    private static void checkPassword(String name, String password) {
        if (password == null || password.length() < 8 || password.length() > 50) {
            throw new IllegalArgumentException("The password must be 8 to 50 characters long.");
        }
        if (password.equalsIgnoreCase(name)) throw new IllegalArgumentException("The password may not be the same as your user name!");
    }

    // Ends every session of the account (other browsers are logged out) and returns a new token for this one.
    @Transactional
    public String changePassword(Account account, String current, String next) {
        Account a = accounts.findById(account.getId()).orElseThrow();
        if (current == null || !PasswordHasher.matches(current, a.getPasswordHash())) throw new IllegalArgumentException("The current password is wrong.");
        checkPassword(a.getUsername(), next);
        a.setPasswordHash(PasswordHasher.hash(next));
        accounts.save(a);
        sessions.deleteByAccountId(a.getId());
        return newSession(a);
    }

    public boolean passwordMatches(Account account, String password) {
        return password != null && accounts.findById(account.getId()).map(a -> PasswordHasher.matches(password, a.getPasswordHash())).orElse(false);
    }

    @Transactional(readOnly = true)
    public String prefs(Account account) {
        return prefs.findById(account.getId()).map(AccountPrefs::getPrefs).orElse(null);
    }

    @Transactional
    public void savePrefs(Account account, String json) {
        String text = json == null ? "" : json.trim();
        if (!text.startsWith("{") || !text.endsWith("}") || text.length() > 4000) throw new IllegalArgumentException("Invalid settings.");
        AccountPrefs p = prefs.findById(account.getId()).orElseGet(AccountPrefs::new);
        p.setAccountId(account.getId());
        p.setPrefs(text);
        prefs.save(p);
    }

    @Transactional
    public Login login(String username, String password) {
        java.time.Instant now = java.time.Instant.now();
        long wait = throttle.waitSeconds(username, now);
        if (wait > 0) throw new AuthException("Too many wrong passwords. Try again in " + wait + " seconds.");
        Optional<Account> found = accounts.findByUsernameLower(username == null ? "" : username.trim().toLowerCase());
        if (found.isEmpty() || password == null || !PasswordHasher.matches(password, found.get().getPasswordHash())) {
            throttle.failed(username, now);
            throw new AuthException("Wrong user name or password.");
        }
        throttle.succeeded(username);
        if (found.get().isBanned()) throw new AuthException("This account is banned.");
        return new Login(found.get(), newSession(found.get()));
    }

    @org.springframework.scheduling.annotation.Scheduled(fixedDelayString = "PT6H", initialDelayString = "PT1M")
    @Transactional
    public void dropIdleSessions() {
        java.time.Instant now = java.time.Instant.now();
        sessions.startClocks(now);
        int n = sessions.deleteIdleSince(now.minus(AuthSession.IDLE_LIMIT));
        if (n > 0) LOG.info("Dropped {} logins unused for {} days", n, AuthSession.IDLE_LIMIT.toDays());
    }

    @Transactional
    public void logout(String token) {
        if (token != null) sessions.deleteById(token);
    }

    // How often a request with a valid token refreshes the account's lastLoginAt.
    static final long SEEN_EVERY_SECONDS = 60;

    // Also counts as a visit: "Stay logged in" keeps the token for good, so without this lastLoginAt stayed at the
    // last password login and AbandonmentService turned the villages of players who never log out barbarian.
    // Runs on every request, so it holds no transaction of its own: the visit is written in a separate short one and is
    // best-effort. When another transaction holds the account row (a scheduler sweep, or the same touch from another
    // tab), H2's lock timeout used to fail the whole request with a 500; now the touch is skipped and retried a request later.
    public Optional<Account> resolve(String token) {
        if (token == null || token.isBlank()) return Optional.empty();
        java.time.Instant now = java.time.Instant.now();
        Optional<AuthSession> session = sessions.findById(token);
        if (session.isPresent() && session.get().expired(now)) {
            try {
                touchTx.executeWithoutResult(st -> sessions.deleteById(token));
            } catch (DataAccessException e) {
                LOG.debug("expired session not deleted this time: {}", e.getClass().getSimpleName());
            }
            return Optional.empty();
        }
        session.filter(s -> s.needsTouch(now)).ifPresent(s -> {
            try {
                touchTx.executeWithoutResult(st -> sessions.touch(token, now));
            } catch (DataAccessException e) {
                LOG.debug("session not refreshed this time: {}", e.getClass().getSimpleName());
            }
        });
        Optional<Account> account = session.flatMap(s -> accounts.findById(s.getAccountId())).filter(a -> !a.isBanned());
        account.ifPresent(a -> {
            if (a.getLastLoginAt() == null || a.getLastLoginAt().isBefore(now.minusSeconds(SEEN_EVERY_SECONDS))) {
                try {
                    touchTx.executeWithoutResult(st -> accounts.touchLastLogin(a.getId(), now));
                } catch (DataAccessException e) {
                    LOG.debug("lastLoginAt of account {} not refreshed this time: {}", a.getId(), e.getClass().getSimpleName());
                }
            }
        });
        return account;
    }

    private String newSession(Account account) {
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        AuthSession s = new AuthSession();
        s.setToken(HexFormat.of().formatHex(raw));
        s.setAccountId(account.getId());
        sessions.save(s);
        account.setLastLoginAt(java.time.Instant.now());
        accounts.save(account);
        return s.getToken();
    }
}
