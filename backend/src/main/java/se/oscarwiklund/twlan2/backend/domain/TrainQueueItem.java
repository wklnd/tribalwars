package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "train_queue_item")
public class TrainQueueItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "village_id")
    private Village village;

    @Enumerated(EnumType.STRING)
    private UnitType type;

    private int totalCount;
    private int producedCount;

    private Instant startedAt;
    private Instant completesAt;
    private long perUnitSeconds;
    // sub-second units on fast worlds; null on rows from before it existed (then perUnitSeconds * 1000)
    private Long perUnitMillis;

    private int position;

    // true: this order removes units on completion (Decommissioning) instead of adding them. Shares the same
    // per-building queue/position numbering as ordinary recruiting, like the original's queue.php does.
    // columnDefinition gives ddl-auto=update's ALTER TABLE a DEFAULT, required for H2 to add a NOT NULL column
    // to the already-populated production table (a bare `not null` with no default made every ALTER TABLE fail
    // silently at startup, so the column was never added and every query touching this entity 500'd - see the
    // "Something went wrong loading the game" investigation).
    @Column(columnDefinition = "boolean default false")
    private boolean decommission;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Village getVillage() { return village; }
    public void setVillage(Village village) { this.village = village; }

    public UnitType getType() { return type; }
    public void setType(UnitType type) { this.type = type; }

    public int getTotalCount() { return totalCount; }
    public void setTotalCount(int totalCount) { this.totalCount = totalCount; }

    public int getProducedCount() { return producedCount; }
    public void setProducedCount(int producedCount) { this.producedCount = producedCount; }

    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }

    public Instant getCompletesAt() { return completesAt; }
    public void setCompletesAt(Instant completesAt) { this.completesAt = completesAt; }

    public long getPerUnitSeconds() { return perUnitSeconds; }
    public void setPerUnitSeconds(long perUnitSeconds) { this.perUnitSeconds = perUnitSeconds; }
    public long perUnitMillis() { return perUnitMillis != null ? perUnitMillis : perUnitSeconds * 1000; }
    public void setPerUnitMillis(long ms) {
        this.perUnitMillis = Math.max(1, ms);
        this.perUnitSeconds = Math.max(1, Math.round(ms / 1000.0));
    }

    public int getPosition() { return position; }
    public void setPosition(int position) { this.position = position; }

    public boolean isDecommission() { return decommission; }
    public void setDecommission(boolean decommission) { this.decommission = decommission; }
}
