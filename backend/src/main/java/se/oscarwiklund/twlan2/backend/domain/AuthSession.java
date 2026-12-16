package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "auth_session")
public class AuthSession {

    @Id
    private String token;

    private Long accountId;
    private Instant createdAt = Instant.now();
    // Last request with this token (written at most hourly); null on sessions from before it existed.
    private Instant lastUsedAt = Instant.now();

    // A login nobody used for this long is over ("Stay logged in" lasts as long as you keep playing).
    public static final java.time.Duration IDLE_LIMIT = java.time.Duration.ofDays(30);

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getLastUsedAt() { return lastUsedAt; }

    // Old sessions without lastUsedAt get one at their next use instead of expiring at once.
    public boolean expired(Instant now) { return lastUsedAt != null && lastUsedAt.plus(IDLE_LIMIT).isBefore(now); }
    public boolean needsTouch(Instant now) { return lastUsedAt == null || lastUsedAt.isBefore(now.minusSeconds(3600)); }
}
