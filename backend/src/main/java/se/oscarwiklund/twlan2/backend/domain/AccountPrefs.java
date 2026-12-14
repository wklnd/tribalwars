package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.*;

// The player's game settings (settings:settings) as the JSON text the frontend wrote.
@Entity
@Table(name = "account_prefs")
public class AccountPrefs {

    @Id
    private Long accountId;

    @Column(name = "prefs", length = 4000)
    private String prefs;

    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public String getPrefs() { return prefs; }
    public void setPrefs(String prefs) { this.prefs = prefs; }
}
