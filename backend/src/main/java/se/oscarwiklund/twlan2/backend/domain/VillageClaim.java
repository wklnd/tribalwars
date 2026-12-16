package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.*;

import java.time.Instant;

// A noble claim ("reservation"): a player marks a village they mean to conquer; their tribe sees it.
@Entity
@Table(name = "village_claim")
public class VillageClaim {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long worldId;
    private Long villageId;
    private Long accountId;
    private Instant createdAt;

    public Long getId() { return id; }
    public Long getWorldId() { return worldId; }
    public void setWorldId(Long worldId) { this.worldId = worldId; }
    public Long getVillageId() { return villageId; }
    public void setVillageId(Long villageId) { this.villageId = villageId; }
    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
