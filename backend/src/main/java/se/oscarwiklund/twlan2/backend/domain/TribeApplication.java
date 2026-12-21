package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.*;
import java.time.Instant;

// A player asking to join a tribe that allows applications; the mirror image of a TribeInvitation.
// Someone with the invite privilege accepts or rejects it.
@Entity
@Table(name = "tribe_application", uniqueConstraints = @UniqueConstraint(columnNames = {"tribeId", "accountId"}))
public class TribeApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long tribeId;
    private Long worldId;
    // The applicant.
    private Long accountId;
    @Column(length = 2000)
    private String text;
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public Long getTribeId() { return tribeId; }
    public void setTribeId(Long tribeId) { this.tribeId = tribeId; }
    public Long getWorldId() { return worldId; }
    public void setWorldId(Long worldId) { this.worldId = worldId; }
    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public String getText() { return text == null ? "" : text; }
    public void setText(String text) { this.text = text; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
