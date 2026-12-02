package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.*;
import java.time.Instant;

// How hostile an NPC (accountId) is toward another account, a player or an NPC (enemyAccountId). Hidden from players.
// score 0..10 at updatedAt; it fades with the world's npcGrudgeHalfLifeHours (NpcHostilityService). Replaces npc_grudge.
@Entity
@Table(name = "npc_hostility", indexes = {@Index(columnList = "accountId"), @Index(columnList = "worldId")},
        uniqueConstraints = @UniqueConstraint(columnNames = {"accountId", "enemyAccountId"}))
public class NpcHostility {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long worldId;
    private Long accountId;
    private Long enemyAccountId;
    private double score;
    private Instant updatedAt = Instant.now();

    public Long getId() { return id; }
    public Long getWorldId() { return worldId; }
    public void setWorldId(Long worldId) { this.worldId = worldId; }
    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public Long getEnemyAccountId() { return enemyAccountId; }
    public void setEnemyAccountId(Long enemyAccountId) { this.enemyAccountId = enemyAccountId; }
    public double getScore() { return score; }
    public void setScore(double score) { this.score = score; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
