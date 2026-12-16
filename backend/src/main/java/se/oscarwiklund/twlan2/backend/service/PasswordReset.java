package se.oscarwiklund.twlan2.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import se.oscarwiklund.twlan2.backend.repo.AccountRepository;

// For an admin who forgot their password (there is no mail): start once with
// --twlan.reset-password=<name>:<new password> (Docker: -e TWLAN_RESETPASSWORD=...), then start normally again.
// --twlan.grant-admin=<name> (Docker: -e TWLAN_GRANTADMIN=...) makes an account admin, e.g. when somebody else registered first.
@Component
public class PasswordReset implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(PasswordReset.class);

    private final AccountRepository accounts;
    private final AdminService admin;
    private final String value;
    private final String grantAdmin;

    public PasswordReset(AccountRepository accounts, AdminService admin, @Value("${twlan.reset-password:}") String value,
                         @Value("${twlan.grant-admin:}") String grantAdmin) {
        this.accounts = accounts;
        this.admin = admin;
        this.value = value;
        this.grantAdmin = grantAdmin;
    }

    @Override
    public void run(ApplicationArguments args) {
        grantAdmin();
        resetPassword();
    }

    private void grantAdmin() {
        if (grantAdmin == null || grantAdmin.isBlank()) return;
        var account = accounts.findByUsernameLower(grantAdmin.trim().toLowerCase());
        if (account.isEmpty() || account.get().isNpc()) {
            LOG.error("twlan.grant-admin: no player named {}", grantAdmin.trim());
            return;
        }
        account.get().setAdmin(true);
        accounts.save(account.get());
        LOG.warn("{} was made admin from the command line; remove the option again", account.get().getUsername());
    }

    private void resetPassword() {
        if (value == null || value.isBlank()) return;
        int i = value.indexOf(':');
        String name = i < 0 ? "" : value.substring(0, i).trim();
        var account = accounts.findByUsernameLower(name.toLowerCase());
        if (i < 0 || account.isEmpty()) {
            LOG.error("twlan.reset-password: expected <existing user name>:<new password>");
            return;
        }
        try {
            admin.setPassword(account.get().getId(), value.substring(i + 1));
        } catch (IllegalArgumentException e) {
            LOG.error("twlan.reset-password: {}", e.getMessage());
            return;
        }
        LOG.warn("Password of {} was reset from the command line; remove the option again", account.get().getUsername());
    }
}
