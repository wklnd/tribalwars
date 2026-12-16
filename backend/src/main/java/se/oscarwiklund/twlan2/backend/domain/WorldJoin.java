package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.*;
import java.time.Instant;

// When a real account (last) founded its start village in a world: beginner protection counts from here.
@Entity
@Table(name = "world_join", uniqueConstraints = @UniqueConstraint(columnNames = {"accountId", "worldId"}))
public class WorldJoin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long accountId;
    private Long worldId;
    private Instant joinedAt;

    public WorldJoin() {}
    public WorldJoin(Long accountId, Long worldId, Instant joinedAt) {
        this.accountId = accountId;
        this.worldId = worldId;
        this.joinedAt = joinedAt;
    }

    public Long getAccountId() { return accountId; }
    public Long getWorldId() { return worldId; }
    public Instant getJoinedAt() { return joinedAt; }
    public void setJoinedAt(Instant joinedAt) { this.joinedAt = joinedAt; }
}
