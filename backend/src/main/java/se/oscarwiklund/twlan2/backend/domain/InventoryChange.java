package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.*;
import java.time.Instant;

// One line of the inventory's "View recent changes": +n received (reason) or -n used.
@Entity
@Table(name = "inventory_change", indexes = @Index(columnList = "accountId, worldId"))
public class InventoryChange {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long accountId;
    private Long worldId;
    private String code;
    private int delta;
    private String reason;
    private Instant happenedAt;

    public Long getId() { return id; }
    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public Long getWorldId() { return worldId; }
    public void setWorldId(Long worldId) { this.worldId = worldId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public int getDelta() { return delta; }
    public void setDelta(int delta) { this.delta = delta; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public Instant getHappenedAt() { return happenedAt; }
    public void setHappenedAt(Instant happenedAt) { this.happenedAt = happenedAt; }
}
