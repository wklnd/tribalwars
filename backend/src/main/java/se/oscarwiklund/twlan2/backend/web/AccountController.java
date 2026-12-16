package se.oscarwiklund.twlan2.backend.web;

import se.oscarwiklund.twlan2.backend.domain.Account;
import se.oscarwiklund.twlan2.backend.service.AdminService;
import se.oscarwiklund.twlan2.backend.service.AuthService;
import se.oscarwiklund.twlan2.backend.service.VacationService;
import org.springframework.web.bind.annotation.*;

// The player's own account: settings:change_passwd, settings:delete, settings:settings.
@RestController
@RequestMapping("/api/account")
public class AccountController {

    public record PasswordRequest(String current, String password) {}
    public record TokenDto(String token) {}
    public record PrefsDto(String prefs) {}
    public record VacationDto(Boolean on, java.time.Instant since) {}

    private final AuthService auth;
    private final AdminService admin;
    private final VacationService vacation;

    public AccountController(AuthService auth, AdminService admin, VacationService vacation) {
        this.vacation = vacation;
        this.auth = auth;
        this.admin = admin;
    }

    private Account me() {
        Account a = AccountContext.get();
        if (a == null) throw new AuthService.AuthException("Please log in.");
        return a;
    }

    @PutMapping("/password")
    public TokenDto changePassword(@RequestBody PasswordRequest r) {
        return new TokenDto(auth.changePassword(me(), r.current(), r.password()));
    }

    @PostMapping("/delete")
    public java.util.Map<String, Boolean> delete(@RequestBody PasswordRequest r) {
        if (!auth.passwordMatches(me(), r.current())) throw new IllegalArgumentException("The password is wrong.");
        admin.deleteOwnAccount(me());
        return java.util.Map.of("deleted", true);
    }

    @GetMapping("/prefs")
    public PrefsDto prefs() { return new PrefsDto(auth.prefs(me())); }

    @PutMapping("/prefs")
    public PrefsDto savePrefs(@RequestBody PrefsDto body) {
        auth.savePrefs(me(), body.prefs());
        return body;
    }

    @GetMapping("/vacation")
    public VacationDto vacation() {
        var since = vacation.since(me());
        return new VacationDto(since != null, since);
    }

    @PutMapping("/vacation")
    public VacationDto setVacation(@RequestBody VacationDto body) {
        var since = vacation.set(me(), Boolean.TRUE.equals(body.on()));
        return new VacationDto(since != null, since);
    }
}
